package app.practicepal.quiz

import app.practicepal.core.DeviceClock

/**
 * Anchors a quiz's timer to this device's monotonic clock.
 *
 * The teacher's phone says how long the quiz has been running ([teacherElapsedMs], measured on
 * its own monotonic clock). From then on this device adds its own monotonic time, so changing
 * the system time on either phone neither stops nor extends the timer. After a reboot the
 * monotonic clock restarts, so wall time since receipt is used instead (never negative).
 */
data class QuizAnchor(
    val teacherElapsedMs: Long,
    val receivedElapsedRealtime: Long,
    val receivedBootCount: Int,
    val receivedWallMillis: Long,
) {
    fun elapsedMs(clock: DeviceClock): Long {
        val sinceReceipt = if (clock.bootCount() == receivedBootCount) {
            clock.elapsedRealtime() - receivedElapsedRealtime
        } else {
            clock.wallMillis() - receivedWallMillis
        }
        return teacherElapsedMs + maxOf(0L, sinceReceipt)
    }

    fun remainingMs(durationSec: Int, clock: DeviceClock): Long =
        (durationSec * 1000L - elapsedMs(clock)).coerceAtLeast(0L)

    companion object {
        fun now(teacherElapsedMs: Long, clock: DeviceClock) =
            QuizAnchor(teacherElapsedMs, clock.elapsedRealtime(), clock.bootCount(), clock.wallMillis())
    }
}

/** A quiz as issued by the teacher. */
data class QuizDefinition(
    val id: String,
    val title: String,
    val classId: String,
    val itemIds: List<String>,
    val durationSec: Int,
    val teacherName: String,
) {
    init {
        require(itemIds.isNotEmpty()) { "a quiz needs items" }
        require(durationSec > 0) { "duration must be positive" }
    }
}

/** The quiz this device is currently running, with its timer anchor. */
data class ActiveQuiz(val definition: QuizDefinition, val anchor: QuizAnchor) {
    fun remainingMs(clock: DeviceClock) = anchor.remainingMs(definition.durationSec, clock)
}
