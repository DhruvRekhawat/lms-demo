package app.practicepal.engine

/**
 * Bayesian Knowledge Tracing parameters. The defaults must match content/bkt_params.json,
 * which the server reads to replay the same model (a unit test checks they agree).
 */
data class BktParams(
    /** p(L0): probability the topic is known before any answer. */
    val pInit: Double = 0.3,
    /** p(T): probability of learning the topic on each answer. */
    val pTransit: Double = 0.15,
    /** p(S): probability of a wrong answer despite knowing the topic. */
    val pSlip: Double = 0.1,
    /** p(G) for multiple-choice items. */
    val pGuessMcq: Double = 0.25,
    /** p(G) for numeric-entry items. */
    val pGuessNumeric: Double = 0.0,
    /** p(G) used for a correct answer given after any hint: weaker evidence of knowing. */
    val pGuessAfterHint: Double = 0.5,
    /** A topic counts as mastered at or above this probability. */
    val masteryThreshold: Double = 0.95,
    /** Days until a mastered topic returns, one step per successful revision. */
    val revisionIntervalsDays: List<Int> = listOf(2, 5, 12, 30),
) {
    init {
        listOf(pInit, pTransit, pSlip, pGuessMcq, pGuessNumeric, pGuessAfterHint, masteryThreshold)
            .forEach { require(it in 0.0..1.0) { "probabilities must be in [0, 1]" } }
        require(revisionIntervalsDays.isNotEmpty()) { "need at least one revision interval" }
    }
}
