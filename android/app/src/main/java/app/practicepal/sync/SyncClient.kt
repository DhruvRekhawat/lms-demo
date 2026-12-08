package app.practicepal.sync

import app.practicepal.core.DeviceClock
import app.practicepal.core.Ids
import app.practicepal.data.Kv
import app.practicepal.data.KvEntity
import app.practicepal.data.PracticeDb
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.security.MessageDigest
import java.util.zip.GZIPOutputStream

/** What the teacher screen shows about syncing. */
data class SyncProgress(
    val running: Boolean = false,
    /** Chunks the server holds for the batch being sent, and the batch's size in chunks. */
    val chunksDone: Int = 0,
    val chunkCount: Int = 0,
    /** The last failure, in plain words, or null. */
    val error: String? = null,
)

/** A batch being sent: the gzip file of events with seq ≤ [maxSeq], split into [chunkCount] chunks. */
data class SyncBatch(val id: String, val sha256: String, val size: Long, val chunkCount: Int, val maxSeq: Long, val events: Int) {
    fun toJson(): String = JSONObject()
        .put("id", id).put("sha256", sha256).put("size", size).put("chunkCount", chunkCount).put("maxSeq", maxSeq).put("events", events)
        .toString()

    companion object {
        fun fromJson(text: String): SyncBatch = JSONObject(text).run {
            SyncBatch(getString("id"), getString("sha256"), getLong("size"), getInt("chunkCount"), getLong("maxSeq"), getInt("events"))
        }
    }
}

/**
 * Sends the teacher phone's outbox to the server in 32 KB gzip chunks (POST /sync).
 *
 * A batch is the pending events up to some outbox position, gzipped to a file and remembered in
 * the database, so it survives the app closing. Before sending, the phone asks the server which
 * chunks it already holds and sends only the rest, so a dropped connection on a slow network
 * costs at most one chunk. Events are marked as sent only when the server has unpacked the
 * whole batch; new events wait for the next batch.
 */
class SyncClient(
    private val db: () -> PracticeDb,
    private val dir: File,
    private val clock: DeviceClock,
    private val token: String,
    private val transport: SyncTransport = HttpSyncTransport(),
) {
    private val dao get() = db().dao()
    private val mutex = Mutex()
    private val _progress = MutableStateFlow(SyncProgress())
    val progress: StateFlow<SyncProgress> = _progress.asStateFlow()

    /** Sends everything waiting. Returns true when the outbox is empty at the end. */
    suspend fun syncNow(serverUrl: String): Boolean = mutex.withLock {
        withContext(Dispatchers.IO) {
            _progress.value = SyncProgress(running = true)
            try {
                var restarts = 0
                while (true) {
                    val batch = currentBatch() ?: prepareBatch() ?: break
                    when (send(serverUrl.trimEnd('/'), batch)) {
                        Outcome.COMPLETE -> finish(batch)
                        Outcome.RESTART -> {
                            discard(batch)
                            if (++restarts > 2) throw IOException("the server rejected the batch")
                        }
                    }
                }
                _progress.value = SyncProgress()
                true
            } catch (e: IOException) {
                _progress.value = _progress.value.copy(running = false, error = e.message ?: e.javaClass.simpleName)
                false
            }
        }
    }

    private enum class Outcome { COMPLETE, RESTART }

    private fun send(base: String, batch: SyncBatch): Outcome {
        val file = batchFile(batch.id)
        val status = transport.status(base, batch.id, token)
        if (status.complete) return Outcome.COMPLETE
        val held = status.received.toMutableSet()
        _progress.value = SyncProgress(running = true, chunksDone = held.size, chunkCount = batch.chunkCount)
        RandomAccessFile(file, "r").use { raf ->
            for (i in 0 until batch.chunkCount) {
                if (i in held) continue
                val bytes = ByteArray(minOf(CHUNK_SIZE.toLong(), batch.size - i.toLong() * CHUNK_SIZE).toInt())
                raf.seek(i.toLong() * CHUNK_SIZE)
                raf.readFully(bytes)
                val reply = transport.sendChunk(base, batch, i, bytes, token)
                if (reply.restart) return Outcome.RESTART
                if (reply.complete) return Outcome.COMPLETE
                held += reply.received
                held += i
                _progress.value = SyncProgress(running = true, chunksDone = held.size, chunkCount = batch.chunkCount)
            }
        }
        // Every chunk was sent but the server has not finished: ask once more.
        return if (transport.status(base, batch.id, token).complete) Outcome.COMPLETE else throw IOException("the server did not finish the batch")
    }

    private fun currentBatch(): SyncBatch? {
        val saved = dao.kv(Kv.SYNC_BATCH)?.takeIf { it.isNotBlank() }?.let(SyncBatch::fromJson) ?: return null
        if (batchFile(saved.id).length() == saved.size) return saved
        dao.putKv(KvEntity(Kv.SYNC_BATCH, "")) // the file went missing: rebuild from the outbox
        return null
    }

    private fun prepareBatch(): SyncBatch? {
        val events = dao.pending(MAX_EVENTS)
        if (events.isEmpty()) return null
        val id = "b-" + Ids.event()
        dir.mkdirs()
        val file = batchFile(id)
        val digest = MessageDigest.getInstance("SHA-256")
        val sink = object : java.io.FilterOutputStream(file.outputStream().buffered()) {
            override fun write(b: Int) { digest.update(b.toByte()); out.write(b) }
            override fun write(b: ByteArray, off: Int, len: Int) { digest.update(b, off, len); out.write(b, off, len) }
        }
        GZIPOutputStream(sink).bufferedWriter(Charsets.UTF_8).use { w ->
            w.write("[")
            events.forEachIndexed { i, e ->
                if (i > 0) w.write(",")
                w.write(e.payload)
            }
            w.write("]")
        }
        val size = file.length()
        val batch = SyncBatch(
            id = id,
            sha256 = digest.digest().joinToString("") { "%02x".format(it) },
            size = size,
            chunkCount = ((size + CHUNK_SIZE - 1) / CHUNK_SIZE).toInt(),
            maxSeq = events.last().seq,
            events = events.size,
        )
        dao.putKv(KvEntity(Kv.SYNC_BATCH, batch.toJson()))
        return batch
    }

    private fun finish(batch: SyncBatch) {
        val now = clock.wallMillis()
        db().runInTransaction {
            dao.markSentUpTo(batch.maxSeq, now)
            dao.putKv(KvEntity(Kv.LAST_SYNCED_AT, now.toString()))
            dao.putKv(KvEntity(Kv.SYNC_BATCH, ""))
        }
        batchFile(batch.id).delete()
    }

    private fun discard(batch: SyncBatch) {
        dao.putKv(KvEntity(Kv.SYNC_BATCH, ""))
        batchFile(batch.id).delete()
    }

    private fun batchFile(id: String) = File(dir, "$id.gz")

    companion object {
        /** The server accepts chunks of at most 32 KB. */
        const val CHUNK_SIZE = 32 * 1024

        /** Events per batch; more wait for the next batch. */
        const val MAX_EVENTS = 2_000
    }
}
