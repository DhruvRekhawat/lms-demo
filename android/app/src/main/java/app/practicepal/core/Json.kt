package app.practicepal.core

import app.practicepal.quiz.ActiveQuiz
import app.practicepal.quiz.QuizAnchor
import app.practicepal.quiz.QuizDefinition
import org.json.JSONArray
import org.json.JSONObject

/** JSON for what moves between phones and to the server. */
object Json {
    fun quiz(q: QuizDefinition): JSONObject = JSONObject()
        .put("id", q.id)
        .put("title", q.title)
        .put("classId", q.classId)
        .put("itemIds", JSONArray(q.itemIds))
        .put("durationSec", q.durationSec)
        .put("teacherName", q.teacherName)

    fun quiz(o: JSONObject) = QuizDefinition(
        id = o.getString("id"),
        title = o.getString("title"),
        classId = o.getString("classId"),
        itemIds = o.getJSONArray("itemIds").let { a -> (0 until a.length()).map { a.getString(it) } },
        durationSec = o.getInt("durationSec"),
        teacherName = o.optString("teacherName", ""),
    )

    fun active(a: ActiveQuiz): String = JSONObject()
        .put("quiz", quiz(a.definition))
        .put("teacherElapsedMs", a.anchor.teacherElapsedMs)
        .put("receivedElapsedRealtime", a.anchor.receivedElapsedRealtime)
        .put("receivedBootCount", a.anchor.receivedBootCount)
        .put("receivedWallMillis", a.anchor.receivedWallMillis)
        .toString()

    fun active(s: String): ActiveQuiz {
        val o = JSONObject(s)
        return ActiveQuiz(
            quiz(o.getJSONObject("quiz")),
            QuizAnchor(
                o.getLong("teacherElapsedMs"),
                o.getLong("receivedElapsedRealtime"),
                o.getInt("receivedBootCount"),
                o.getLong("receivedWallMillis"),
            ),
        )
    }
}
