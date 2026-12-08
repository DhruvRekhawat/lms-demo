package app.practicepal.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.practicepal.R
import app.practicepal.content.Content
import app.practicepal.content.Lang
import app.practicepal.ui.BigButton
import app.practicepal.ui.BnCheckDot
import app.practicepal.ui.Screen
import app.practicepal.ui.SecondaryButton
import app.practicepal.ui.digits
import app.practicepal.ui.n

const val QUIZ_SIZE = 5

/** The teacher picks 5 items for a 10-minute quiz. */
@Composable
fun CreateQuizScreen(
    lang: Lang,
    onLang: (Lang) -> Unit,
    content: Content,
    selected: List<String>,
    onToggle: (String) -> Unit,
    onPickForMe: () -> Unit,
    onStart: () -> Unit,
    onCancel: () -> Unit,
) {
    Screen(stringResource(R.string.create_quiz), lang, onLang, subtitle = stringResource(R.string.quiz_rules, lang.n(QUIZ_SIZE), lang.n(10))) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.selected_x_of_y, lang.n(selected.size), lang.n(QUIZ_SIZE)),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f),
            )
            SecondaryButton(stringResource(R.string.pick_for_me), onPickForMe, Modifier.weight(1f))
        }
        LazyColumn(Modifier.weight(1f)) {
            content.topics.forEach { topic ->
                item(key = topic.id) {
                    Text(
                        topic.name[lang],
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(start = 16.dp, top = 12.dp, bottom = 4.dp),
                    )
                }
                items(content.items.filter { it.topic == topic.id }, key = { it.id }) { item ->
                    val checked = item.id in selected
                    Row(
                        Modifier.fillMaxWidth().clickable { onToggle(item.id) }.padding(horizontal = 8.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(checked = checked, onCheckedChange = { onToggle(item.id) }, enabled = checked || selected.size < QUIZ_SIZE)
                        Column(Modifier.weight(1f)) {
                            Text(item.stem[lang], style = MaterialTheme.typography.bodyMedium)
                            Text(
                                stringResource(R.string.difficulty_label, lang.digits("%+d".format(item.difficulty.toInt()))),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        BnCheckDot(item, Modifier.padding(8.dp))
                    }
                    HorizontalDivider()
                }
            }
        }
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            BigButton(stringResource(R.string.start_quiz_for_class), onStart, enabled = selected.size == QUIZ_SIZE)
            SecondaryButton(stringResource(R.string.cancel), onCancel)
        }
    }
}

/** A balanced default: items closest to difficulty 0, spread across topics. */
fun pickBalanced(content: Content): List<String> {
    val byTopic = content.topics.map { t -> content.items.filter { it.topic == t.id }.sortedBy { kotlin.math.abs(it.difficulty) } }
    val picked = mutableListOf<String>()
    var round = 0
    while (picked.size < QUIZ_SIZE) {
        byTopic.forEach { list -> if (picked.size < QUIZ_SIZE && round < list.size) picked += list[round].id }
        round++
    }
    return picked
}
