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
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.delay
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import app.practicepal.quiz.StudentQuiz
import app.practicepal.ui.screens.CreateQuizScreen
import app.practicepal.ui.screens.QUIZ_SIZE
import app.practicepal.ui.screens.QuizCardState
import app.practicepal.ui.screens.QuizDoneScreen
import app.practicepal.ui.screens.QuizScreen
import app.practicepal.ui.screens.QuizSection
import app.practicepal.ui.screens.ResultRow
import app.practicepal.ui.screens.pickBalanced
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
                val active = graph.activeQuiz.current()
                val open = active != null && withContext(Dispatchers.IO) { s.db.dao().attempt(active.definition.id) }?.isSealed == false
                if (open) nav.reset(Route.StudentHome, Route.Quiz) else nav.reset(Route.StudentHome)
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
                    s.db.dao().attemptsFlow()
                }.collectAsState(initial = emptyList())
                val active by graph.activeQuiz.active.collectAsState(initial = null)
                val attempt = active?.let { a -> attempts.firstOrNull { it.quizId == a.definition.id } }
                val remaining by ticker { active?.remainingMs(graph.clock) ?: 0L }
                StudentHomeScreen(
                    lang = lang,
                    onLang = setLang,
                    name = s.card.displayName,
                    classId = s.card.classId,
                    attempts = attempts.map { it.summary },
                    onDone = { graph.sessions.signOut() },
                    quiz = active?.let { a ->
                        QuizCardState(
                            title = a.definition.title,
                            minutesLeft = ((remaining + 59_999) / 60_000).toInt(),
                            questionCount = a.definition.itemIds.size,
                            resume = attempt != null,
                            finished = attempt?.isSealed == true || remaining <= 0,
                        )
                    },
                    onQuiz = { nav.push(Route.Quiz) },
                )
            }

            Route.Quiz -> {
                val s = session as? Session.Student ?: return@Localized
                val active by graph.activeQuiz.active.collectAsState(initial = null)
                val a = active ?: return@Localized
                val quiz = remember(s, a.definition.id) {
                    StudentQuiz(a, s.db, s.card, graph.content, graph.clock, graph.deviceDb, graph.engineFor(s.db, s.card.studentId))
                }
                val attempt by produceState<AttemptEntity?>(null, quiz) { value = quiz.open(); s.db.dao().attemptFlow(quiz.quizId).collect { value = it } }
                val saved by remember(quiz) { s.db.dao().answersFlow(quiz.quizId) }.collectAsState(initial = emptyList())
                val edits = remember(quiz) { mutableStateMapOf<Int, String>() }
                val remaining by ticker { quiz.remainingMs() }
                val current = attempt ?: return@Localized

                val finish: (Boolean) -> Unit = { timedOut ->
                    scope.launch {
                        quiz.submit()
                        graph.scope.launch { graph.courier.flush() }
                        nav.reset(Route.StudentHome, Route.QuizDone(timedOut))
                    }
                }
                LaunchedEffect(current.isSealed, remaining <= 0) {
                    if (current.isSealed) nav.reset(Route.StudentHome, Route.QuizDone(false))
                    else if (remaining <= 0) finish(true)
                }
                QuizScreen(
                    lang = lang,
                    onLang = setLang,
                    title = a.definition.title,
                    items = quiz.items,
                    index = current.currentIndex,
                    responses = saved.associate { it.position to it.response } + edits,
                    remainingMs = remaining,
                    onAnswer = { pos, response ->
                        edits[pos] = response
                        scope.launch { quiz.answer(pos, response) }
                    },
                    onGoTo = { i -> scope.launch { quiz.goTo(i) } },
                    onSubmit = { finish(false) },
                )
            }

            is Route.QuizDone -> {
                val s = session as? Session.Student ?: return@Localized
                val route = nav.current as Route.QuizDone
                val active by graph.activeQuiz.active.collectAsState(initial = null)
                val attempt by remember(s, active) {
                    active?.let { s.db.dao().attemptFlow(it.definition.id) } ?: flowOf(null)
                }.collectAsState(initial = null)
                val waiting by remember { graph.deviceDb.dao().pendingCountFlow() }.collectAsState(initial = 1)
                val done = attempt ?: return@Localized
                QuizDoneScreen(
                    lang = lang,
                    onLang = setLang,
                    title = done.title,
                    score = done.score ?: 0,
                    total = done.total,
                    delivered = waiting == 0,
                    timedOut = route.timedOut,
                    onHome = { nav.reset(Route.StudentHome) },
                )
            }

            Route.TeacherHome -> {
                val active by graph.classroom.activeQuiz.collectAsState(initial = null)
                val results by remember(active?.definition?.id) {
                    active?.let { graph.classroom.results(it.definition.id) } ?: flowOf(emptyList())
                }.collectAsState(initial = emptyList())
                val remaining by ticker { active?.remainingMs(graph.clock) ?: 0L }
                TeacherHomeScreen(lang = lang, onLang = setLang, onExit = { graph.sessions.signOut() }) {
                    QuizSection(
                        lang = lang,
                        quizTitle = active?.definition?.title,
                        remainingMs = remaining,
                        results = results.map { ResultRow(it.studentName, it.score, it.total) },
                        onCreate = { nav.push(Route.CreateQuiz) },
                    )
                }
            }

            Route.CreateQuiz -> {
                val selected = remember { mutableStateListOf<String>() }
                val title = stringResource(R.string.quiz_title_default, lang.n(1 + (graph.clock.wallMillis() / 60_000 % 1000).toInt()))
                CreateQuizScreen(
                    lang = lang,
                    onLang = setLang,
                    content = graph.content,
                    selected = selected,
                    onToggle = { id -> if (id in selected) selected.remove(id) else if (selected.size < QUIZ_SIZE) selected.add(id) },
                    onPickForMe = { selected.clear(); selected.addAll(pickBalanced(graph.content)) },
                    onStart = {
                        scope.launch {
                            val started = graph.classroom.startQuiz(selected.toList(), title)
                            // Students on this same phone get the quiz too.
                            graph.activeQuiz.receive(started.definition, 0)
                            nav.reset(Route.TeacherHome)
                        }
                    },
                    onCancel = { nav.back() },
                )
            }
        }
    }
}

private val AttemptEntity.summary get() = AttemptSummary(title, score, total, isSealed)

/** Re-reads [read] every second (and at once), for countdowns. */
@Composable
fun ticker(read: () -> Long): State<Long> = produceState(read(), read) {
    while (true) {
        value = read()
        delay(1_000)
    }
}

