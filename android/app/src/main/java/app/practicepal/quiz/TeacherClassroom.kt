package app.practicepal.quiz

import app.practicepal.content.Content
import app.practicepal.core.DeviceClock
import app.practicepal.core.Events
import app.practicepal.core.Ids
import app.practicepal.core.Json
import app.practicepal.data.Kv
import app.practicepal.data.KvEntity
import app.practicepal.data.OutboxEntity
import app.practicepal.data.PracticeDb
import app.practicepal.data.QuizEntity
import app.practicepal.data.ResultEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * The teacher's side of the classroom: quizzes, the pinned practice topic, and everything
 * received from student phones (kept for the live results list and queued for the server).
 */
class TeacherClassroom(
    private val db: () -> PracticeDb,
    private val clock: DeviceClock,
    private val content: Content,
) {
    private val dao get() = db().dao()

    val classId: String = DEFAULT_CLASS
    val teacherName: String = "Teacher"

    /** The quiz the teacher is running, anchored to this phone's monotonic clock. */
    val activeQuiz: Flow<ActiveQuiz?> get() = dao.kvFlow(Kv.CURRENT_QUIZ).map { it?.let(Json::active) }

    val pinnedTopic: Flow<String?> get() = dao.kvFlow(Kv.PINNED_TOPIC).map { it?.ifBlank { null } }

    suspend fun current(): ActiveQuiz? = io { dao.kv(Kv.CURRENT_QUIZ)?.let(Json::active) }
    suspend fun currentPin(): String? = io { dao.kv(Kv.PINNED_TOPIC)?.ifBlank { null } }

    /** Milliseconds the running quiz has been going, for phones that join late. */
    fun elapsedMs(active: ActiveQuiz): Long = active.anchor.elapsedMs(clock)

    suspend fun startQuiz(itemIds: List<String>, title: String, durationSec: Int = DEFAULT_DURATION_SEC): ActiveQuiz = io {
        require(itemIds.all { id -> content.items.any { it.id == id } }) { "unknown item" }
        val definition = QuizDefinition(Ids.quiz(), title, classId, itemIds, durationSec, teacherName)
        val now = clock.wallMillis()
        val active = ActiveQuiz(definition, QuizAnchor.now(0, clock))
        db().runInTransaction {
            dao.putQuiz(QuizEntity(definition.id, title, itemIds.joinToString(","), durationSec, now, now))
            dao.putKv(KvEntity(Kv.CURRENT_QUIZ, Json.active(active)))
            dao.enqueue(listOf(Events.quizStarted(classId, definition.id, title, itemIds, now)))
        }
        active
    }

    suspend fun pinTopic(topic: String?) = io { dao.putKv(KvEntity(Kv.PINNED_TOPIC, topic ?: "")) }

    fun results(quizId: String): Flow<List<ResultEntity>> = dao.resultsFlow(quizId)

    /**
     * Takes in events from a student phone. Returns the ids now held here (including ones seen
     * before), which the phone may then mark as delivered.
     */
    suspend fun ingest(events: List<OutboxEntity>): List<String> = io {
        val now = clock.wallMillis()
        db().runInTransaction {
            dao.enqueue(events.map { it.copy(seq = 0, createdAt = now, sentAt = null) })
            events.filter { it.type == Events.QUIZ_RESULT }.forEach { e ->
                val o = JSONObject(e.payload)
                dao.putResult(
                    ResultEntity(
                        quizId = o.getString("quizId"),
                        studentId = o.getString("studentId"),
                        studentName = o.getString("studentName"),
                        score = o.getInt("score"),
                        total = o.getInt("total"),
                        submittedAt = o.getLong("occurredAt"),
                        receivedAt = now,
                    ),
                )
            }
        }
        events.map { it.eventId }
    }

    private suspend fun <T> io(block: () -> T): T = withContext(Dispatchers.IO) { block() }

    companion object {
        const val DEFAULT_CLASS = "IX-A"
        const val DEFAULT_DURATION_SEC = 10 * 60
    }
}
