package app.practicepal

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.practicepal.content.ContentLoader
import app.practicepal.data.PracticeDb
import app.practicepal.data.RoomLearnerStore
import app.practicepal.engine.Bkt
import app.practicepal.engine.BktParams
import app.practicepal.engine.Clock
import app.practicepal.engine.PracticeEngine
import app.practicepal.practice.PracticePhase
import app.practicepal.practice.PracticeSession
import app.practicepal.security.StudentCard
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.ZoneOffset

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = android.app.Application::class)
class PracticeSessionTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val content = ContentLoader.load(context)
    private val clock = TestClock()
    private val deviceDb = PracticeDb.inMemory(context)
    private val studentDb = PracticeDb.inMemory(context)
    private val card = StudentCard("S-001", "IX-A", "Ananya")
    private var pinned: String? = null

    private fun engine() = PracticeEngine(
        content.items.map { it.toEngineItem() }, RoomLearnerStore(studentDb, card.studentId), BktParams(), Clock { clock.wall },
    )

    private fun session() = PracticeSession(studentDb, card, content, clock, deviceDb, engine(), { pinned }, ZoneOffset.UTC)

    private fun events() = deviceDb.dao().pending(100).map { JSONObject(it.payload) }

    @Test
    fun `a wrong answer opens the hint ladder and the solution comes only after all three hints`() = runBlocking {
        val s = session()
        val first = s.start()
        assertEquals("le-03", first.item.id) // weakest topic (all tied, content order), difficulty closest to 2×0.3−1
        assertFalse(first.canTakeHint) // no hint before a wrong answer

        s.setResponse("5")
        val wrong = s.checkAnswer()
        assertEquals(PracticePhase.WRONG, wrong.phase)
        assertTrue(wrong.canTakeHint)
        assertFalse(wrong.canShowSolution)
        assertThrows { runBlocking { s.showSolution() } }

        assertEquals(1, s.nextHint().hintsShown)
        assertFalse(s.state.value!!.canShowSolution)
        assertEquals(2, s.nextHint().hintsShown)
        val third = s.nextHint()
        assertEquals(3, third.hintsShown)
        assertEquals(PracticePhase.ANSWERING, third.phase) // still free to retry
        assertFalse(third.canTakeHint)
        assertTrue(third.canShowSolution)

        assertEquals(PracticePhase.SOLUTION, s.showSolution().phase)
        // Only the answer was recorded, not the hints.
        assertEquals(1, events().size)
    }

    @Test
    fun `after a wrong answer the next item is easier`() = runBlocking {
        val s = session()
        val first = s.start()
        s.setResponse("5")
        val wrong = s.checkAnswer()
        assertEquals(0.185, wrong.masteryAfter, 0.001) // numeric item: p(G) = 0
        repeat(3) { s.nextHint() }
        s.showSolution()

        val next = s.next()
        assertEquals(2, next.number)
        assertEquals("le-02", next.item.id)
        assertTrue(next.item.difficulty < first.item.difficulty)
    }

    @Test
    fun `a correct retry after a hint counts as weaker evidence and is queued for the teacher`() = runBlocking {
        val s = session()
        s.start()
        s.setResponse("5")
        val wrong = s.checkAnswer()
        s.nextHint()
        s.setResponse("৬") // Bengali digit six
        val right = s.checkAnswer()
        assertEquals(PracticePhase.CORRECT, right.phase)

        val p = BktParams()
        val weak = Bkt.update(wrong.masteryAfter, true, p.pSlip, p.pGuessAfterHint, p.pTransit)
        val strong = Bkt.update(wrong.masteryAfter, true, p.pSlip, p.pGuessNumeric, p.pTransit)
        assertEquals(weak, right.masteryAfter, 1e-9)
        assertTrue(right.masteryAfter < strong)

        val sent = events()
        assertEquals(2, sent.size)
        assertEquals(listOf(false, true), sent.map { it.getBoolean("correct") })
        assertEquals(listOf(0, 1), sent.map { it.getInt("hintsUsed") })
        assertTrue(sent.all { it.getString("source") == "practice" && it.getString("studentId") == "S-001" })
    }

    @Test
    fun `items without a hint ladder show the solution after a wrong answer, and a pinned topic is respected`() = runBlocking {
        pinned = "number_systems"
        val s = session()
        val first = s.start()
        assertEquals("number_systems", first.selection.topic)
        assertTrue(first.selection.pinned)
        assertTrue(first.item.hints.isEmpty())
        s.setResponse("0")
        assertEquals(PracticePhase.SOLUTION, s.checkAnswer().phase)
    }

    @Test
    fun `an unknown pinned topic is ignored`() = runBlocking {
        pinned = "not_a_topic"
        assertFalse(session().start().selection.pinned)
    }

    @Test
    fun `today's count survives a new session and resets the next day`() = runBlocking {
        val s = session()
        s.start()
        repeat(PracticeSession.SET_SIZE) { i ->
            val st = s.state.value!!
            assertEquals(i + 1, st.number)
            s.setResponse(st.item.answerText())
            assertEquals(PracticePhase.CORRECT, s.checkAnswer().phase)
            s.next()
        }
        assertEquals(PracticePhase.FINISHED, s.state.value!!.phase)

        val again = session()
        assertEquals(PracticeSession.SET_SIZE, again.doneToday())
        assertEquals(PracticePhase.FINISHED, again.start().phase)

        clock.advance(24 * 60 * 60 * 1000L)
        val tomorrow = session()
        assertEquals(0, tomorrow.doneToday())
        assertEquals(1, tomorrow.start().number)
    }

    @Test
    fun `progress shows each topic as mastered, in progress or not started, with revision days`() {
        val day = Clock.DAY_MILLIS
        val now = clock.wall
        val states = listOf(
            app.practicepal.data.TopicStateEntity("linear_equations", 0.97, 0, now + 2 * day - 1000),
            app.practicepal.data.TopicStateEntity("polynomials", 0.41, 0, null),
        )
        val rows = app.practicepal.practice.topicProgress(content, states, app.practicepal.content.Lang.EN, now)
        assertEquals(
            listOf(
                app.practicepal.ui.screens.TopicStatus.MASTERED,
                app.practicepal.ui.screens.TopicStatus.LEARNING,
                app.practicepal.ui.screens.TopicStatus.NOT_STARTED,
                app.practicepal.ui.screens.TopicStatus.NOT_STARTED,
            ),
            rows.map { it.status },
        )
        assertEquals(2, rows[0].reviseInDays)
        assertEquals(null, rows[1].reviseInDays)
        assertEquals(0.3, rows[2].mastery, 1e-9)
    }

    private fun app.practicepal.content.Item.answerText(): String = when (val a = answer) {
        is app.practicepal.engine.Answer.Choice -> a.index.toString()
        is app.practicepal.engine.Answer.Numeric -> a.value.toString()
    }

    private fun assertThrows(block: () -> Unit) {
        try {
            block()
            fail("expected an exception")
        } catch (_: IllegalStateException) {
        }
    }
}
