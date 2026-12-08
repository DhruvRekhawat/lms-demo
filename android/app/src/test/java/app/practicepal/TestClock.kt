package app.practicepal

import app.practicepal.core.DeviceClock

class TestClock(var elapsed: Long = 1_000_000L, var wall: Long = 1_765_000_000_000L, var boot: Int = 7) : DeviceClock {
    override fun elapsedRealtime() = elapsed
    override fun wallMillis() = wall
    override fun bootCount() = boot
    fun advance(ms: Long) {
        elapsed += ms
        wall += ms
    }
}
