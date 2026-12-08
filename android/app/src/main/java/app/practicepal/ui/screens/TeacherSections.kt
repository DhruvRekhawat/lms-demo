package app.practicepal.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.practicepal.R
import app.practicepal.content.Lang
import app.practicepal.ui.BigButton
import app.practicepal.ui.Panel
import app.practicepal.ui.SectionTitle
import app.practicepal.ui.n

data class ResultRow(val name: String, val score: Int, val total: Int)

/** The running quiz, its timer and the live list of who has submitted. */
@Composable
fun QuizSection(
    lang: Lang,
    quizTitle: String?,
    remainingMs: Long,
    results: List<ResultRow>,
    onCreate: () -> Unit,
) {
    Panel {
        SectionTitle(stringResource(R.string.class_quiz))
        if (quizTitle == null) {
            Text(stringResource(R.string.no_quiz_running), color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(quizTitle, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                Text(
                    if (remainingMs > 0) "⏱ " + lang.clock(remainingMs) else stringResource(R.string.time_up),
                    style = MaterialTheme.typography.titleMedium,
                )
            }
            Text(
                stringResource(R.string.submitted_count, lang.n(results.size)),
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.padding(top = 10.dp, bottom = 4.dp),
            )
            results.forEach { r ->
                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("✓ " + r.name, style = MaterialTheme.typography.bodyLarge)
                    Text("${lang.n(r.score)}/${lang.n(r.total)}", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyLarge)
                }
                HorizontalDivider()
            }
        }
        BigButton(stringResource(R.string.create_quiz), onCreate, Modifier.padding(top = 12.dp))
    }
}
