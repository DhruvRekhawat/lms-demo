package app.practicepal.engine

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RevisionTest {
    private val clock = FakeClock()
    private val store = InMemoryLearnerStore()
    private val engine = PracticeEngine(sampleItems(), store, clock = clock)
    private val student = "s1"
    private val day = Clock.DAY_MILLIS

    /** Answers MCQ items in [topic] correctly until it is mastered; returns when that happened. */
    private fun master(topic: String): Long {
        var guard = 0
        while (!engine.isMastered(student, topic)) {
            engine.record(student, id(topic, -2), correct = true) // -2 is an MCQ item
            check(++guard < 20)
        }
        return clock.now
    }

    private fun answerRevision(topic: String, correct: Boolean) {
        val s = engine.nextItem(student)
        assertEquals(topic, s.topic)
        assertEquals(SelectionReason.REVISION_DUE, s.reason)
        engine.record(student, s.item.id, correct)
    }

    @Test
    fun `a newly mastered topic is due after two days`() {
        val masteredAt = master("le")
        assertEquals(masteredAt + 2 * day, engine.topicState(student, "le").nextReviewAtMillis)

        clock.advanceDays(1.99)
        assertNotEquals("le", engine.nextItem(student).topic)

        clock.advanceDays(0.01)
        val s = engine.nextItem(student)
        assertEquals("le", s.topic)
        assertEquals(SelectionReason.REVISION_DUE, s.reason)
    }

    @Test
    fun `successful revisions space out over 2, 5, 12 and 30 days, then stay at 30`() {
        master("le")
        val gaps = mutableListOf<Long>()
        var dueAt = engine.topicState(student, "le").nextReviewAtMillis!!
        repeat(5) {
            clock.now = dueAt
            answerRevision("le", correct = true)
            val next = engine.topicState(student, "le").nextReviewAtMillis!!
            gaps += (next - clock.now) / day
            dueAt = next
        }
        assertEquals(listOf(5L, 12L, 30L, 30L, 30L), gaps)
    }

    @Test
    fun `a due revision comes before the weakest unmastered topic`() {
        master("le")
        clock.advanceDays(2.0)
        assertEquals("le", engine.nextItem(student).topic) // the other topics are still at 0.3
    }

    @Test
    fun `an error in a revision brings the topic back at once`() {
        master("le")
        clock.advanceDays(2.0)
        answerRevision("le", correct = false)
        val state = engine.topicState(student, "le")
        assertTrue(state.pKnown < 0.95)
        assertNull(state.nextReviewAtMillis)
        assertEquals(0, state.revisionStage)
        assertEquals("le", engine.nextItem(student, pinnedTopic = "le").topic)
    }

    @Test
    fun `after an error the revision ladder restarts at two days`() {
        master("le")
        // Climb to the 12-day step.
        repeat(2) {
            clock.now = engine.topicState(student, "le").nextReviewAtMillis!!
            answerRevision("le", correct = true)
        }
        assertEquals(2, engine.topicState(student, "le").revisionStage)

        clock.now = engine.topicState(student, "le").nextReviewAtMillis!!
        answerRevision("le", correct = false)
        val remasteredAt = master("le")
        assertEquals(remasteredAt + 2 * day, engine.topicState(student, "le").nextReviewAtMillis)
    }

    @Test
    fun `an error that leaves the topic mastered still brings it back sooner`() {
        val now = clock.now
        store.save(student, LearnerState(topics = mapOf("le" to TopicState(0.9999, 3, now + 30 * day))))
        engine.record(student, id("le", -2), correct = false)
        val state = engine.topicState(student, "le")
        assertTrue(state.pKnown >= 0.95, "still mastered: ${state.pKnown}")
        assertEquals(0, state.revisionStage)
        assertEquals(now + 2 * day, state.nextReviewAtMillis)
    }

    @Test
    fun `a correct answer before the due date keeps the schedule`() {
        master("le")
        val due = engine.topicState(student, "le").nextReviewAtMillis
        clock.advanceDays(1.0)
        engine.record(student, id("le", 0), correct = true)
        assertEquals(due, engine.topicState(student, "le").nextReviewAtMillis)
        assertEquals(0, engine.topicState(student, "le").revisionStage)
    }
}
