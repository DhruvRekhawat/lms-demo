package app.practicepal

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.practicepal.data.Kv
import app.practicepal.data.OutboxEntity
import app.practicepal.data.PracticeDb
import app.practicepal.sync.SyncClient
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.server.cio.CIO
import io.ktor.server.engine.embeddedServer
import io.ktor.server.request.header
import io.ktor.server.request.receive
import io.ktor.server.response.respondText
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.routing
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.net.ServerSocket
import java.security.MessageDigest
import java.util.Random
import java.util.concurrent.ConcurrentHashMap
import java.util.zip.GZIPInputStream

/**
 * The teacher phone's chunked upload against a small in-process server that speaks the same
 * protocol as server/src/sync.ts, and can lose a reply to simulate a dropped connection.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = android.app.Application::class)
class SyncClientTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val clock = TestClock()
    private val db = PracticeDb.inMemory(context)
    private val dir = File(context.cacheDir, "sync-test").also { it.deleteRecursively() }
    private val token = "test-token"

    private class Batch(val count: Int, val sha: String) {
        val chunks = ConcurrentHashMap<Int, ByteArray>()
        var events: JSONArray? = null
    }

    private val batches = ConcurrentHashMap<String, Batch>()
    private val posts = mutableListOf<Int>()

    /** POST number (1-based) whose reply is lost after the chunk is stored. */
    private var loseReplyOn = -1

    private val port = ServerSocket(0).use { it.localPort }
    private val server = embeddedServer(CIO, port = port, host = "127.0.0.1") {
        routing {
            get("/sync/{id}") {
                if (call.request.header("Authorization") != "Bearer $token") return@get call.respondText("{}", status = HttpStatusCode.Unauthorized)
                val b = batches[call.parameters["id"]]
                val body = JSONObject().put("complete", b?.events != null).put("received", JSONArray(b?.chunks?.keys?.sorted() ?: emptyList<Int>()))
                call.respondText(body.toString(), ContentType.Application.Json)
            }
            post("/sync") {
                if (call.request.header("Authorization") != "Bearer $token") return@post call.respondText("{}", status = HttpStatusCode.Unauthorized)
                val id = call.request.header("X-Batch-Id")!!
                val index = call.request.header("X-Chunk-Index")!!.toInt()
                val count = call.request.header("X-Chunk-Count")!!.toInt()
                val sha = call.request.header("X-Batch-Sha256")!!
                val bytes = call.receive<ByteArray>()
                check(bytes.size <= SyncClient.CHUNK_SIZE)
                val b = batches.getOrPut(id) { Batch(count, sha) }
                synchronized(posts) { posts += index }
                b.chunks[index] = bytes
                if (b.chunks.size == count && b.events == null) {
                    val gz = (0 until count).fold(ByteArray(0)) { acc, i -> acc + b.chunks.getValue(i) }
                    val actual = MessageDigest.getInstance("SHA-256").digest(gz).joinToString("") { "%02x".format(it) }
                    check(actual == sha) { "checksum mismatch" }
                    b.events = JSONArray(GZIPInputStream(gz.inputStream()).readBytes().toString(Charsets.UTF_8))
                }
                if (posts.size == loseReplyOn) return@post call.respondText("{}", status = HttpStatusCode.BadGateway)
                val reply = JSONObject().put("complete", b.events != null).put("received", JSONArray(b.chunks.keys.sorted()))
                call.respondText(reply.toString(), ContentType.Application.Json)
            }
        }
    }.also { it.start(wait = false) }

    @After
    fun stop() {
        server.stop(100, 200)
    }

    private fun client() = SyncClient({ db }, dir, clock, token)

    /** Events padded with random noise, so the gzip spans several 32 KB chunks. */
    private fun queue(n: Int, start: Int = 0) {
        val random = Random(42L + start)
        val events = (start until start + n).map { i ->
            val noise = ByteArray(150).also(random::nextBytes).joinToString("") { "%02x".format(it) }
            val payload = JSONObject().put("eventId", "e$i").put("type", "answer").put("occurredAt", 1000L + i).put("noise", noise)
            OutboxEntity(eventId = "e$i", type = "answer", payload = payload.toString(), createdAt = 1000L + i)
        }
        db.dao().enqueue(events)
    }

    private fun pending() = db.dao().pending(10_000).size

    @Test
    fun `a dropped reply mid-batch resumes without resending what the server holds`() = runBlocking {
        queue(700)
        loseReplyOn = 2
        val first = client().syncNow("http://127.0.0.1:$port/")
        assertFalse(first)
        assertEquals(700, pending()) // nothing is marked sent until the batch is complete
        val saved = db.dao().kv(Kv.SYNC_BATCH)!!
        val chunkCount = JSONObject(saved).getInt("chunkCount")
        assertTrue("expected several chunks, got $chunkCount", chunkCount >= 3)

        // A new client (as after the app was closed) picks up the same batch from the database.
        loseReplyOn = -1
        assertTrue(client().syncNow("http://127.0.0.1:$port"))
        assertEquals(0, pending())
        assertEquals((0 until chunkCount).toList(), posts) // chunk 1's reply was lost, but it was not sent again

        val received = batches.values.single().events!!
        assertEquals(700, received.length())
        assertEquals("e0", received.getJSONObject(0).getString("eventId"))
        assertEquals(clock.wall.toString(), db.dao().kv(Kv.LAST_SYNCED_AT))
        assertEquals("", db.dao().kv(Kv.SYNC_BATCH))
        assertTrue(dir.listFiles().orEmpty().isEmpty())
    }

    @Test
    fun `events added during a sync wait for the next batch`() = runBlocking {
        queue(5)
        loseReplyOn = 1
        assertFalse(client().syncNow("http://127.0.0.1:$port"))
        queue(3, start = 100) // a student result arrives meanwhile
        loseReplyOn = -1
        assertTrue(client().syncNow("http://127.0.0.1:$port"))
        assertEquals(listOf(5, 3), batches.values.map { it.events!!.length() }.sortedDescending())
        assertEquals(0, pending())
    }

    @Test
    fun `a wrong token is reported and nothing is lost`() = runBlocking {
        queue(3)
        val c = SyncClient({ db }, dir, clock, "wrong")
        assertFalse(c.syncNow("http://127.0.0.1:$port"))
        assertEquals("the server refused the sync token", c.progress.value.error)
        assertEquals(3, pending())
    }

    @Test
    fun `an empty outbox syncs without a request`() = runBlocking {
        assertTrue(client().syncNow("http://127.0.0.1:$port"))
        assertTrue(posts.isEmpty())
        assertNull(db.dao().kv(Kv.LAST_SYNCED_AT))
    }

    /**
     * End to end against the real server, usually through the 50 kbit/s throttle proxy.
     * Run by scripts/sync-throttle-test.sh, which sets PRACTICEPAL_SYNC_URL and _TOKEN.
     */
    @Test
    fun `live sync against the real server`() = runBlocking {
        val url = System.getenv("PRACTICEPAL_SYNC_URL")
        val liveToken = System.getenv("PRACTICEPAL_SYNC_TOKEN")
        assumeTrue("set PRACTICEPAL_SYNC_URL to run", !url.isNullOrBlank() && !liveToken.isNullOrBlank())
        val events = System.getenv("PRACTICEPAL_SYNC_EVENTS")?.toIntOrNull() ?: 400
        val random = Random(7)
        val now = System.currentTimeMillis()
        db.dao().enqueue(
            (0 until events).map { i ->
                val topic = listOf("linear_equations", "polynomials", "coordinate_geometry", "number_systems")[i % 4]
                val payload = JSONObject()
                    .put("eventId", "live-$now-$i").put("type", "answer").put("occurredAt", now + i)
                    .put("classId", "IX-LIVE").put("studentId", "S-L${i % 7}").put("itemId", "x").put("topic", topic)
                    .put("itemType", "mcq").put("correct", random.nextInt(3) > 0).put("hintsUsed", 0).put("source", "practice")
                    .put("note", ByteArray(60).also(random::nextBytes).joinToString("") { "%02x".format(it) })
                OutboxEntity(eventId = "live-$now-$i", type = "answer", payload = payload.toString(), createdAt = now)
            },
        )
        val started = System.nanoTime()
        val c = SyncClient({ db }, dir, clock, liveToken!!)
        var ok = c.syncNow(url!!)
        var attempts = 1
        while (!ok && attempts < 5) {
            println("sync attempt $attempts failed: ${c.progress.value.error}; resuming")
            ok = c.syncNow(url)
            attempts++
        }
        val seconds = (System.nanoTime() - started) / 1e9
        val batch = File(dir, "").listFiles().orEmpty().size
        println("live sync of $events events: ${"%.1f".format(seconds)} s, $attempts attempt(s), leftover files $batch")
        assertTrue(c.progress.value.error ?: "sync failed", ok)
        assertEquals(0, pending())
    }
}
