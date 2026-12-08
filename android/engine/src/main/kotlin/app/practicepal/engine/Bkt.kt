package app.practicepal.engine

/** The BKT update rule, kept separate from state handling so each step can be tested. */
object Bkt {

    /** p(G) for one response, raised for a correct answer that came after a hint. */
    fun guessFor(type: ItemType, correct: Boolean, hintsUsed: Int, params: BktParams): Double {
        val base = when (type) {
            ItemType.MCQ -> params.pGuessMcq
            ItemType.NUMERIC -> params.pGuessNumeric
        }
        return if (correct && hintsUsed > 0) maxOf(base, params.pGuessAfterHint) else base
    }

    /** p(L | answer): the posterior that the topic was known, given this answer. */
    fun posterior(pKnown: Double, correct: Boolean, slip: Double, guess: Double): Double {
        val known: Double
        val unknown: Double
        if (correct) {
            known = pKnown * (1 - slip)
            unknown = (1 - pKnown) * guess
        } else {
            known = pKnown * slip
            unknown = (1 - pKnown) * (1 - guess)
        }
        val total = known + unknown
        // Only reachable with degenerate parameters (e.g. p(L)=0 and p(G)=0 on a correct answer).
        return if (total == 0.0) pKnown else known / total
    }

    /** Full update: posterior, then the chance of learning on this step. */
    fun update(pKnown: Double, correct: Boolean, slip: Double, guess: Double, transit: Double): Double {
        val post = posterior(pKnown, correct, slip, guess)
        return post + (1 - post) * transit
    }
}
