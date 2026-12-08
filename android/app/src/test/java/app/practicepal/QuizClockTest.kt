package app.practicepal

import app.practicepal.quiz.QuizAnchor
import org.junit.Assert.assertEquals
import org.junit.Test

class QuizClockTest {
    private val clock = TestClock()
    private val tenMinutes = 600

    @Test
    fun `counts down on the monotonic clock`() {
        val anchor = QuizAnchor.now(0, clock)
        clock.advance(65_000)
        assertEquals(535_000, anchor.remainingMs(tenMinutes, clock))
    }

    @Test
    fun `starts from the teacher's elapsed time`() {
        val anchor = QuizAnchor.now(teacherElapsedMs = 120_000, clock)
        assertEquals(480_000, anchor.remainingMs(tenMinutes, clock))
    }

    @Test
    fun `changing the system time does not change the timer`() {
        val anchor = QuizAnchor.now(0, clock)
        clock.advance(60_000)
        clock.wall -= 3_600_000 // student sets the clock back an hour
        assertEquals(540_000, anchor.remainingMs(tenMinutes, clock))
        clock.wall += 86_400_000 // or forward a day
        assertEquals(540_000, anchor.remainingMs(tenMinutes, clock))
    }

    @Test
    fun `after a reboot wall time since receipt is used, never less than zero`() {
        val anchor = QuizAnchor.now(0, clock)
        clock.advance(100_000)
        clock.boot += 1
        clock.elapsed = 10_000
        assertEquals(500_000, anchor.remainingMs(tenMinutes, clock))
        clock.wall -= 1_000_000 // clock set back before the quiz arrived: no extra time
        assertEquals(600_000, anchor.remainingMs(tenMinutes, clock))
    }

    @Test
    fun `remaining time stops at zero`() {
        val anchor = QuizAnchor.now(0, clock)
        clock.advance(700_000)
        assertEquals(0, anchor.remainingMs(tenMinutes, clock))
    }
}
