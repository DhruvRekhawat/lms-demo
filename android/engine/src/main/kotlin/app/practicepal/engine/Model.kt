package app.practicepal.engine

enum class ItemType { MCQ, NUMERIC }

/** The correct answer: an option index for MCQ items, a value for numeric ones. */
sealed interface Answer {
    data class Choice(val index: Int) : Answer
    data class Numeric(val value: Double) : Answer
}

/** What the engine needs to know about an item; texts stay in the app. */
data class EngineItem(
    val id: String,
    val topic: String,
    val difficulty: Double,
    val type: ItemType,
    val answer: Answer,
) {
    init {
        require(difficulty in -2.0..2.0) { "difficulty of $id must be in [-2, 2]" }
        require((type == ItemType.MCQ) == (answer is Answer.Choice)) { "answer of $id does not match its type" }
    }
}

/** One student's knowledge of one topic. */
data class TopicState(
    val pKnown: Double,
    /** Index into the revision intervals; reset to 0 by any error. */
    val revisionStage: Int = 0,
    /** When a mastered topic is next due for revision (epoch millis), or null when not mastered. */
    val nextReviewAtMillis: Long? = null,
)

/** Everything the engine stores for one student. */
data class LearnerState(
    val topics: Map<String, TopicState> = emptyMap(),
    /** Item id to the time it was last answered (epoch millis). */
    val seen: Map<String, Long> = emptyMap(),
    /** The item answered most recently, so a reused item is never repeated back to back. */
    val lastItemId: String? = null,
)
