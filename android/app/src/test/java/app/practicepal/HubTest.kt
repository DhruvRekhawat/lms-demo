package app.practicepal

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.practicepal.content.ContentLoader
import app.practicepal.core.Events
import app.practicepal.data.PracticeDb
import app.practicepal.data.RoomLearnerStore
import app.practicepal.engine.BktParams
import app.practicepal.engine.Clock
import app.practicepal.engine.PracticeEngine
import app.practicepal.hub.Courier
import app.practicepal.hub.HotspotInfo
import app.practicepal.hub.Hub
import app.practicepal.hub.HubHttpServer
import app.practicepal.hub.StudentHubLogic
import app.practicepal.hub.TeacherHubLogic
import app.practicepal.hub.TeacherLink
import app.practicepal.quiz.ActiveQuizStore
import app.practicepal.quiz.StudentQuiz
import app.practicepal.quiz.TeacherClassroom
import app.practicepal.security.StudentCard
import java.net.HttpURLConnection
import java.net.ServerSocket
import java.net.URL
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The classroom hub protocol end to end, with the teacher and a student phone as separate databases. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = android.app.Application::class)
class HubTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val content = ContentLoader.load(context)
    private val teacherClock = TestClock(elapsed = 50_000_000, wall = 1_765_000_000_000)
    private val studentClock = TestClock(elapsed = 9_000, wall = 1_700_000_000_000, boot = 3) // a different, wrong wall clock

    private val teacherDb = PracticeDb.inMemory(context)
    private val classroom = TeacherClassroom({ teacherDb }, teacherClock, content)
    private val teacherLogic = TeacherHubLogic(classroom, teacherClock)

    private val deviceDb = PracticeDb.inMemory(context)
    private val studentDb = PracticeDb.inMemory(context)
    private val activeQuiz = ActiveQuizStore({ deviceDb }, studentClock)
    private val studentLogic = StudentHubLogic(activeQuiz) { deviceDb }
    private val courier = Courier({ deviceDb }, studentClock) { null }
    private val card = StudentCard("S-002", "IX-A", "Rahul")
    private var server: HubHttpServer? = null

    @After
    fun stop() {
        server?.stop()
    }

    private fun startQuiz() = runBlocking { classroom.startQuiz(listOf("le-01", "po-02", "cg-03", "ns-04", "le-04"), "Quiz 1") }

    @Test
    fun `a phone joining late gets the quiz with the time already used`() = runBlocking {
        startQuiz()
        teacherClock.advance(120_000)
        studentLogic.onClassState(teacherLogic.onMessage(Hub.hello("phone"))!!)
        val received = activeQuiz.current()!!
        assertEquals("Quiz 1", received.definition.title)
        assertEquals(480_000, received.remainingMs(studentClock))
    }

    @Test
    fun `pinning a topic reaches student phones`() = runBlocking {
        classroom.pinTopic("polynomials")
        studentLogic.onClassState(teacherLogic.classState())
        assertEquals("polynomials", deviceDb.dao().kv(app.practicepal.data.Kv.PINNED_TOPIC))
    }

    @Test
    fun `results travel over the hotspot HTTP server and are acknowledged`() = runBlocking {
        val port = ServerSocket(0).use { it.localPort }
        server = HubHttpServer(teacherLogic, port).also { it.start() }
        startQuiz()

        // Student phone: hello over HTTP, receive the quiz, answer, submit.
        studentLogic.onClassState(post(port, Hub.hello("phone")))
        val engine = PracticeEngine(content.items.map { it.toEngineItem() }, RoomLearnerStore(studentDb, card.studentId), BktParams(), Clock { studentClock.wall })
        val quiz = StudentQuiz(activeQuiz.current()!!, studentDb, card, content, studentClock, deviceDb, engine)
        quiz.open()
        quiz.answer(0, "0")
        quiz.answer(1, "6")
        quiz.submit()

        courier.link = TeacherLink { events -> StudentHubLogic.ackIds(post(port, Hub.events(events))) }
        assertEquals(3, courier.flush())
        assertEquals(0, deviceDb.dao().pending(10).size)

        val results = classroom.results(quiz.quizId).first()
        assertEquals(listOf("Rahul" to 2), results.map { it.studentName to it.score })
        // Everything received waits in the teacher's outbox for the server.
        val outbox = teacherDb.dao().pending(100).map { it.type }
        assertEquals(listOf(Events.QUIZ_STARTED, Events.ANSWER, Events.ANSWER, Events.QUIZ_RESULT), outbox)
    }

    @Test
    fun `an unreachable teacher leaves results queued`() = runBlocking {
        startQuiz()
        studentLogic.onClassState(teacherLogic.classState())
        deviceDb.dao().enqueue(listOf(Events.quizResult("IX-A", "S-002", "Rahul", "q", "Quiz 1", 3, 5, 0)))
        courier.link = TeacherLink { null }
        assertEquals(0, courier.flush())
        assertEquals(1, deviceDb.dao().pending(10).size)
    }

    @Test
    fun `hotspot QR round trips and rejects other codes`() {
        val info = HotspotInfo("AndroidShare_1234", "pa55word", listOf("192.168.43.1", "10.0.0.1"), 8765)
        assertEquals(info, HotspotInfo.parse(info.toQr()))
        assertNull(HotspotInfo.parse("PP1.abc.def"))
        assertNull(HotspotInfo.parse("PPHUB1;S:;P:x;H:1.2.3.4;O:1"))
    }

    private fun post(port: Int, body: JSONObject): JSONObject {
        val conn = URL("http://127.0.0.1:$port/hub").openConnection() as HttpURLConnection
        conn.requestMethod = "POST"
        conn.doOutput = true
        conn.outputStream.use { it.write(body.toString().toByteArray()) }
        return JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
    }
}
