package app.practicepal.engine

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SelectionTest {
    private val clock = FakeClock()
    private val store = InMemoryLearnerStore()
    private val engine = PracticeEngine(sampleItems(), store, clock = clock)
    private val student = "s1"

    private fun setMastery(vararg pairs: Pair<String, Double>) {
        val state = store.load(student)
        store.save(student, state.copy(topics = state.topics + pairs.map { (t, p) -> t to TopicState(p) }))
    }

    @Test
    fun `a new student starts on the first topic with the item closest to the target difficulty`() {
        val s = engine.nextItem(student)
        assertEquals("le", s.topic)
        assertEquals(0.3, s.mastery, EPS)
        assertEquals(-0.4, s.targetDifficulty, EPS)
        // |0 - (-0.4)| = 0.4 beats |-1 - (-0.4)| = 0.6.
        assertEquals(id("le", 0), s.item.id)
        assertEquals(SelectionReason.LOWEST_MASTERY, s.reason)
    }

    @Test
    fun `chooses the topic with the lowest mastery`() {
        setMastery("le" to 0.8, "poly" to 0.6, "cg" to 0.2, "ns" to 0.5)
        assertEquals("cg", engine.nextItem(student).topic)
    }

    @Test
    fun `difficulty follows two times mastery minus one`() {
        for ((mastery, expected) in listOf(0.0 to -1, 0.2 to -1, 0.5 to 0, 0.75 to 0, 0.8 to 1, 0.94 to 1)) {
            setMastery("le" to mastery, "poly" to 0.99, "cg" to 0.99, "ns" to 0.99)
            val s = engine.nextItem(student)
            assertEquals(2 * mastery - 1, s.targetDifficulty, EPS)
            assertEquals(id("le", expected), s.item.id, "mastery $mastery")
        }
    }

    @Test
    fun `a wrong answer makes the next item easier`() {
        val first = engine.nextItem(student)
        engine.record(student, first.item.id, correct = false)
        val next = engine.nextItem(student)
        assertEquals(first.topic, next.topic)
        assertTrue(next.item.difficulty < first.item.difficulty, "${next.item.difficulty} vs ${first.item.difficulty}")
    }

    @Test
    fun `picks only unseen items while any remain`() {
        val picked = mutableListOf<String>()
        repeat(5) {
            val s = engine.nextItem(student, pinnedTopic = "poly")
            assertFalse(s.reusedSeenItem)
            picked += s.item.id
            engine.record(student, s.item.id, correct = false)
        }
        assertEquals(5, picked.toSet().size, "each item in the topic is served once: $picked")
    }

    @Test
    fun `reuses a seen item once a topic is exhausted, never the one just answered`() {
        repeat(5) { engine.record(student, engine.nextItem(student, "poly").item.id, correct = false) }
        val last = store.load(student).lastItemId
        val s = engine.nextItem(student, "poly")
        assertTrue(s.reusedSeenItem)
        assertTrue(s.item.id != last)
    }

    @Test
    fun `skips mastered topics`() {
        setMastery("le" to 0.97, "poly" to 0.96, "cg" to 0.95, "ns" to 0.94)
        assertEquals("ns", engine.nextItem(student).topic)
    }

    @Test
    fun `a pinned topic is the only topic used`() {
        setMastery("le" to 0.1, "poly" to 0.9)
        val s = engine.nextItem(student, pinnedTopic = "poly")
        assertEquals("poly", s.topic)
        assertTrue(s.pinned)
        assertEquals(id("poly", 1), s.item.id) // target 0.8
    }

    @Test
    fun `a pinned topic that is mastered is still served, as an early review`() {
        setMastery("poly" to 0.99)
        val s = engine.nextItem(student, pinnedTopic = "poly")
        assertEquals("poly", s.topic)
        assertEquals(SelectionReason.EARLY_REVIEW, s.reason)
    }

    @Test
    fun `an unknown pinned topic is rejected`() {
        assertFailsWith<IllegalArgumentException> { engine.nextItem(student, pinnedTopic = "trigonometry") }
    }

    @Test
    fun `when every topic is mastered the one due soonest is reviewed early`() {
        val day = Clock.DAY_MILLIS
        store.save(
            student,
            LearnerState(
                topics = mapOf(
                    "le" to TopicState(0.99, 0, clock.now + 2 * day),
                    "poly" to TopicState(0.99, 0, clock.now + 1 * day),
                    "cg" to TopicState(0.99, 0, clock.now + 3 * day),
                    "ns" to TopicState(0.99, 0, clock.now + 4 * day),
                ),
            ),
        )
        val s = engine.nextItem(student)
        assertEquals("poly", s.topic)
        assertEquals(SelectionReason.EARLY_REVIEW, s.reason)
    }

    @Test
    fun `students do not share state`() {
        engine.record("a", id("le", 0), correct = true)
        assertEquals(0.3, engine.mastery("b", "le"), EPS)
        assertTrue(engine.mastery("a", "le") > 0.3)
    }

    @Test
    fun `explain names the topic, mastery and target`() {
        setMastery("le" to 0.9, "poly" to 0.9, "cg" to 0.25, "ns" to 0.9)
        val engine = PracticeEngine(sampleItems(), store, clock = clock, topicNames = mapOf("cg" to "Coordinate geometry"))
        val text = engine.explain(student)
        assertEquals(
            "Coordinate geometry is your weakest topic at 25% mastery, so the next item is cg2 " +
                "with difficulty −1, the closest to the target of −0.5.",
            text,
        )
    }

    @Test
    fun `explain mentions a pinned topic and a due revision`() {
        store.save(student, LearnerState(topics = mapOf("ns" to TopicState(0.97, 1, clock.now - 1))))
        val text = engine.explain(student, pinnedTopic = "ns")
        assertTrue(text.startsWith("Your class has pinned ns. ns is mastered (97%) and due for revision"), text)
    }
}
