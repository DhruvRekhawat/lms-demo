package app.practicepal.hub

import app.practicepal.core.DeviceClock
import app.practicepal.core.Events
import app.practicepal.core.Json
import app.practicepal.data.Kv
import app.practicepal.data.KvEntity
import app.practicepal.data.PracticeDb
import app.practicepal.quiz.ActiveQuizStore
import app.practicepal.quiz.TeacherClassroom
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * Messages between student phones and the teacher phone, the same over Nearby and over the
 * hotspot's HTTP server. Each is one JSON object with a type "t":
 *
 *   student → teacher   {"t":"hello","device":…}             teacher replies with "class"
 *   teacher → student   {"t":"class","classId","teacher","pinnedTopic","quiz":{…}|null,"elapsedMs"}
 *   student → teacher   {"t":"events","events":[…]}           teacher replies with "ack"
 *   teacher → student   {"t":"ack","ids":[…]}
 */
object Hub {
    const val SERVICE_ID = "app.practicepal.classroom"
    const val HTTP_PORT = 8765

    fun hello(device: String): JSONObject = JSONObject().put("t", "hello").put("device", device)
    fun events(events: JSONArray): JSONObject = JSONObject().put("t", "events").put("events", events)
}

/** The teacher phone's answers to student messages. */
class TeacherHubLogic(private val classroom: TeacherClassroom, private val clock: DeviceClock) {

    suspend fun classState(): JSONObject {
        val active = classroom.current()
        return JSONObject()
            .put("t", "class")
            .put("classId", classroom.classId)
            .put("teacher", classroom.teacherName)
            .put("pinnedTopic", classroom.currentPin() ?: JSONObject.NULL)
            .put("quiz", active?.let { Json.quiz(it.definition) } ?: JSONObject.NULL)
            .put("elapsedMs", active?.let { classroom.elapsedMs(it) } ?: 0L)
    }

    /** Handles one message from a student phone and returns the reply, if any. */
    suspend fun onMessage(message: JSONObject): JSONObject? = when (message.optString("t")) {
        "hello" -> classState()
        "events" -> {
            val events = Events.fromArray(message.getJSONArray("events"), clock.wallMillis())
            val ids = classroom.ingest(events)
            JSONObject().put("t", "ack").put("ids", JSONArray(ids))
        }
        else -> null
    }
}

/** A student phone's handling of what the teacher sends. */
class StudentHubLogic(
    private val activeQuiz: ActiveQuizStore,
    private val deviceDb: () -> PracticeDb,
) {
    /** Applies a "class" message: stores the quiz (with its elapsed time) and the pinned topic. */
    suspend fun onClassState(message: JSONObject) {
        if (message.optString("t") != "class") return
        val pinned = if (message.isNull("pinnedTopic")) "" else message.getString("pinnedTopic")
        withContext(Dispatchers.IO) {
            deviceDb().dao().putKv(KvEntity(Kv.PINNED_TOPIC, pinned))
            deviceDb().dao().putKv(KvEntity(TEACHER_NAME, message.optString("teacher")))
        }
        if (!message.isNull("quiz")) {
            activeQuiz.receive(Json.quiz(message.getJSONObject("quiz")), message.optLong("elapsedMs"))
        }
    }

    companion object {
        const val TEACHER_NAME = "hub_teacher_name"

        fun ackIds(message: JSONObject): List<String>? {
            if (message.optString("t") != "ack") return null
            val ids = message.getJSONArray("ids")
            return (0 until ids.length()).map { ids.getString(it) }
        }
    }
}
