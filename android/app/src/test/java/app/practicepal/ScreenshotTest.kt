package app.practicepal

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.test.core.app.ApplicationProvider
import app.practicepal.content.ContentLoader
import app.practicepal.content.Lang
import app.practicepal.data.PracticeDb
import app.practicepal.data.RoomLearnerStore
import app.practicepal.engine.BktParams
import app.practicepal.engine.Clock
import app.practicepal.engine.PracticeEngine
import app.practicepal.practice.PracticeSession
import app.practicepal.practice.PracticeState
import app.practicepal.practice.topicProgress
import app.practicepal.security.StudentCard
import app.practicepal.ui.Localized
import app.practicepal.ui.PracticePalTheme
import app.practicepal.ui.screens.PracticeScreen
import app.practicepal.ui.screens.ProgressScreen
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.coroutines.runBlocking
import org.junit.Test
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.dp
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.ZoneOffset

/**
 * Renders real screens, driven by the real practice logic, to PNG files for review.
 * Run with: ./gradlew :app:recordRoborazziDebug --tests '*ScreenshotTest*'
 * Images land in app/build/outputs/roborazzi/.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [28], application = android.app.Application::class, qualifiers = "w360dp-h720dp-xhdpi")
class ScreenshotTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val content = ContentLoader.load(context)
    private val clock = TestClock()
    private val deviceDb = PracticeDb.inMemory(context)
    private val studentDb = PracticeDb.inMemory(context)
    private val card = StudentCard("S-001", "IX-A", "Ananya")
    private val engine = PracticeEngine(
        content.items.map { it.toEngineItem() }, RoomLearnerStore(studentDb, card.studentId), BktParams(), Clock { clock.wall },
    )
    private val practice = PracticeSession(studentDb, card, content, clock, deviceDb, engine, { null }, ZoneOffset.UTC)

    private fun shot(name: String, lang: Lang, body: @Composable () -> Unit) =
        captureRoboImage("build/outputs/roborazzi/$name-${lang.name.lowercase()}.png") {
            PracticePalTheme { Localized(lang) { body() } }
        }

    private fun practiceShot(name: String, state: PracticeState) = Lang.entries.forEach { lang ->
        shot(name, lang) {
            PracticeScreen(lang, {}, content, state, {}, {}, {}, {}, {}, {})
        }
    }

    @Test
    fun practiceHintLadder() = runBlocking {
        practiceShot("p1-question", practice.start())
        practice.setResponse("5")
        practiceShot("p2-wrong", practice.checkAnswer())
        practiceShot("p3-hint1", practice.nextHint())
        practice.nextHint()
        practiceShot("p4-hint3", practice.nextHint())
        practiceShot("p5-solution", practice.showSolution())
        practiceShot("p6-next-easier", practice.next())
    }

    @Test
    fun teacherSyncAndPin() {
        Lang.entries.forEach { lang ->
            shot("teacher-sync", lang) {
                app.practicepal.ui.Screen("Teacher", lang, {}) {
                    androidx.compose.foundation.layout.Column(
                        androidx.compose.ui.Modifier.padding(16.dp),
                        verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp),
                    ) {
                        app.practicepal.ui.screens.PracticeTopicSection(lang, content.topics, "linear_equations") {}
                        app.practicepal.ui.screens.SyncSection(
                            lang = lang,
                            serverUrl = "https://lms-demo.example.org/api",
                            onServerUrl = {},
                            waiting = 37,
                            lastSyncedAt = clock.wall - 3_600_000,
                            progress = app.practicepal.sync.SyncProgress(running = true, chunksDone = 1, chunkCount = 3),
                            onSync = {},
                        )
                    }
                }
            }
        }
    }

    @Test
    fun progress() {
        runBlocking {
            practice.start()
            practice.setResponse("6")
            practice.checkAnswer()
        }
        Lang.entries.forEach { lang ->
            shot("progress", lang) {
                ProgressScreen(lang, {}, topicProgress(content, studentDb.dao().topicStates(), lang, clock.wall), {})
            }
        }
    }
}
