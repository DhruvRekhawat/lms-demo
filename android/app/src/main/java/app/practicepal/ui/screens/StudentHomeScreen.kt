package app.practicepal.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.practicepal.R
import app.practicepal.content.Lang
import app.practicepal.ui.BigButton
import app.practicepal.ui.Panel
import app.practicepal.ui.Screen
import app.practicepal.ui.SecondaryButton
import app.practicepal.ui.SectionTitle
import app.practicepal.ui.n

/** One row of the student's own quiz history. */
data class AttemptSummary(val title: String, val score: Int?, val total: Int, val sealed: Boolean)

/** The class quiz as the student sees it on their home screen. */
data class QuizCardState(val title: String, val minutesLeft: Int, val questionCount: Int, val resume: Boolean, val finished: Boolean)

@Composable
fun StudentHomeScreen(
    lang: Lang,
    onLang: (Lang) -> Unit,
    name: String,
    classId: String,
    attempts: List<AttemptSummary>,
    onDone: () -> Unit,
    quiz: QuizCardState? = null,
    onQuiz: () -> Unit = {},
    onPractice: (() -> Unit)? = null,
    onProgress: (() -> Unit)? = null,
    practiceDone: Int = 0,
    practiceTotal: Int = 5,
    pinnedTopic: String? = null,
) {
    Screen(stringResource(R.string.hello_name, name), lang, onLang, subtitle = stringResource(R.string.class_label, classId)) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (quiz != null && !quiz.finished) {
                Panel(container = MaterialTheme.colorScheme.primaryContainer) {
                    SectionTitle(stringResource(R.string.class_quiz))
                    Text(quiz.title, style = MaterialTheme.typography.bodyLarge)
                    Text(
                        stringResource(R.string.quiz_card_detail, lang.n(quiz.questionCount), lang.n(quiz.minutesLeft)),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Spacer(Modifier.padding(top = 8.dp))
                    BigButton(stringResource(if (quiz.resume) R.string.resume_quiz else R.string.start_quiz), onQuiz)
                }
            }
            if (onPractice != null) {
                Panel(container = MaterialTheme.colorScheme.secondaryContainer) {
                    SectionTitle(stringResource(R.string.todays_practice))
                    Text(
                        stringResource(R.string.practice_done_today, lang.n(practiceDone.coerceAtMost(practiceTotal)), lang.n(practiceTotal)),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    if (pinnedTopic != null) {
                        Text(stringResource(R.string.pinned_note, pinnedTopic), style = MaterialTheme.typography.bodySmall)
                    }
                    Spacer(Modifier.padding(top = 8.dp))
                    BigButton(stringResource(R.string.practice_title), onPractice, color = MaterialTheme.colorScheme.secondary)
                }
            }
            if (onProgress != null) SecondaryButton(stringResource(R.string.my_progress), onProgress)

            Panel {
                SectionTitle(stringResource(R.string.my_quizzes))
                if (attempts.isEmpty()) {
                    Text(stringResource(R.string.no_quizzes_yet), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                attempts.forEach { a ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(a.title, Modifier.weight(1f))
                        Text(
                            if (a.sealed && a.score != null) "${lang.n(a.score)}/${lang.n(a.total)}" else stringResource(R.string.in_progress),
                            style = MaterialTheme.typography.titleSmall,
                        )
                    }
                }
            }
            Spacer(Modifier.weight(1f))
            SecondaryButton(stringResource(R.string.done_sign_out), onDone)
            Text(
                stringResource(R.string.idle_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
