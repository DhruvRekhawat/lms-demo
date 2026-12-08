package app.practicepal

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import app.practicepal.content.ContentLoader
import app.practicepal.content.Lang
import app.practicepal.data.AttemptEntity
import app.practicepal.data.Kv
import app.practicepal.data.PracticeDb
import app.practicepal.data.RoomLearnerStore
import app.practicepal.engine.BktParams
import app.practicepal.engine.Clock
import app.practicepal.engine.PracticeEngine
import app.practicepal.hub.Courier
import app.practicepal.hub.Hub
import app.practicepal.hub.NearbyStatus
import app.practicepal.hub.StudentHubLogic
import app.practicepal.hub.StudentLink
import app.practicepal.hub.TeacherHubLogic
import app.practicepal.practice.PracticeSession
import app.practicepal.quiz.ActiveQuizStore
import app.practicepal.quiz.StudentQuiz
import app.practicepal.quiz.TeacherClassroom
import app.practicepal.security.CardToken
import app.practicepal.security.StudentCard
import app.practicepal.sync.SyncClient
import app.practicepal.sync.SyncProgress
import app.practicepal.ui.Localized
import app.practicepal.ui.PracticePalTheme
import app.practicepal.ui.QrImage
import app.practicepal.ui.screens.ClassroomSection
import app.practicepal.ui.screens.CreateQuizScreen
import app.practicepal.ui.screens.PracticeScreen
import app.practicepal.ui.screens.QuizCardState
import app.practicepal.ui.screens.QuizDoneScreen
import app.practicepal.ui.screens.QuizScreen
import app.practicepal.ui.screens.QuizSection
import app.practicepal.ui.screens.ResultRow
import app.practicepal.ui.screens.ScanScreen
import app.practicepal.ui.screens.SharedDeviceScreen
import app.practicepal.ui.screens.StudentHomeScreen
import app.practicepal.ui.screens.StudentHubStatus
import app.practicepal.ui.screens.SyncSection
import app.practicepal.ui.screens.TeacherHomeScreen
import app.practicepal.ui.screens.pickBalanced
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.ZoneOffset

/**
 * Renders the demo video's phone screens from the real app code, following the 3-minute script.
 *
 * Everything behind the screens is real: the quiz goes from the teacher's classroom to the
 * student phones through the hub protocol messages (in process: no radio), students sign in
 * with signed card tokens, answers are saved to their own databases, one app is "force-closed"
 * (its quiz controller is thrown away and rebuilt from the database), results reach the teacher
 * through the courier, practice runs the learner model, and the teacher phone syncs to the real
 * server when PRACTICEPAL_SYNC_URL is set.
 *
 * Run by scripts/demo-video/make-video.sh with PRACTICEPAL_DEMO_FRAMES=<dir>.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [28], application = android.app.Application::class, qualifiers = "w360dp-h720dp-xhdpi")
class DemoFramesTest {
    private val out = System.getenv("PRACTICEPAL_DEMO_FRAMES")?.let(::File)
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val content = ContentLoader.load(context)
    private val clock = TestClock(wall = System.currentTimeMillis()) // so the phone and the dashboard agree on "last synced"

    // The teacher phone
    private val teacherDb = PracticeDb.inMemory(context)
    private val classroom = TeacherClassroom({ teacherDb }, clock, content)
    private val teacherLogic = TeacherHubLogic(classroom, clock)

    // Two shared student phones, each with its device database and one signed-in student
    private inner class Phone(val card: StudentCard, val lang: Lang) {
        val deviceDb = PracticeDb.inMemory(context)
        val studentDb = PracticeDb.inMemory(context)
        val activeQuiz = ActiveQuizStore({ deviceDb }, clock)
        val hub = StudentHubLogic(activeQuiz) { deviceDb }
        val courier = Courier({ deviceDb }, clock) { null }.also { c ->
            // The same "events" message the phone sends over Nearby, answered by the teacher's logic.
            c.link = app.practicepal.hub.TeacherLink { events -> StudentHubLogic.ackIds(teacherLogic.onMessage(Hub.events(events))!!) }
        }

        fun engine() = PracticeEngine(content.items.map { it.toEngineItem() }, RoomLearnerStore(studentDb, card.studentId), BktParams(), Clock { clock.wall })

        suspend fun quiz() = StudentQuiz(activeQuiz.current()!!, studentDb, card, content, clock, deviceDb, engine())

        suspend fun joinClass() = hub.onClassState(teacherLogic.onMessage(Hub.hello("phone"))!!)
    }

    private val key = ByteArray(32) { (it * 7 + 3).toByte() }
    private val ananya = Phone(StudentCard("S-001", "IX-A", "Ananya"), Lang.BN)
    private val rahul = Phone(StudentCard("S-002", "IX-A", "Rahul"), Lang.EN)

    private fun shot(name: String, lang: Lang, body: @Composable () -> Unit) {
        captureRoboImage(File(out, "$name.png").path) { PracticePalTheme { Localized(lang) { body() } } }
    }

    @Composable
    private fun teacher(
        lang: Lang = Lang.EN,
        phones: Int,
        results: List<ResultRow> = emptyList(),
        sync: Triple<Int, Long?, SyncProgress>? = null,
    ) {
        val active = runBlocking { classroom.current() }
        TeacherHomeScreen(lang, {}, {}) {
            if (sync == null) {
                ClassroomSection(
                    lang = lang,
                    nearby = NearbyStatus.ADVERTISING,
                    phones = listOf("Student phone · A", "Student phone · B").take(phones),
                    hotspot = null,
                    hotspotStarting = false,
                    hotspotError = null,
                    locationOff = false,
                )
            }
            QuizSection(lang, active?.definition?.title, active?.remainingMs(clock) ?: 0L, results) {}
            if (sync != null) {
                val (waiting, last, progress) = sync
                SyncSection(lang, "https://lms-demo.example.org/api", {}, waiting, last, progress) {}
            }
        }
    }

    @Composable
    private fun waitingRoom(p: Phone, link: StudentLink) {
        SharedDeviceScreen(p.lang, {}, {}, {}) { StudentHubStatus(link, "Teacher · IX-A", false) {} }
    }

    private suspend fun home(p: Phone) {
        val active = p.activeQuiz.current()!!
        val attempt = p.studentDb.dao().attempt(active.definition.id)
        shotLater[p] = {
            StudentHomeScreen(
                lang = p.lang, onLang = {}, name = p.card.displayName, classId = p.card.classId,
                attempts = emptyList(), onDone = {},
                quiz = QuizCardState(active.definition.title, ((active.remainingMs(clock) + 59_999) / 60_000).toInt(), 5, attempt != null, false),
                onPractice = {}, onProgress = {}, practiceDone = 0,
            )
        }
    }

    private val shotLater = mutableMapOf<Phone, @Composable () -> Unit>()

    private suspend fun quizShot(name: String, p: Phone, quiz: StudentQuiz) {
        val attempt = quiz.open()
        val responses = p.studentDb.dao().answers(quiz.quizId).associate { it.position to it.response }
        val remaining = quiz.remainingMs()
        shot(name, p.lang) {
            QuizScreen(p.lang, {}, quiz.active.definition.title, quiz.items, attempt.currentIndex, responses, remaining, { _, _ -> }, {}, {})
        }
    }

    private suspend fun doneShot(name: String, p: Phone, attempt: AttemptEntity) {
        val delivered = p.deviceDb.dao().pending(1).isEmpty()
        shot(name, p.lang) {
            QuizDoneScreen(
                { StudentHubStatus(StudentLink.NEARBY, "Teacher · IX-A", false) {} },
                p.lang, {}, attempt.title, attempt.score ?: 0, attempt.total, delivered, false, {},
            )
        }
    }

    private fun results() = runBlocking {
        val id = classroom.current()!!.definition.id
        kotlinx.coroutines.withTimeout(2_000) { teacherDb.dao().resultsFlow(id).first() }.map { ResultRow(it.studentName, it.score, it.total) }
    }

    @Test
    fun renderDemo() = runBlocking {
        assumeTrue("set PRACTICEPAL_DEMO_FRAMES to render the demo", out != null)
        out!!.mkdirs()
        val log = JSONObject()

        // 1. Three phones, airplane mode, Nearby on. The student phones have found the teacher.
        shot("s01-teacher", Lang.EN) { teacher(phones = 2) }
        shot("s01-a", ananya.lang) { waitingRoom(ananya, StudentLink.NEARBY) }
        shot("s01-b", rahul.lang) { waitingRoom(rahul, StudentLink.NEARBY) }

        // 2. The teacher creates a 5-question, 10-minute quiz. Linear equations is left for practice.
        val picked = listOf("po-03", "cg-03", "ns-03", "po-02", "ns-02")
        shot("s02-teacher", Lang.EN) { CreateQuizScreen(Lang.EN, {}, content, picked, {}, {}, {}, {}) }
        classroom.startQuiz(picked, "Class quiz 1")
        listOf(ananya, rahul).forEach { it.joinClass() } // the "class" message carries the quiz
        clock.advance(8_000)
        shot("s03-teacher", Lang.EN) { teacher(phones = 2) }

        // 3. Students scan their cards (the camera view shows each card's real signed QR).
        listOf(ananya to "s03-a", rahul to "s03-b").forEach { (p, name) ->
            val token = CardToken.sign(p.card, key)
            check(CardToken.verify(token, key) == p.card)
            shot(name, p.lang) {
                ScanScreen(
                    title = if (p.lang == Lang.BN) "আমার কার্ড স্ক্যান করো" else "Scan my card",
                    instruction = if (p.lang == Lang.BN) "কার্ডটি বর্গের ভেতরে ধরো।" else "Hold your card inside the square.",
                    error = null, cancelLabel = if (p.lang == Lang.BN) "বাতিল" else "Cancel", lang = p.lang, onLang = {}, onCancel = {},
                ) {
                    Box(Modifier.fillMaxSize().background(Color(0xFF263238)), contentAlignment = Alignment.Center) {
                        Column(Modifier.background(Color.White).padding(14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            QrImage(token, 190.dp, null)
                            Text("${p.card.displayName} · ${p.card.classId}", style = MaterialTheme.typography.titleMedium, color = Color.Black)
                        }
                    }
                }
            }
        }
        clock.advance(10_000)
        home(ananya); home(rahul)
        shot("s04-teacher", Lang.EN) { teacher(phones = 2) }
        shot("s04-a", ananya.lang) { shotLater.getValue(ananya)() }
        shot("s04-b", rahul.lang) { shotLater.getValue(rahul)() }

        // 4. Both answer: Ananya in Bengali, Rahul in English. Every answer is saved at once.
        val qa = ananya.quiz().also { it.open() }
        var qb = rahul.quiz().also { it.open() }
        val wrongForRahul = setOf(1, 3) // Rahul misses two; Ananya gets all five
        fun responseA(i: Int) = rightAnswer(qa.items[i])
        fun responseB(i: Int) = if (i in wrongForRahul) wrongAnswer(qb.items[i]) else rightAnswer(qb.items[i])
        suspend fun answerUpTo(q: StudentQuiz, upTo: Int, response: (Int) -> String) {
            for (i in 0 until upTo) { q.answer(i, response(i)); q.goTo(i + 1) }
        }
        clock.advance(70_000)
        answerUpTo(qa, 2, ::responseA)
        answerUpTo(qb, 2, ::responseB)
        qb.answer(2, responseB(2)) // Rahul has picked an answer on question 3 but not moved on
        quizShot("s05-a", ananya, qa)
        quizShot("s05-b", rahul, qb)
        shot("s05-teacher", Lang.EN) { teacher(phones = 2) }
        val beforeKill = qb.open().currentIndex
        log.put("rahulQuestionBeforeKill", beforeKill + 1).put("rahulRemainingBeforeKill", qb.remainingMs())

        // 5. Rahul's app is force-closed: nothing in memory survives. Reopened 20 s later.
        clock.advance(20_000)
        answerUpTo(qa, 3, ::responseA)
        qb = rahul.quiz() // a brand-new controller, reading only the database
        val resumed = qb.open()
        check(resumed.currentIndex == beforeKill) { "resume moved to another question" }
        log.put("rahulQuestionAfterReopen", resumed.currentIndex + 1).put("rahulRemainingAfterReopen", qb.remainingMs())
        quizShot("s06-a", ananya, qa)
        quizShot("s06-b", rahul, qb)

        // 6. Both finish and submit; results travel to the teacher phone.
        clock.advance(60_000)
        answerUpTo(qa, 5, ::responseA)
        answerUpTo(qb, 5, ::responseB)
        qa.goTo(4); qb.goTo(4)
        quizShot("s07-a", ananya, qa)
        quizShot("s07-b", rahul, qb)
        val doneA = qa.submit()
        val doneB = qb.submit()
        ananya.courier.flush(); rahul.courier.flush()
        clock.advance(5_000)
        val rows = results()
        log.put("results", rows.joinToString { "${it.name} ${it.score}/${it.total}" })
        shot("s08-teacher", Lang.EN) { teacher(phones = 2, results = rows) }
        doneShot("s08-a", ananya, doneA)
        doneShot("s08-b", rahul, doneB)

        // 7. Ananya practises in Bengali: a wrong answer, the hint ladder, then an easier item.
        val practice = PracticeSession(ananya.studentDb, ananya.card, content, clock, ananya.deviceDb, ananya.engine(), { null }, ZoneOffset.UTC)
        // Linear equations is her weakest topic (untouched, 30%), so the engine picks its middle item.
        val p1 = practice.start()
        log.put("practiceFirst", p1.item.id).put("practiceFirstTopic", p1.selection.topic)
        check(p1.hasHints) { "practice should start on an item with hints, got ${p1.item.id}" }
        shot("s09-a", ananya.lang) { PracticeScreen(ananya.lang, {}, content, p1, {}, {}, {}, {}, {}, {}) }
        practice.setResponse(wrongAnswer(p1.item))
        val p2 = practice.checkAnswer()
        shot("s10-a", ananya.lang) { PracticeScreen(ananya.lang, {}, content, p2, {}, {}, {}, {}, {}, {}) }
        practice.nextHint(); practice.nextHint()
        val p3 = practice.nextHint()
        shot("s11-a", ananya.lang) { PracticeScreen(ananya.lang, {}, content, p3, {}, {}, {}, {}, {}, {}) }
        val p4 = practice.showSolution()
        shot("s12-a", ananya.lang) { PracticeScreen(ananya.lang, {}, content, p4, {}, {}, {}, {}, {}, {}) }
        val p5 = practice.next()
        log.put("practiceNext", p5.item.id).put("difficultyBefore", p1.item.difficulty).put("difficultyAfter", p5.item.difficulty)
            .put("masteryBefore", p2.masteryBefore).put("masteryAfter", p2.masteryAfter)
        shot("s13-a", ananya.lang) { PracticeScreen(ananya.lang, {}, content, p5, {}, {}, {}, {}, {}, {}) }
        ananya.courier.flush()
        shot("s09-b", rahul.lang) { waitingRoom(rahul, StudentLink.NEARBY) }

        // 8. The teacher phone joins a slow network and syncs to the server.
        val waiting = teacherDb.dao().pending(10_000).size
        log.put("teacherOutbox", waiting)
        shot("s14-teacher", Lang.EN) { teacher(phones = 2, results = rows, sync = Triple(waiting, null, SyncProgress())) }
        val url = System.getenv("PRACTICEPAL_SYNC_URL")
        val token = System.getenv("PRACTICEPAL_SYNC_TOKEN")
        if (!url.isNullOrBlank() && !token.isNullOrBlank()) {
            val sync = SyncClient({ teacherDb }, File(context.cacheDir, "demo-sync"), clock, token)
            val seen = mutableListOf<SyncProgress>()
            val watcher = launch { sync.progress.collect { seen += it } }
            val started = System.nanoTime()
            val ok = sync.syncNow(url)
            watcher.cancel()
            log.put("syncOk", ok).put("syncSeconds", (System.nanoTime() - started) / 1e9).put("syncError", sync.progress.value.error ?: JSONObject.NULL)
            val mid = seen.lastOrNull { it.running && it.chunkCount > 0 } ?: SyncProgress(running = true, chunksDone = 0, chunkCount = 1)
            log.put("syncChunks", mid.chunkCount)
            shot("s15-teacher", Lang.EN) { teacher(phones = 2, results = rows, sync = Triple(waiting, null, mid)) }
            val last = teacherDb.dao().kv(Kv.LAST_SYNCED_AT)?.toLongOrNull()
            val left = teacherDb.dao().pending(10_000).size
            shot("s16-teacher", Lang.EN) { teacher(phones = 2, results = rows, sync = Triple(left, last, SyncProgress())) }
        }
        File(out, "scenario.json").writeText(log.toString(2))
        println("demo scenario: $log")
    }

    private fun rightAnswer(item: app.practicepal.content.Item): String = when (val a = item.answer) {
        is app.practicepal.engine.Answer.Choice -> a.index.toString()
        is app.practicepal.engine.Answer.Numeric -> if (a.value % 1.0 == 0.0) a.value.toInt().toString() else a.value.toString()
    }

    private fun wrongAnswer(item: app.practicepal.content.Item): String = when (val a = item.answer) {
        is app.practicepal.engine.Answer.Choice -> ((a.index + 1) % item.options.size).toString()
        is app.practicepal.engine.Answer.Numeric -> (a.value + 1).toInt().toString()
    }
}
