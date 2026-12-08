package app.practicepal

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.practicepal.data.AttemptEntity
import app.practicepal.data.PracticeDb
import app.practicepal.security.DeviceKeys
import app.practicepal.security.StudentCard
import app.practicepal.session.Session
import app.practicepal.session.SessionManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = android.app.Application::class)
class SessionManagerTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val prefs = context.getSharedPreferences("test", Context.MODE_PRIVATE)
    private val clock = TestClock()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
    private val keys = DeviceKeys(context)

    /** One in-memory database per file name, standing in for the encrypted files. */
    private val files = mutableMapOf<String, PracticeDb>()
    private val opened = mutableListOf<String>()
    private fun manager() = SessionManager(context, keys, prefs, clock, scope) { name, _ ->
        opened += name
        files.getOrPut(name) { PracticeDb.inMemory(context) }
    }

    private val ananya = StudentCard("S-001", "IX-A", "Ananya")
    private val rahul = StudentCard("S-002", "IX-A", "Rahul")

    @After
    fun tearDown() = scope.cancel()

    @Test
    fun `each student gets their own database and sees only their own attempts`() {
        val sessions = manager()
        sessions.signInStudent(ananya)
        val dbA = (sessions.session.value as Session.Student).db
        dbA.dao().insertAttempt(AttemptEntity("q1", "S-001", "Quiz 1", AttemptEntity.OPEN, 0, 0, null, null, 5))
        sessions.signOut()

        sessions.signInStudent(rahul)
        val dbR = (sessions.session.value as Session.Student).db
        assertTrue("Rahul sees none of Ananya's attempts", dbR.dao().attempt("q1") == null)
        assertNotEquals(opened[0], opened[1])
        assertEquals(keys.studentDatabaseName("S-001"), opened[0])
        assertFalse("file names do not reveal the student id", opened.any { "S-00" in it })
    }

    @Test
    fun `different students get different database passphrases`() {
        val a = keys.databasePassphrase(keys.studentDatabaseName("S-001"))
        val r = keys.databasePassphrase(keys.studentDatabaseName("S-002"))
        assertFalse(a.contentEquals(r))
    }

    @Test
    fun `done signs the student out`() {
        val sessions = manager()
        sessions.signInStudent(ananya)
        sessions.signOut()
        assertEquals(Session.SignedOut, sessions.session.value)
        assertFalse("nothing to restore after Done", manager().restore())
    }

    @Test
    fun `a force-closed session is restored within two minutes of the last touch`() {
        manager().signInStudent(ananya)
        clock.advance(90_000)
        val afterRestart = manager()
        assertTrue(afterRestart.restore())
        assertEquals(ananya, (afterRestart.session.value as Session.Student).card)
    }

    @Test
    fun `a session idle for two minutes is not restored`() {
        manager().signInStudent(ananya)
        clock.advance(SessionManager.IDLE_LIMIT_MS)
        assertFalse(manager().restore())
    }

    @Test
    fun `a session from before a reboot is not restored`() {
        manager().signInStudent(ananya)
        clock.boot += 1
        clock.elapsed = 5_000
        assertFalse(manager().restore())
    }

    @Test
    fun `touches keep the session alive`() {
        val sessions = manager()
        sessions.signInStudent(ananya)
        repeat(4) {
            clock.advance(60_000)
            sessions.touch()
        }
        assertTrue(manager().restore())
    }
}
