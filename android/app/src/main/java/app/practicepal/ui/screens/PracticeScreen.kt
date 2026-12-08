package app.practicepal.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.practicepal.R
import app.practicepal.content.Content
import app.practicepal.content.Lang
import app.practicepal.engine.Answer
import app.practicepal.engine.Selection
import app.practicepal.engine.SelectionReason
import app.practicepal.practice.PracticePhase
import app.practicepal.practice.PracticeState
import app.practicepal.ui.BigButton
import app.practicepal.ui.BnCheckDot
import app.practicepal.ui.Panel
import app.practicepal.ui.Screen
import app.practicepal.ui.SecondaryButton
import app.practicepal.ui.n
import kotlin.math.roundToInt

private val Green = Color(0xFF2E7D4F)

/** One item of today's practice, with feedback, the hint ladder and the worked solution. */
@Composable
fun PracticeScreen(
    lang: Lang,
    onLang: (Lang) -> Unit,
    content: Content,
    state: PracticeState,
    onResponse: (String) -> Unit,
    onCheck: () -> Unit,
    onHint: () -> Unit,
    onSolution: () -> Unit,
    onNext: () -> Unit,
    onHome: () -> Unit,
) {
    if (state.phase == PracticePhase.FINISHED) {
        PracticeFinished(lang, onLang, state.number, onHome)
        return
    }
    val item = state.item
    val topicName = content.topic(item.topic).name[lang]
    val subtitle = stringResource(R.string.question_x_of_y, lang.n(state.number), lang.n(state.total))

    val scroll = rememberScrollState()
    // Bring the newest hint, or the solution, into view.
    LaunchedEffect(item.id, state.hintsShown, state.phase) {
        if (state.hintsShown > 0 || state.itemDone) {
            withFrameNanos { }
            scroll.animateScrollTo(scroll.maxValue)
        } else {
            scroll.scrollTo(0)
        }
    }
    Screen(stringResource(R.string.practice_title), lang, onLang, subtitle = subtitle) {
        Column(
            Modifier.weight(1f).verticalScroll(scroll).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                topicName,
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier
                    .background(MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.shapes.small)
                    .padding(horizontal = 8.dp, vertical = 3.dp),
            )
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DifficultyMeter(item.difficulty)
                Text(
                    stringResource(R.string.level_label, difficultyLabel(item.difficulty)),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                whyThisItem(state.selection, content, lang),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                BnCheckDot(item)
                Text(item.stem[lang], style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(start = 6.dp))
            }

            val done = state.itemDone
            val correctIndex = (item.answer as? Answer.Choice)?.index
            val marks = state.wrongChoices.associateWith { false } +
                (if (done && correctIndex != null) mapOf(correctIndex to true) else emptyMap())
            ItemAnswerInput(item, lang, state.response.ifEmpty { null }, enabled = state.phase == PracticePhase.ANSWERING, marks = marks) {
                onResponse(it)
            }

            item.hints.take(state.hintsShown).forEachIndexed { i, hint ->
                Panel(container = Color(0xFFFFF6DD)) {
                    Text(
                        stringResource(R.string.hint_n_of_3, lang.n(i + 1), lang.n(item.hints.size)) + " · " + hintKind(i),
                        style = MaterialTheme.typography.labelLarge,
                        color = Color(0xFF6B5200),
                    )
                    Text(hint[lang], style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = 4.dp))
                }
            }

            when (state.phase) {
                PracticePhase.WRONG -> Feedback(stringResource(R.string.wrong_feedback), MaterialTheme.colorScheme.error)
                PracticePhase.ANSWERING -> if (state.hintsShown > 0) {
                    Text(stringResource(R.string.retry_with_hint), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                PracticePhase.CORRECT -> Feedback(stringResource(R.string.correct_feedback), Green)
                PracticePhase.SOLUTION -> Feedback(stringResource(R.string.solution_intro), MaterialTheme.colorScheme.onSurface)
                PracticePhase.FINISHED -> Unit
            }
            if (done) {
                Text(
                    stringResource(
                        R.string.mastery_change,
                        topicName,
                        lang.n((state.masteryBefore * 100).roundToInt()),
                        lang.n((state.masteryAfter * 100).roundToInt()),
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Panel(container = Color(0xFFE8F3EC)) {
                    Text(stringResource(R.string.worked_solution), style = MaterialTheme.typography.labelLarge, color = Green)
                    Text(item.solution[lang], style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = 4.dp))
                }
            }
        }

        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            when {
                state.itemDone -> BigButton(
                    stringResource(if (state.number >= state.total) R.string.finish_practice else R.string.next_question),
                    onNext,
                )
                state.phase == PracticePhase.WRONG -> BigButton(stringResource(R.string.need_hint), onHint, color = Color(0xFFB07D00))
                else -> {
                    BigButton(stringResource(R.string.check_answer), onCheck, enabled = state.response.isNotBlank())
                    if (state.canTakeHint) SecondaryButton(stringResource(R.string.another_hint), onHint)
                    if (state.canShowSolution) SecondaryButton(stringResource(R.string.show_solution), onSolution)
                }
            }
        }
    }
}

@Composable
private fun Feedback(text: String, color: Color) {
    Text(text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = color)
}

@Composable
private fun PracticeFinished(lang: Lang, onLang: (Lang) -> Unit, count: Int, onHome: () -> Unit) {
    Screen(stringResource(R.string.practice_title), lang, onLang) {
        Column(
            Modifier.fillMaxSize().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
        ) {
            Text("✓", style = MaterialTheme.typography.displayMedium, color = Green)
            Text(stringResource(R.string.practice_done_title), style = MaterialTheme.typography.headlineSmall)
            Text(
                stringResource(R.string.practice_done_body, lang.n(count)),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            BigButton(stringResource(R.string.back_home), onHome)
        }
    }
}

/** Five dots, filled up to the item's difficulty (−2 → one dot, +2 → five). */
@Composable
fun DifficultyMeter(difficulty: Double) {
    val filled = (difficulty.roundToInt() + 3).coerceIn(1, 5)
    Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        repeat(5) { i ->
            Box(
                Modifier.size(8.dp).background(
                    if (i < filled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                    CircleShape,
                ),
            )
        }
    }
}

@Composable
fun difficultyLabel(difficulty: Double): String = stringResource(
    when (difficulty.roundToInt().coerceIn(-2, 2)) {
        -2 -> R.string.diff_m2
        -1 -> R.string.diff_m1
        0 -> R.string.diff_0
        1 -> R.string.diff_p1
        else -> R.string.diff_p2
    },
)

@Composable
private fun hintKind(index: Int): String = stringResource(
    when (index) {
        0 -> R.string.hint_kind_1
        1 -> R.string.hint_kind_2
        else -> R.string.hint_kind_3
    },
)

/**
 * The engine's reason for the item, in the student's language. Mirrors
 * [app.practicepal.engine.PracticeEngine.explain], which is the English reference sentence.
 */
@Composable
fun whyThisItem(selection: Selection, content: Content, lang: Lang): String {
    val topic = content.topic(selection.topic).name[lang]
    val percent = lang.n((selection.mastery * 100).roundToInt())
    val why = when (selection.reason) {
        SelectionReason.REVISION_DUE -> stringResource(R.string.why_revision, topic)
        SelectionReason.EARLY_REVIEW -> stringResource(R.string.why_early, topic)
        SelectionReason.LOWEST_MASTERY ->
            if (selection.pinned) stringResource(R.string.why_pinned, topic, percent)
            else stringResource(R.string.why_lowest, topic, percent)
    }
    val level = stringResource(R.string.why_level, difficultyLabel(selection.item.difficulty))
    val repeat = if (selection.reusedSeenItem) " " + stringResource(R.string.why_repeat) else ""
    return "$why $level$repeat"
}
