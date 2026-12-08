package app.practicepal.engine

/** Injectable time source, so tests control revision timing. */
fun interface Clock {
    fun nowMillis(): Long

    companion object {
        val SYSTEM = Clock { System.currentTimeMillis() }
        const val DAY_MILLIS: Long = 24L * 60 * 60 * 1000
    }
}
