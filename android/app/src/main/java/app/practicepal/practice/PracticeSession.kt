package app.practicepal.practice

import app.practicepal.content.Content
import app.practicepal.content.Item
import app.practicepal.core.DeviceClock
import app.practicepal.core.Events
import app.practicepal.data.Kv
import app.practicepal.data.KvEntity
import app.practicepal.data.PracticeDb
import app.practicepal.engine.ItemType
import app.practicepal.engine.PracticeEngine
import app.practicepal.engine.Scoring
import app.practicepal.engine.Selection
import app.practicepal.security.StudentCard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId

/** Where the student is with the current practice item. */
enum class PracticePhase {
    /** Answer field open. After a hint this is a retry. */
    ANSWERING,

    /** The last answer was wrong and another hint is available: show "Need a hint?". */
    WRONG,

    /** Answered correctly: feedback and the worked solution. */
    CORRECT,

    /** Not solved: the worked solution, shown only after the whole hint ladder (or at once for items without hints). */
    SOLUTION,

    /** Today's set is complete. */
    FINISHED,
}

data class PracticeState(
    /** 1-based position in today's set. */
    val number: Int,
    val total: Int,
    val item: Item,
    val selection: Selection,
    val phase: PracticePhase,
    val response: String = "",
    /** Hints revealed so far for this item (0 to 3). */
    val hintsShown: Int = 0,
    /** The MCQ options already tried and found wrong, to mark them. */
    val wrongChoices: Set<Int> = emptySet(),
    /** Topic mastery before and after this item's answers, for the feedback line. */
    val masteryBefore: Double,
    val masteryAfter: Double,
) {
    val hasHints: Boolean get() = item.hints.isNotEmpty()
    val allHintsShown: Boolean get() = hasHints && hintsShown >= item.hints.size
    val itemDone: Boolean get() = phase == PracticePhase.CORRECT || phase == PracticePhase.SOLUTION

    /** True when "Need a hint?" (or "Another hint") can be offered: only after a wrong answer. */
    val canTakeHint: Boolean
        get() = hasHints && hintsShown < item.hints.size &&
            (phase == PracticePhase.WRONG || (phase == PracticePhase.ANSWERING && hintsShown > 0))

    /** The full solution can be asked for once the whole ladder is shown. */
    val canShowSolution: Boolean get() = allHintsShown && !itemDone && phase != PracticePhase.FINISHED
}

/**
 * Today's practice: [SET_SIZE] items chosen one at a time by the learner model, so each answer
 * changes what comes next.
 *
 * Hint ladder: a wrong answer offers "Need a hint?". Each hint (rethink, concept reminder, worked
 * step) re-opens the answer for one retry. The full solution appears only after all three hints;
 * items without a ladder show the solution after the first wrong answer. Every answer is recorded
 * in the learner model, with the number of hints seen, so a correct answer after a hint counts as
 * weaker evidence. Every answer is also queued for the teacher phone.
 *
 * How many items are done today is kept in the student's database, so the count survives a
 * sign-out or a force-close.
 */
class PracticeSession(
    private val db: PracticeDb,
    private val card: StudentCard,
    private val content: Content,
    private val clock: DeviceClock,
    /** Where events for the teacher phone wait (device database). */
    private val outbox: PracticeDb,
    private val engine: PracticeEngine,
    /** The topic the class has pinned, if any. */
    private val pinnedTopic: () -> String?,
    private val zone: ZoneId = ZoneId.systemDefault(),
) {
    private val _state = MutableStateFlow<PracticeState?>(null)
    val state: StateFlow<PracticeState?> = _state.asStateFlow()

    /** Items done today, read from the student's database. */
    suspend fun doneToday(): Int = io { doneTodayNow() }

    /** Picks the first item (or the next one after those done today). */
    suspend fun start(): PracticeState = io {
        val done = doneTodayNow()
        if (done >= SET_SIZE) finishedState(done) else pick(done + 1)
    }.also { _state.value = it }

    fun setResponse(response: String) {
        val s = _state.value ?: return
        if (s.phase == PracticePhase.ANSWERING) _state.value = s.copy(response = response)
    }

    /** Checks the current answer, updates the learner model and queues the event. */
    suspend fun checkAnswer(): PracticeState {
        val s = _state.value ?: error("not started")
        check(s.phase == PracticePhase.ANSWERING) { "nothing to check" }
        if (s.response.isBlank()) return s
        val correct = isCorrect(s.item, s.response)
        val after = io {
            val topicState = engine.record(card.studentId, s.item.id, correct, s.hintsShown)
            outbox.dao().enqueue(
                listOf(Events.answer(card.classId, card.studentId, s.item, correct, s.hintsShown, "practice", null, clock.wallMillis())),
            )
            topicState.pKnown
        }
        val next = when {
            correct -> s.copy(phase = PracticePhase.CORRECT, masteryAfter = after)
            s.hasHints && !s.allHintsShown -> s.copy(
                phase = PracticePhase.WRONG,
                masteryAfter = after,
                wrongChoices = s.wrongChoices + listOfNotNull(s.choice()),
            )
            else -> s.copy(phase = PracticePhase.SOLUTION, masteryAfter = after, wrongChoices = s.wrongChoices + listOfNotNull(s.choice()))
        }
        if (next.itemDone) io { markItemDone() }
        _state.value = next
        return next
    }

    /**
     * Reveals the next step of the hint ladder and re-opens the answer for a retry. The ladder
     * starts only after a wrong answer; once started, the student may climb it without answering.
     */
    fun nextHint(): PracticeState {
        val s = _state.value ?: error("not started")
        check(s.canTakeHint) { "no hint to show" }
        return s.copy(phase = PracticePhase.ANSWERING, hintsShown = s.hintsShown + 1, response = "").also { _state.value = it }
    }

    /** After all three hints the student may ask for the full solution without answering again. */
    suspend fun showSolution(): PracticeState {
        val s = _state.value ?: error("not started")
        check(s.canShowSolution) { "the solution comes after all three hints" }
        io { markItemDone() }
        return s.copy(phase = PracticePhase.SOLUTION).also { _state.value = it }
    }

    /** Moves to the next item, or to the end of today's set. */
    suspend fun next(): PracticeState {
        val s = _state.value ?: error("not started")
        check(s.itemDone) { "finish this item first" }
        return io {
            val done = doneTodayNow()
            if (done >= SET_SIZE) finishedState(done) else pick(done + 1)
        }.also { _state.value = it }
    }

    private fun pick(number: Int): PracticeState {
        val selection = engine.nextItem(card.studentId, validPin())
        val item = content.item(selection.item.id)
        return PracticeState(
            number = number,
            total = SET_SIZE,
            item = item,
            selection = selection,
            phase = PracticePhase.ANSWERING,
            masteryBefore = selection.mastery,
            masteryAfter = selection.mastery,
        )
    }

    private fun finishedState(done: Int): PracticeState {
        val last = _state.value
        val selection = engine.nextItem(card.studentId, validPin())
        return PracticeState(
            number = done,
            total = SET_SIZE,
            item = last?.item ?: content.item(selection.item.id),
            selection = last?.selection ?: selection,
            phase = PracticePhase.FINISHED,
            masteryBefore = last?.masteryBefore ?: selection.mastery,
            masteryAfter = last?.masteryAfter ?: selection.mastery,
        )
    }

    private fun validPin(): String? = pinnedTopic()?.takeIf { pin -> content.topics.any { it.id == pin } }

    private fun today(): String = Instant.ofEpochMilli(clock.wallMillis()).atZone(zone).toLocalDate().toString()

    private fun doneTodayNow(): Int {
        val dao = db.dao()
        return if (dao.kv(Kv.PRACTICE_DAY) == today()) dao.kv(Kv.PRACTICE_DONE)?.toIntOrNull() ?: 0 else 0
    }

    private fun markItemDone() {
        val done = doneTodayNow() + 1
        db.runInTransaction {
            db.dao().putKv(KvEntity(Kv.PRACTICE_DAY, today()))
            db.dao().putKv(KvEntity(Kv.PRACTICE_DONE, done.toString()))
        }
    }

    private fun PracticeState.choice(): Int? = if (item.type == ItemType.MCQ) response.toIntOrNull() else null

    private fun isCorrect(item: Item, response: String): Boolean = when (item.type) {
        ItemType.MCQ -> response.toIntOrNull()?.let { Scoring.isCorrectChoice(item.toEngineItem(), it) } ?: false
        ItemType.NUMERIC -> Scoring.isCorrectNumeric(item.toEngineItem(), response)
    }

    private suspend fun <T> io(block: () -> T): T = withContext(Dispatchers.IO) { block() }

    companion object {
        const val SET_SIZE = 5
    }
}
