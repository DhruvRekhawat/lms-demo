package app.practicepal.sync

import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

data class BatchStatus(val complete: Boolean, val received: Set<Int>)

data class ChunkReply(val complete: Boolean, val received: Set<Int>, val restart: Boolean)

/** The two calls of the sync protocol; see server/src/sync.ts. */
interface SyncTransport {
    fun status(base: String, batchId: String, token: String): BatchStatus
    fun sendChunk(base: String, batch: SyncBatch, index: Int, bytes: ByteArray, token: String): ChunkReply
}

/** Plain HttpURLConnection: no extra library, fine for a few 32 KB requests on a slow link. */
class HttpSyncTransport(
    private val connectTimeoutMs: Int = 15_000,
    /** Long enough for 32 KB at about 20 kbit/s. */
    private val readTimeoutMs: Int = 60_000,
) : SyncTransport {

    override fun status(base: String, batchId: String, token: String): BatchStatus {
        val json = request("$base/sync/$batchId", "GET", token, null, emptyMap())
        return BatchStatus(json.optBoolean("complete"), json.ints("received"))
    }

    override fun sendChunk(base: String, batch: SyncBatch, index: Int, bytes: ByteArray, token: String): ChunkReply {
        val headers = mapOf(
            "X-Batch-Id" to batch.id,
            "X-Chunk-Index" to index.toString(),
            "X-Chunk-Count" to batch.chunkCount.toString(),
            "X-Batch-Sha256" to batch.sha256,
        )
        val json = request("$base/sync", "POST", token, bytes, headers)
        return ChunkReply(json.optBoolean("complete"), json.ints("received"), json.optBoolean("restart"))
    }

    private fun request(url: String, method: String, token: String, body: ByteArray?, headers: Map<String, String>): JSONObject {
        val conn = URL(url).openConnection() as HttpURLConnection
        try {
            conn.requestMethod = method
            conn.connectTimeout = connectTimeoutMs
            conn.readTimeout = readTimeoutMs
            conn.setRequestProperty("Authorization", "Bearer $token")
            conn.setRequestProperty("Accept", "application/json")
            headers.forEach(conn::setRequestProperty)
            if (body != null) {
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", "application/octet-stream")
                conn.setFixedLengthStreamingMode(body.size)
                conn.outputStream.use { it.write(body) }
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.use { it.readBytes().toString(Charsets.UTF_8) }.orEmpty()
            val json = runCatching { JSONObject(text) }.getOrNull()
            return when {
                code in 200..299 && json != null -> json
                code == 422 && json?.optBoolean("restart") == true -> json
                code == 401 -> throw IOException("the server refused the sync token")
                else -> throw IOException("server replied $code${json?.optString("error")?.let { ": $it" } ?: ""}")
            }
        } finally {
            conn.disconnect()
        }
    }

    private fun JSONObject.ints(key: String): Set<Int> {
        val a = optJSONArray(key) ?: return emptySet()
        return (0 until a.length()).map { a.getInt(it) }.toSet()
    }
}
