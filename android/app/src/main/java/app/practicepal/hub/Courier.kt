package app.practicepal.hub

import app.practicepal.core.Events
import app.practicepal.core.DeviceClock
import app.practicepal.data.PracticeDb
import app.practicepal.quiz.TeacherClassroom
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray

/** A way to hand events to the teacher phone; returns the ids it accepted, or null if unreachable. */
fun interface TeacherLink {
    suspend fun send(events: JSONArray): List<String>?
}

/**
 * Moves events from this phone's outbox to the teacher: directly if the teacher's data is on
 * this same phone, otherwise over the classroom hub. Events stay queued until acknowledged.
 */
class Courier(
    private val deviceDb: () -> PracticeDb,
    private val clock: DeviceClock,
    /** The teacher's classroom if teacher mode has been used on this phone, else null. */
    private val localTeacher: () -> TeacherClassroom?,
) {
    @Volatile var link: TeacherLink? = null
    private val mutex = Mutex()

    /** Delivers what it can; returns how many events were delivered. */
    suspend fun flush(): Int = mutex.withLock {
        var delivered = 0
        while (true) {
            val batch = withContext(Dispatchers.IO) { deviceDb().dao().pending(BATCH) }
            if (batch.isEmpty()) break
            val accepted = localTeacher()?.ingest(batch)
                ?: link?.send(Events.array(batch))
                ?: break
            if (accepted.isEmpty()) break
            withContext(Dispatchers.IO) { deviceDb().dao().markSent(accepted, clock.wallMillis()) }
            delivered += accepted.size
            if (batch.size < BATCH) break
        }
        delivered
    }

    private companion object {
        const val BATCH = 50
    }
}
