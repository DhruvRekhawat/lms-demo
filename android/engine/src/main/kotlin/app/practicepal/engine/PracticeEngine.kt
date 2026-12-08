package app.practicepal.engine

import kotlin.math.abs
import kotlin.math.roundToInt

/** Why a topic was chosen for the next item. */
enum class SelectionReason {
    /** A mastered topic has reached its revision date. */
    REVISION_DUE,

    /** The topic with the lowest mastery below the threshold. */
    LOWEST_MASTERY,

    /** Every candidate topic is mastered and none is due, so the one due soonest is reviewed early. */
    EARLY_REVIEW,
}

data class Selection(
    val item: EngineItem,
    val topic: String,
    val mastery: Double,
    /** The difficulty the item was matched to: 2 × mastery − 1. */
    val targetDifficulty: Double,
    val reason: SelectionReason,
    /** True when the class has pinned this topic. */
    val pinned: Boolean,
    /** True when every item in the topic had been seen, so a seen item is reused. */
    val reusedSeenItem: Boolean,
)

/**
 * The learner model: per-topic Bayesian Knowledge Tracing, item selection, spaced revision
 * and plain-language explanations.
 *
 * Rules where the brief leaves room, applied consistently:
 * - A mastered topic that is due for revision is served before the lowest-mastery rule.
 * - Any error in a topic restarts its revision ladder, so it returns sooner: at once if
 *   mastery falls below the threshold, otherwise after the first interval.
 * - When every item in a topic has been seen, the closest-difficulty item is reused,
 *   but never the item answered just before.
 * - When every candidate topic is mastered and none is due, the one due soonest is reviewed early.
 */
class PracticeEngine(
    items: List<EngineItem>,
    private val store: LearnerStore,
    private val params: BktParams = BktParams(),
    private val clock: Clock = Clock.SYSTEM,
    /** Topic id to display name, used by [explain]. Falls back to the id. */
    private val topicNames: Map<String, String> = emptyMap(),
) {
    private val itemsById: Map<String, EngineItem> = items.associateBy { it.id }

    /** Topics in the order they first appear in the content. */
    val topics: List<String> = items.map { it.topic }.distinct()

    init {
        require(items.isNotEmpty()) { "need at least one item" }
        require(itemsById.size == items.size) { "item ids must be unique" }
    }

    fun mastery(studentId: String, topic: String): Double = topicState(store.load(studentId), topic).pKnown

    fun isMastered(studentId: String, topic: String): Boolean = mastery(studentId, topic) >= params.masteryThreshold

    fun topicState(studentId: String, topic: String): TopicState = topicState(store.load(studentId), topic)

    /** Updates the model after one answer and returns the topic's new state. */
    fun record(studentId: String, itemId: String, correct: Boolean, hintsUsed: Int = 0): TopicState {
        require(hintsUsed >= 0) { "hintsUsed cannot be negative" }
        val item = itemsById[itemId] ?: throw IllegalArgumentException("unknown item $itemId")
        val now = clock.nowMillis()
        val state = store.load(studentId)
        val before = topicState(state, item.topic)

        val guess = Bkt.guessFor(item.type, correct, hintsUsed, params)
        val pKnown = Bkt.update(before.pKnown, correct, params.pSlip, guess, params.pTransit)
        val after = schedule(before, pKnown, correct, now)

        store.save(
            studentId,
            state.copy(
                topics = state.topics + (item.topic to after),
                seen = state.seen + (item.id to now),
                lastItemId = item.id,
            ),
        )
        return after
    }

    private fun schedule(before: TopicState, pKnown: Double, correct: Boolean, now: Long): TopicState {
        val wasMastered = before.pKnown >= params.masteryThreshold
        val isMastered = pKnown >= params.masteryThreshold
        val wasDue = wasMastered && before.nextReviewAtMillis != null && now >= before.nextReviewAtMillis
        val lastStage = params.revisionIntervalsDays.lastIndex

        val stage = when {
            !correct -> 0
            wasDue && isMastered -> minOf(before.revisionStage + 1, lastStage)
            else -> before.revisionStage
        }
        val nextReview = when {
            !isMastered -> null
            // Newly mastered, mastered again after an error, or a revision just passed.
            !wasMastered || !correct || wasDue -> now + params.revisionIntervalsDays[stage] * Clock.DAY_MILLIS
            // A mastered topic answered early (for example in a quiz) keeps its schedule.
            else -> before.nextReviewAtMillis
        }
        return TopicState(pKnown = pKnown, revisionStage = stage, nextReviewAtMillis = nextReview)
    }

    /** Picks the next item for a student, or for the class's pinned topic if one is set. */
    fun nextItem(studentId: String, pinnedTopic: String? = null): Selection {
        val state = store.load(studentId)
        val now = clock.nowMillis()
        val candidates = if (pinnedTopic != null) {
            require(pinnedTopic in topics) { "unknown topic $pinnedTopic" }
            listOf(pinnedTopic)
        } else {
            topics
        }
        val states = candidates.map { it to topicState(state, it) }

        val due = states
            .filter { (_, s) -> s.pKnown >= params.masteryThreshold && s.nextReviewAtMillis != null && now >= s.nextReviewAtMillis }
            .minByOrNull { (_, s) -> s.nextReviewAtMillis!! }
        val learning = states
            .filter { (_, s) -> s.pKnown < params.masteryThreshold }
            .minByOrNull { (_, s) -> s.pKnown } // ties keep content order
        val (topic, reason) = when {
            due != null -> due.first to SelectionReason.REVISION_DUE
            learning != null -> learning.first to SelectionReason.LOWEST_MASTERY
            else -> states.minBy { (_, s) -> s.nextReviewAtMillis ?: Long.MAX_VALUE }.first to SelectionReason.EARLY_REVIEW
        }

        val mastery = topicState(state, topic).pKnown
        val target = 2 * mastery - 1
        val inTopic = itemsById.values.filter { it.topic == topic }
        val unseen = inTopic.filter { it.id !in state.seen }
        val pool = unseen.ifEmpty { inTopic.filter { it.id != state.lastItemId }.ifEmpty { inTopic } }
        val item = pool.minWith(
            compareBy<EngineItem>({ abs(it.difficulty - target) }, { it.difficulty }, { state.seen[it.id] ?: 0L }, { it.id }),
        )
        return Selection(
            item = item,
            topic = topic,
            mastery = mastery,
            targetDifficulty = target,
            reason = reason,
            pinned = pinnedTopic != null,
            reusedSeenItem = unseen.isEmpty(),
        )
    }

    /** A plain sentence saying why the next item was picked. */
    fun explain(studentId: String, pinnedTopic: String? = null): String {
        val s = nextItem(studentId, pinnedTopic)
        val name = topicNames[s.topic] ?: s.topic
        val percent = (s.mastery * 100).roundToInt()
        val difficulty = formatSigned(s.item.difficulty)
        val target = formatSigned(s.targetDifficulty)
        val scope = if (s.pinned) "Your class has pinned $name. " else ""
        val why = when (s.reason) {
            SelectionReason.REVISION_DUE ->
                "$name is mastered ($percent%) and due for revision, so"
            SelectionReason.LOWEST_MASTERY ->
                if (s.pinned) "Your mastery there is $percent%, so"
                else "$name is your weakest topic at $percent% mastery, so"
            SelectionReason.EARLY_REVIEW ->
                if (s.pinned) "You have mastered it ($percent%), so for an early review"
                else "Every topic is mastered, so for an early review of $name, the topic due soonest,"
        }
        val reuse = if (s.reusedSeenItem) " You have seen every $name item, so this one is a repeat." else ""
        return "$scope$why the next item is ${s.item.id} with difficulty $difficulty, " +
            "the closest to the target of $target.$reuse"
    }

    private fun topicState(state: LearnerState, topic: String): TopicState =
        state.topics[topic] ?: TopicState(pKnown = params.pInit)

    private fun formatSigned(value: Double): String {
        val rounded = (value * 10).roundToInt() / 10.0
        val text = if (rounded == rounded.toInt().toDouble()) rounded.toInt().toString() else rounded.toString()
        return if (rounded > 0) "+$text" else text.replace("-", "−")
    }
}
