package app.practicepal.session

import android.content.Context
import android.content.SharedPreferences
import app.practicepal.core.DeviceClock
import app.practicepal.data.PracticeDb
import app.practicepal.security.DeviceKeys
import app.practicepal.security.StudentCard
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

sealed interface Session {
    data object SignedOut : Session

    /** A student is signed in; only their database is open. */
    data class Student(val card: StudentCard, val db: PracticeDb) : Session

    data object Teacher : Session
}

/**
 * Shared-device sign-in. Scanning a card opens that student's encrypted database; "Done" or
 * two minutes without a touch closes it. The open session survives a force-close: on the next
 * launch in the same boot, within the idle limit, it is restored without a rescan.
 */
class SessionManager(
    private val context: Context,
    private val keys: DeviceKeys,
    private val prefs: SharedPreferences,
    private val clock: DeviceClock,
    private val scope: CoroutineScope,
    /** Opens a student database; replaced in JVM tests. */
    private val openDb: (name: String, passphrase: ByteArray) -> PracticeDb = { name, pass -> PracticeDb.open(context, name, pass) },
) {
    private val _session = MutableStateFlow<Session>(Session.SignedOut)
    val session: StateFlow<Session> = _session.asStateFlow()

    private var lastTouch = clock.elapsedRealtime()
    private var lastPersistedTouch = 0L
    private var idleJob: Job? = null

    fun signInStudent(card: StudentCard) {
        closeCurrent()
        val name = keys.studentDatabaseName(card.studentId)
        val db = openDb(name, keys.databasePassphrase(name))
        _session.value = Session.Student(card, db)
        prefs.edit()
            .putString(P_SID, card.studentId)
            .putString(P_CID, card.classId)
            .putString(P_NAME, card.displayName)
            .putInt(P_BOOT, clock.bootCount())
            .apply()
        touch(force = true)
        startIdleWatch()
    }

    fun signInTeacher() {
        closeCurrent()
        _session.value = Session.Teacher
    }

    fun signOut() {
        closeCurrent()
        _session.value = Session.SignedOut
    }

    /** Called on every touch. Persisted at most every few seconds. */
    fun touch(force: Boolean = false) {
        val now = clock.elapsedRealtime()
        lastTouch = now
        if (force || now - lastPersistedTouch > PERSIST_EVERY_MS) {
            lastPersistedTouch = now
            prefs.edit().putLong(P_TOUCH, now).apply()
        }
    }

    /** After a force-close: reopen the student who was signed in, if still within the idle limit. */
    fun restore(): Boolean {
        val sid = prefs.getString(P_SID, null) ?: return false
        val sameBoot = prefs.getInt(P_BOOT, -1) == clock.bootCount()
        val idle = clock.elapsedRealtime() - prefs.getLong(P_TOUCH, Long.MIN_VALUE / 2)
        if (!sameBoot || idle !in 0 until IDLE_LIMIT_MS) {
            clearPersisted()
            return false
        }
        val card = StudentCard(sid, prefs.getString(P_CID, "")!!, prefs.getString(P_NAME, "")!!)
        signInStudent(card)
        return true
    }

    private fun startIdleWatch() {
        idleJob?.cancel()
        idleJob = scope.launch {
            while (isActive) {
                delay(CHECK_EVERY_MS)
                if (_session.value is Session.Student && clock.elapsedRealtime() - lastTouch >= IDLE_LIMIT_MS) {
                    signOut()
                }
            }
        }
    }

    private fun closeCurrent() {
        idleJob?.cancel()
        (_session.value as? Session.Student)?.db?.close()
        clearPersisted()
    }

    private fun clearPersisted() {
        prefs.edit().remove(P_SID).remove(P_CID).remove(P_NAME).remove(P_BOOT).remove(P_TOUCH).apply()
    }

    companion object {
        const val IDLE_LIMIT_MS = 2 * 60 * 1000L
        private const val CHECK_EVERY_MS = 5_000L
        private const val PERSIST_EVERY_MS = 3_000L
        private const val P_SID = "session_sid"
        private const val P_CID = "session_cid"
        private const val P_NAME = "session_name"
        private const val P_BOOT = "session_boot"
        private const val P_TOUCH = "session_touch"
    }
}
