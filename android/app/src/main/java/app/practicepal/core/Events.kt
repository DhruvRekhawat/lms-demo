package app.practicepal.core

import app.practicepal.content.Item
import app.practicepal.data.OutboxEntity
import app.practicepal.engine.ItemType
import org.json.JSONArray
import org.json.JSONObject

/**
 * Events recorded on a phone and carried to the server through the teacher phone. The server
 * replays "answer" events through the same BKT model, so they must match what the engine saw.
 */
object Events {
    const val ANSWER = "answer"
    const val QUIZ_RESULT = "quiz_result"
    const val QUIZ_STARTED = "quiz_started"

    fun answer(
        classId: String, studentId: String, item: Item, correct: Boolean, hintsUsed: Int,
        source: String, quizId: String?, at: Long,
    ): OutboxEntity = event(
        ANSWER, at,
        JSONObject()
            .put("classId", classId)
            .put("studentId", studentId)
            .put("itemId", item.id)
            .put("topic", item.topic)
            .put("itemType", if (item.type == ItemType.MCQ) "mcq" else "numeric")
            .put("correct", correct)
            .put("hintsUsed", hintsUsed)
            .put("source", source)
            .put("quizId", quizId ?: JSONObject.NULL),
    )

    fun quizResult(
        classId: String, studentId: String, studentName: String, quizId: String, quizTitle: String,
        score: Int, total: Int, at: Long,
    ): OutboxEntity = event(
        QUIZ_RESULT, at,
        JSONObject()
            .put("classId", classId)
            .put("studentId", studentId)
            .put("studentName", studentName)
            .put("quizId", quizId)
            .put("quizTitle", quizTitle)
            .put("score", score)
            .put("total", total),
    )

    fun quizStarted(classId: String, quizId: String, title: String, itemIds: List<String>, at: Long): OutboxEntity = event(
        QUIZ_STARTED, at,
        JSONObject()
            .put("classId", classId)
            .put("quizId", quizId)
            .put("quizTitle", title)
            .put("itemIds", JSONArray(itemIds)),
    )

    private fun event(type: String, at: Long, body: JSONObject): OutboxEntity {
        val id = Ids.event()
        body.put("eventId", id).put("type", type).put("occurredAt", at)
        return OutboxEntity(eventId = id, type = type, payload = body.toString(), createdAt = at)
    }

    /** The events array as sent between phones. */
    fun array(events: List<OutboxEntity>): JSONArray = JSONArray().also { a -> events.forEach { a.put(JSONObject(it.payload)) } }

    /** Parses received events back into outbox rows for the teacher phone. */
    fun fromArray(array: JSONArray, receivedAt: Long): List<OutboxEntity> = (0 until array.length()).map { i ->
        val o = array.getJSONObject(i)
        OutboxEntity(eventId = o.getString("eventId"), type = o.getString("type"), payload = o.toString(), createdAt = receivedAt)
    }
}
