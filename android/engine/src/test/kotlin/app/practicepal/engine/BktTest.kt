package app.practicepal.engine

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class BktTest {
    private val p = BktParams()

    private fun step(pKnown: Double, type: ItemType, correct: Boolean, hints: Int = 0) =
        Bkt.update(pKnown, correct, p.pSlip, Bkt.guessFor(type, correct, hints, p), p.pTransit)

    @Test
    fun `defaults match the brief`() {
        assertEquals(0.3, p.pInit)
        assertEquals(0.15, p.pTransit)
        assertEquals(0.1, p.pSlip)
        assertEquals(0.25, p.pGuessMcq)
        assertEquals(0.0, p.pGuessNumeric)
        assertEquals(0.5, p.pGuessAfterHint)
        assertEquals(0.95, p.masteryThreshold)
        assertEquals(listOf(2, 5, 12, 30), p.revisionIntervalsDays)
    }

    @Test
    fun `correct MCQ answer raises mastery`() {
        // posterior = .3*.9 / (.3*.9 + .7*.25) = .606742; then + (1-post)*.15
        assertEquals(0.665730, step(0.3, ItemType.MCQ, correct = true), EPS)
    }

    @Test
    fun `wrong MCQ answer lowers mastery`() {
        // posterior = .3*.1 / (.3*.1 + .7*.75) = .054054; then + (1-post)*.15
        assertEquals(0.195946, step(0.3, ItemType.MCQ, correct = false), EPS)
    }

    @Test
    fun `numeric items use a guess probability of zero`() {
        assertEquals(0.0, Bkt.guessFor(ItemType.NUMERIC, correct = true, hintsUsed = 0, p))
        // With p(G) = 0 a correct answer can only come from knowing the topic.
        assertEquals(1.0, step(0.3, ItemType.NUMERIC, correct = true), EPS)
        // posterior = .03 / (.03 + .7) = .041096; then + (1-post)*.15
        assertEquals(0.184932, step(0.3, ItemType.NUMERIC, correct = false), EPS)
    }

    @Test
    fun `posterior and learning step are applied in that order`() {
        val post = Bkt.posterior(0.3, correct = true, slip = 0.1, guess = 0.25)
        assertEquals(0.606742, post, EPS)
        assertEquals(post + (1 - post) * 0.15, Bkt.update(0.3, true, 0.1, 0.25, 0.15), EPS)
    }

    @Test
    fun `a correct answer after a hint uses a guess probability of one half`() {
        assertEquals(0.5, Bkt.guessFor(ItemType.MCQ, correct = true, hintsUsed = 1, p))
        assertEquals(0.5, Bkt.guessFor(ItemType.NUMERIC, correct = true, hintsUsed = 3, p))
        // posterior = .27 / (.27 + .7*.5) = .435484; then + (1-post)*.15
        assertEquals(0.520161, step(0.3, ItemType.MCQ, correct = true, hints = 1), EPS)
        assertEquals(0.520161, step(0.3, ItemType.NUMERIC, correct = true, hints = 2), EPS)
    }

    @Test
    fun `hint-weakened evidence raises mastery less than an unaided answer`() {
        for (type in ItemType.entries) {
            for (start in listOf(0.1, 0.3, 0.6, 0.9)) {
                val unaided = step(start, type, correct = true)
                val hinted = step(start, type, correct = true, hints = 1)
                assertTrue(hinted < unaided, "$type from $start: $hinted should be below $unaided")
                assertTrue(hinted > start, "a hinted correct answer is still evidence of learning")
            }
        }
    }

    @Test
    fun `hints do not change the update for a wrong answer`() {
        assertEquals(p.pGuessMcq, Bkt.guessFor(ItemType.MCQ, correct = false, hintsUsed = 3, p))
        assertEquals(step(0.3, ItemType.MCQ, false), step(0.3, ItemType.MCQ, false, hints = 3), EPS)
    }

    @Test
    fun `repeated correct answers converge towards mastery`() {
        var pKnown = p.pInit
        repeat(5) { pKnown = step(pKnown, ItemType.MCQ, correct = true) }
        assertTrue(pKnown >= p.masteryThreshold, "five correct MCQ answers should reach mastery, got $pKnown")
    }
}
