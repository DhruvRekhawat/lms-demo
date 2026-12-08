package app.practicepal

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.practicepal.content.ContentLoader
import app.practicepal.core.Events
import app.practicepal.data.PracticeDb
import app.practicepal.engine.BktParams
import app.practicepal.engine.Clock
import app.practicepal.engine.PracticeEngine
import app.practicepal.data.RoomLearnerStore
import app.practicepal.hub.Courier
import app.practicepal.quiz.ActiveQuizStore
import app.practicepal.quiz.StudentQuiz
import app.practicepal.quiz.TeacherClassroom
import app.practicepal.security.StudentCard
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = android.app.Application::class)
class QuizFlowTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val content = ContentLoader.load(context)
    private val clock = TestClock()
    private val teacherDb = PracticeDb.inMemory(context)
    private val deviceDb = PracticeDb.inMemory(context)
    private val studentDb = PracticeDb.inMemory(context)
    private val classroom = TeacherClassroom({ teacherDb }, clock, content)
    private val store = ActiveQuizStore({ deviceDb }, clock)
    private val card = StudentCard("S-001", "IX-A", "Ananya")
    private val itemIds = listOf("le-01", "po-02", "cg-03", "ns-04", "le-04")

    private fun engine() = PracticeEngine(
        content.items.map { it.toEngineItem() }, RoomLearnerStore(studentDb, card.studentId), BktParams(), Clock { clock.wall },
    )

    private suspend fun studentQuiz() = StudentQuiz(store.current()!!, studentDb, card, content, clock, deviceDb, engine())

    private fun start() = runBlocking {
        val started = classroom.startQuiz(itemIds, "Quiz 1")
        clock.advance(30_000) // the quiz reaches the student phone 30 s in
        store.receive(started.definition, classroom.elapsedMs(started))
    }

    @Test
    fun `a force-closed quiz resumes on the same question with its answers and time`() = runBlocking {
        start()
        val quiz = studentQuiz()
        quiz.open()
        quiz.answer(0, "0")
        quiz.answer(1, "6")
        quiz.goTo(2)
        quiz.answer(2, "1")
        clock.advance(90_000)
        val before = quiz.remainingMs()

        // Process death: nothing in memory survives; a new controller reads the database.
        val reopened = studentQuiz()
        val attempt = reopened.open()
        assertEquals(2, attempt.currentIndex)
        assertEquals(listOf("0", "6", "1"), studentDb.dao().answers(reopened.quizId).map { it.response })
        assertEquals(before, reopened.remainingMs())
        assertEquals(600_000L - 30_000 - 90_000, reopened.remainingMs())
    }

    @Test
    fun `changing the system time during the quiz has no effect`() = runBlocking {
        start()
        val quiz = studentQuiz()
        clock.advance(60_000)
        val remaining = quiz.remainingMs()
        clock.wall -= 7_200_000
        assertEquals(remaining, studentQuiz().remainingMs())
    }

    @Test
    fun `receiving the same quiz again never adds time`() = runBlocking {
        start()
        clock.advance(120_000)
        val remaining = studentQuiz().remainingMs()
        store.receive(store.current()!!.definition, teacherElapsedMs = 0)
        assertEquals(remaining, studentQuiz().remainingMs())
    }

    @Test
    fun `submitting seals the attempt, scores it and queues the result`() = runBlocking {
        start()
        val quiz = studentQuiz()
        quiz.open()
        quiz.answer(0, "0") // le-01 correct
        quiz.answer(1, "6") // po-02 correct
        quiz.answer(2, "0") // cg-03 wrong
        val sealed = quiz.submit()
        assertTrue(sealed.isSealed)
        assertEquals(2, sealed.score)

        assertFalse("a sealed attempt cannot change", quiz.answer(3, "4"))
        assertEquals(sealed, quiz.submit()) // second submit is a no-op
        val pending = deviceDb.dao().pending(100)
        assertEquals(3, pending.count { it.type == Events.ANSWER })
        assertEquals(1, pending.count { it.type == Events.QUIZ_RESULT })
        assertNotEquals("the learner model was updated", 0.3, engine().mastery(card.studentId, "linear_equations"), 1e-9)
    }

    @Test
    fun `results reach the teacher once, even if sent twice`() = runBlocking {
        start()
        val quiz = studentQuiz()
        quiz.open()
        quiz.answer(0, "0")
        quiz.submit()
        val courier = Courier({ deviceDb }, clock) { classroom }
        assertEquals(2, courier.flush())
        assertEquals(0, courier.flush())
        val results = classroom.results(quiz.quizId).first()
        assertEquals(1, results.size)
        assertEquals("Ananya", results[0].studentName)
        assertEquals(1, results[0].score)

        // The same events arriving again (a retried send) are not stored twice.
        classroom.ingest(deviceDb.dao().pending(10) + emptyList())
        assertEquals(1, classroom.results(quiz.quizId).first().size)
        assertEquals(0, deviceDb.dao().pending(10).size)
    }
}
