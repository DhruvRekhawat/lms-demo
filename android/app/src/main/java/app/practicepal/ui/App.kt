package app.practicepal.ui

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import app.practicepal.AppGraph
import app.practicepal.R
import app.practicepal.content.Lang
import app.practicepal.data.AttemptEntity
import app.practicepal.data.Kv
import app.practicepal.data.KvEntity
import app.practicepal.security.CardToken
import app.practicepal.session.Session
import app.practicepal.ui.screens.AttemptSummary
import app.practicepal.ui.screens.ScanScreen
import app.practicepal.ui.screens.SharedDeviceScreen
import app.practicepal.ui.screens.StudentHomeScreen
import app.practicepal.ui.screens.TeacherHomeScreen
import app.practicepal.ui.screens.TeacherPinScreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The whole app: picks the screen from the session and the back stack. */
@Composable
fun PracticePalUi(graph: AppGraph) {
    val session by graph.sessions.session.collectAsState()
    val lang by graph.language.lang.collectAsState()
    val nav = remember { Navigator(Route.SharedDevice) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(session) {
        when (val s = session) {
            Session.SignedOut -> {
                graph.language.useDeviceDefault()
                nav.reset(Route.SharedDevice)
            }
            is Session.Student -> {
                val saved = withContext(Dispatchers.IO) { s.db.dao().kv(Kv.LANGUAGE) }
                graph.language.useStudentChoice(saved?.let(Lang::valueOf))
                nav.reset(Route.StudentHome)
            }
            Session.Teacher -> nav.reset(Route.TeacherHome)
        }
    }

    val setLang: (Lang) -> Unit = { l ->
        val s = session
        if (s is Session.Student) {
            graph.language.set(l, persistForDevice = false)
            scope.launch(Dispatchers.IO) { s.db.dao().putKv(KvEntity(Kv.LANGUAGE, l.name)) }
        } else {
            graph.language.set(l, persistForDevice = true)
        }
    }

    BackHandler(enabled = nav.canGoBack) { nav.back() }

    Localized(lang) {
        when (nav.current) {
            Route.SharedDevice -> SharedDeviceScreen(
                lang = lang,
                onLang = setLang,
                onScan = { nav.push(Route.ScanCard) },
                onTeacher = { nav.push(Route.TeacherPin) },
            )

            Route.ScanCard -> {
                var error by remember { mutableStateOf<String?>(null) }
                val notRecognised = stringResource(R.string.card_not_recognised)
                ScanScreen(
                    title = stringResource(R.string.scan_my_card),
                    instruction = stringResource(R.string.scan_card_instruction),
                    error = error,
                    cancelLabel = stringResource(R.string.cancel),
                    lang = lang,
                    onLang = setLang,
                    onCancel = { nav.back() },
                ) {
                    QrScanner(onCode = { token ->
                        val card = CardToken.verify(token, graph.cardKey)
                        if (card == null) error = notRecognised else graph.sessions.signInStudent(card)
                    })
                }
            }

            Route.TeacherPin -> {
                var error by remember { mutableStateOf<String?>(null) }
                val wrong = stringResource(R.string.pin_wrong)
                TeacherPinScreen(
                    lang = lang,
                    onLang = setLang,
                    pinIsSet = graph.teacherPin.isSet,
                    error = error,
                    onSetPin = { graph.teacherPin.set(it); graph.sessions.signInTeacher() },
                    onCheckPin = { pin ->
                        if (graph.teacherPin.check(pin)) {
                            graph.sessions.signInTeacher()
                        } else {
                            val wait = graph.teacherPin.lockoutSeconds()
                            error = if (wait > 0) "$wrong (${lang.n(wait.toInt())}s)" else wrong
                        }
                    },
                    onCancel = { nav.back() },
                )
            }

            Route.StudentHome -> {
                val s = session as? Session.Student ?: return@Localized
                val attempts by remember(s) {
                    s.db.dao().attemptsFlow().map { list -> list.map(AttemptEntity::summary) }
                }.collectAsState(initial = emptyList())
                StudentHomeScreen(
                    lang = lang,
                    onLang = setLang,
                    name = s.card.displayName,
                    classId = s.card.classId,
                    attempts = attempts,
                    onDone = { graph.sessions.signOut() },
                )
            }

            Route.TeacherHome -> TeacherHomeScreen(
                lang = lang,
                onLang = setLang,
                onExit = { graph.sessions.signOut() },
            )
        }
    }
}

private fun AttemptEntity.summary() = AttemptSummary(title, score, total, isSealed)

