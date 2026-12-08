package app.practicepal

import android.app.Application
import android.content.Context
import app.practicepal.content.Content
import app.practicepal.content.ContentLoader
import app.practicepal.content.Lang
import app.practicepal.core.AndroidDeviceClock
import app.practicepal.core.DeviceClock
import app.practicepal.data.PracticeDb
import app.practicepal.data.RoomLearnerStore
import app.practicepal.engine.BktParams
import app.practicepal.engine.Clock
import app.practicepal.engine.PracticeEngine
import android.os.Build
import app.practicepal.hub.Courier
import app.practicepal.hub.StudentHub
import app.practicepal.hub.StudentHubLogic
import app.practicepal.hub.TeacherHub
import app.practicepal.hub.TeacherHubLogic
import app.practicepal.quiz.ActiveQuizStore
import app.practicepal.quiz.TeacherClassroom
import app.practicepal.security.CardToken
import app.practicepal.security.DeviceKeys
import app.practicepal.security.TeacherPin
import app.practicepal.session.LanguageState
import app.practicepal.session.SessionManager
import app.practicepal.sync.SyncClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class PracticePalApp : Application() {
    val graph: AppGraph by lazy { AppGraph(this) }
}

val Context.graph: AppGraph get() = (applicationContext as PracticePalApp).graph

/** Everything the app shares, created once per process. */
class AppGraph(val context: Context) {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val clock: DeviceClock = AndroidDeviceClock(context)
    val prefs = context.getSharedPreferences("practicepal", Context.MODE_PRIVATE)
    val keys = DeviceKeys(context)
    val cardKey: ByteArray by lazy { CardToken.hexKey(BuildConfig.CARD_KEY) }
    val content: Content by lazy { ContentLoader.load(context) }

    /** Device-level database: the outbox of events waiting for the teacher phone, and the active quiz. */
    val deviceDb: PracticeDb by lazy { PracticeDb.open(context, "device", keys.databasePassphrase("device")) }

    /** Teacher database: quizzes, received results and the sync outbox. Opened only in teacher mode. */
    val teacherDb: PracticeDb by lazy { PracticeDb.open(context, "teacher", keys.databasePassphrase("teacher")) }

    val activeQuiz = ActiveQuizStore({ deviceDb }, clock)
    val classroom: TeacherClassroom by lazy { TeacherClassroom({ teacherDb }, clock, content) }
    val courier = Courier({ deviceDb }, clock) {
        // Deliver locally only if teacher mode has been used on this phone.
        if (context.getDatabasePath("teacher.db").exists()) classroom else null
    }

    /** The learner model for the signed-in student, stored in their own database. */
    fun engineFor(db: PracticeDb, studentId: String, lang: Lang = language.lang.value) = PracticeEngine(
        items = content.items.map { it.toEngineItem() },
        store = RoomLearnerStore(db, studentId),
        params = BktParams(),
        clock = Clock { clock.wallMillis() },
        topicNames = content.topics.associate { it.id to it.name[lang] },
    )

    val teacherHub: TeacherHub by lazy { TeacherHub(context, TeacherHubLogic(classroom, clock), clock, scope) }
    val studentHub: StudentHub by lazy {
        StudentHub(context, StudentHubLogic(activeQuiz) { deviceDb }, courier, clock, scope, "Student phone · ${Build.MODEL}")
    }

    /** Sends the teacher phone's outbox to the server. */
    val sync: SyncClient by lazy { SyncClient({ teacherDb }, java.io.File(context.filesDir, "sync"), clock, BuildConfig.SYNC_TOKEN) }

    val teacherPin = TeacherPin(prefs)
    val sessions = SessionManager(context, keys, prefs, clock, scope)
    val language = LanguageState(
        prefs,
        if (context.resources.configuration.locales[0].language == "bn") Lang.BN else Lang.EN,
    )
}
