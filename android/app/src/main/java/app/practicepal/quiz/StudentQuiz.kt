package app.practicepal.quiz

import app.practicepal.content.Content
import app.practicepal.content.Item
import app.practicepal.core.DeviceClock
import app.practicepal.core.Events
import app.practicepal.data.AnswerEntity
import app.practicepal.data.AttemptEntity
import app.practicepal.data.PracticeDb
import app.practicepal.engine.ItemType
import app.practicepal.engine.PracticeEngine
import app.practicepal.engine.Scoring
import app.practicepal.security.StudentCard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * One student's attempt at the class quiz. Each answer is written to the student's database
 * the moment it is chosen; the attempt's current question is saved on every move, so a
 * force-closed app resumes exactly where it was. Submitting seals the attempt for good.
 */
class StudentQuiz(
    val active: ActiveQuiz,
    private val db: PracticeDb,
    private val card: StudentCard,
    content: Content,
    private val clock: DeviceClock,
    /** Where events for the teacher phone wait (device database). */
    private val outbox: PracticeDb,
    private val engine: PracticeEngine,
) {
    private val dao get() = db.dao()
    val quizId: String get() = active.definition.id
    val items: List<Item> = active.definition.itemIds.map(content::item)

    fun remainingMs(): Long = active.remainingMs(clock)

    suspend fun open(): AttemptEntity = io {
        dao.attempt(quizId) ?: AttemptEntity(
            quizId = quizId,
            studentId = card.studentId,
            title = active.definition.title,
            status = AttemptEntity.OPEN,
            currentIndex = 0,
            startedAt = clock.wallMillis(),
            sealedAt = null,
            score = null,
            total = items.size,
        ).also(dao::insertAttempt)
    }

    /** Saves an answer: an option index for MCQ items, the typed text for numeric ones. */
    suspend fun answer(position: Int, response: String): Boolean = io {
        val item = items[position]
        val correct = when (item.type) {
            ItemType.MCQ -> response.toIntOrNull()?.let { Scoring.isCorrectChoice(item.toEngineItem(), it) } ?: false
            ItemType.NUMERIC -> Scoring.isCorrectNumeric(item.toEngineItem(), response)
        }
        dao.saveAnswer(AnswerEntity(quizId, position, item.id, response, correct, clock.wallMillis()))
    }

    suspend fun goTo(index: Int) = io { dao.moveTo(quizId, index.coerceIn(0, items.lastIndex)) }

    /**
     * Seals the attempt and queues the result for the teacher. Safe to call twice (for example
     * by the timer and the Submit button): only the first call seals.
     */
    suspend fun submit(): AttemptEntity = io {
        val answers = dao.answers(quizId)
        val score = answers.count { it.correct }
        val now = clock.wallMillis()
        var sealedNow = false
        db.runInTransaction { sealedNow = dao.seal(quizId, now, score) == 1 }
        if (sealedNow) {
            // The learner model counts each answered quiz item once, at submission.
            answers.forEach { engine.record(card.studentId, it.itemId, it.correct, hintsUsed = 0) }
            val events = answers.map { a ->
                Events.answer(card.classId, card.studentId, items[a.position], a.correct, 0, "quiz", quizId, a.answeredAt)
            } + Events.quizResult(card.classId, card.studentId, card.displayName, quizId, active.definition.title, score, items.size, now)
            outbox.dao().enqueue(events)
        }
        dao.attempt(quizId)!!
    }

    private suspend fun <T> io(block: () -> T): T = withContext(Dispatchers.IO) { block() }
}
