package app.practicepal.hub

import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.server.cio.CIO
import io.ktor.server.engine.EmbeddedServer
import io.ktor.server.engine.embeddedServer
import io.ktor.server.request.receiveText
import io.ktor.server.response.respondText
import io.ktor.server.routing.post
import io.ktor.server.routing.routing
import org.json.JSONObject

/**
 * The teacher phone's tiny HTTP server for the hotspot fallback (Ktor, CIO engine).
 * One endpoint, POST /hub, takes the same JSON messages as Nearby and returns the reply.
 */
class HubHttpServer(
    private val logic: TeacherHubLogic,
    private val port: Int = Hub.HTTP_PORT,
    private val onClient: (address: String) -> Unit = {},
) {
    private var server: EmbeddedServer<*, *>? = null

    fun start() {
        if (server != null) return
        server = embeddedServer(CIO, port = port, host = "0.0.0.0") {
            routing {
                post("/hub") {
                    val message = runCatching { JSONObject(call.receiveText()) }.getOrNull()
                    if (message == null) {
                        call.respondText("{}", ContentType.Application.Json, HttpStatusCode.BadRequest)
                        return@post
                    }
                    onClient(call.request.local.remoteAddress)
                    val reply = logic.onMessage(message) ?: JSONObject()
                    call.respondText(reply.toString(), ContentType.Application.Json)
                }
            }
        }.also { it.start(wait = false) }
    }

    fun stop() {
        server?.stop(200, 500)
        server = null
    }
}
