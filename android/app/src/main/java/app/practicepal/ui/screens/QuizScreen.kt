package app.practicepal.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.practicepal.R
import app.practicepal.content.Item
import app.practicepal.content.Lang
import app.practicepal.engine.ItemType
import app.practicepal.ui.BigButton
import app.practicepal.ui.BnCheckDot
import app.practicepal.ui.Screen
import app.practicepal.ui.SecondaryButton
import app.practicepal.ui.n

/** mm:ss in the current language's digits. */
fun Lang.clock(ms: Long): String {
    val total = (ms + 999) / 1000
    return n((total / 60).toInt()) + ":" + n((total % 60).toInt()).padStart(2, if (this == Lang.BN) '০' else '0')
}

/** One question of the timed quiz, with the timer, question dots and navigation. */
@Composable
fun QuizScreen(
    lang: Lang,
    onLang: (Lang) -> Unit,
    title: String,
    items: List<Item>,
    index: Int,
    responses: Map<Int, String>,
    remainingMs: Long,
    onAnswer: (position: Int, response: String) -> Unit,
    onGoTo: (Int) -> Unit,
    onSubmit: () -> Unit,
) {
    val item = items[index]
    var confirm by remember { mutableStateOf(false) }

    Screen(title, lang, onLang) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                stringResource(R.string.question_x_of_y, lang.n(index + 1), lang.n(items.size)),
                style = MaterialTheme.typography.titleMedium,
            )
            TimerChip(lang, remainingMs)
        }
        Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items.indices.forEach { i ->
                val answered = responses[i]?.isNotBlank() == true
                Box(
                    Modifier
                        .size(32.dp)
                        .background(if (answered) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant, CircleShape)
                        .border(if (i == index) 2.dp else 0.dp, MaterialTheme.colorScheme.onPrimaryContainer, CircleShape)
                        .clickable { onGoTo(i) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(lang.n(i + 1), color = if (answered) Color.White else MaterialTheme.colorScheme.onSurface)
                }
            }
        }
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BnCheckDot(item)
                Text(item.stem[lang], style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(start = 6.dp))
            }
            ItemAnswerInput(item, lang, responses[index], enabled = true) { onAnswer(index, it) }
            Text(stringResource(R.string.answers_saved), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            SecondaryButton(stringResource(R.string.previous), { onGoTo(index - 1) }, Modifier.weight(1f), enabled = index > 0)
            if (index < items.lastIndex) {
                BigButton(stringResource(R.string.next), { onGoTo(index + 1) }, Modifier.weight(1f))
            } else {
                BigButton(stringResource(R.string.submit), { confirm = true }, Modifier.weight(1f))
            }
        }
    }

    if (confirm) {
        val answered = responses.values.count { it.isNotBlank() }
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text(stringResource(R.string.submit_quiz_q)) },
            text = { Text(stringResource(R.string.answered_x_of_y, lang.n(answered), lang.n(items.size))) },
            confirmButton = { TextButton(onClick = { confirm = false; onSubmit() }) { Text(stringResource(R.string.submit)) } },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text(stringResource(R.string.keep_working)) } },
        )
    }
}

@Composable
private fun TimerChip(lang: Lang, remainingMs: Long) {
    val low = remainingMs < 60_000
    Text(
        "⏱ " + lang.clock(remainingMs),
        modifier = Modifier
            .background(if (low) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.primaryContainer, MaterialTheme.shapes.small)
            .padding(horizontal = 10.dp, vertical = 4.dp),
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
        color = if (low) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onPrimaryContainer,
    )
}

/** Options for an MCQ item, or a number field for a numeric one. Shared by quiz and practice. */
@Composable
fun ItemAnswerInput(item: Item, lang: Lang, response: String?, enabled: Boolean, marks: Map<Int, Boolean> = emptyMap(), onChange: (String) -> Unit) {
    when (item.type) {
        ItemType.MCQ -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item.options.forEachIndexed { i, option ->
                val selected = response == i.toString()
                val mark = marks[i]
                val border = when (mark) {
                    true -> Color(0xFF2E7D4F)
                    false -> MaterialTheme.colorScheme.error
                    null -> if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                }
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .border(if (selected || mark != null) 2.dp else 1.dp, border, MaterialTheme.shapes.medium)
                        .background(MaterialTheme.colorScheme.surface, MaterialTheme.shapes.medium)
                        .clickable(enabled = enabled) { onChange(i.toString()) }
                        .padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(selected = selected, onClick = if (enabled) ({ onChange(i.toString()) }) else null)
                    Text(option[lang], style = MaterialTheme.typography.bodyLarge)
                }
            }
        }
        ItemType.NUMERIC -> OutlinedTextField(
            value = response ?: "",
            onValueChange = { text -> onChange(text.filter { it.isDigit() || it in "-−./" || it in '০'..'৯' }.take(12)) },
            enabled = enabled,
            label = { Text(stringResource(R.string.your_answer)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
            modifier = Modifier.fillMaxWidth(),
            textStyle = MaterialTheme.typography.titleLarge,
        )
    }
}

/** After submitting: the score and whether it has reached the teacher. */
@Composable
fun QuizDoneScreen(hubStatus: @Composable () -> Unit = {}, lang: Lang, onLang: (Lang) -> Unit, title: String, score: Int, total: Int, delivered: Boolean, timedOut: Boolean, onHome: () -> Unit) {
    Screen(title, lang, onLang) {
        Column(
            Modifier.fillMaxSize().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
        ) {
            if (timedOut) Text(stringResource(R.string.time_up), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.error)
            Text(stringResource(R.string.quiz_submitted), style = MaterialTheme.typography.headlineSmall)
            Text("${lang.n(score)} / ${lang.n(total)}", style = MaterialTheme.typography.displayMedium, color = MaterialTheme.colorScheme.primary)
            Text(
                stringResource(if (delivered) R.string.result_delivered else R.string.result_waiting),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            hubStatus()
            BigButton(stringResource(R.string.back_home), onHome)
        }
    }
}
