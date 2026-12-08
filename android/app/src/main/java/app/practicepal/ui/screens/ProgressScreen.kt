package app.practicepal.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.practicepal.R
import app.practicepal.content.Lang
import app.practicepal.content.Topic
import app.practicepal.ui.Panel
import app.practicepal.ui.Screen
import app.practicepal.ui.SecondaryButton
import app.practicepal.ui.SectionTitle
import app.practicepal.ui.n
import kotlin.math.roundToInt

enum class TopicStatus { MASTERED, LEARNING, NOT_STARTED }

data class TopicProgress(
    val name: String,
    val mastery: Double,
    val status: TopicStatus,
    /** Whole days until revision for a mastered topic (0 = due now), else null. */
    val reviseInDays: Int?,
)

/** The student's own topics: mastered, in progress or not started. No ranking, no other students. */
@Composable
fun ProgressScreen(lang: Lang, onLang: (Lang) -> Unit, topics: List<TopicProgress>, onBack: () -> Unit) {
    Screen(stringResource(R.string.progress_title), lang, onLang) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(stringResource(R.string.progress_note), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            topics.forEach { t -> TopicCard(lang, t) }
            SecondaryButton(stringResource(R.string.back_home), onBack)
        }
    }
}

@Composable
private fun TopicCard(lang: Lang, t: TopicProgress) {
    val (label, color) = when (t.status) {
        TopicStatus.MASTERED -> stringResource(R.string.progress_mastered) to Color(0xFF2E7D4F)
        TopicStatus.LEARNING -> stringResource(R.string.progress_learning) to Color(0xFF1F5FA8)
        TopicStatus.NOT_STARTED -> stringResource(R.string.progress_not_started) to MaterialTheme.colorScheme.onSurfaceVariant
    }
    Panel {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(t.name, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            Text(
                label,
                color = Color.White,
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.background(color, MaterialTheme.shapes.small).padding(horizontal = 8.dp, vertical = 2.dp),
            )
        }
        if (t.status != TopicStatus.NOT_STARTED) {
            Box(
                Modifier.padding(top = 10.dp).fillMaxWidth().height(10.dp)
                    .background(MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.shapes.small),
            ) {
                Box(Modifier.fillMaxWidth(t.mastery.toFloat().coerceIn(0.02f, 1f)).fillMaxHeight().background(color, MaterialTheme.shapes.small))
            }
            Text(
                stringResource(R.string.progress_mastery, lang.n((t.mastery * 100).roundToInt())),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
        t.reviseInDays?.let { days ->
            Text(
                if (days <= 0) stringResource(R.string.progress_revise_now) else stringResource(R.string.progress_revise_in, lang.n(days)),
                style = MaterialTheme.typography.bodySmall,
                color = color,
            )
        }
    }
}

/** Teacher: pin a topic for everyone's practice, or let the engine choose. */
@Composable
fun PracticeTopicSection(lang: Lang, topics: List<Topic>, pinned: String?, onPin: (String?) -> Unit) {
    Panel {
        SectionTitle(stringResource(R.string.practice_topic))
        val choices = listOf<Pair<String?, String>>(null to stringResource(R.string.all_topics)) + topics.map { it.id to it.name[lang] }
        choices.forEach { (id, name) ->
            Row(
                Modifier.fillMaxWidth().heightIn(min = 44.dp).clickable { onPin(id) },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButton(selected = pinned == id, onClick = { onPin(id) })
                Text(name, style = MaterialTheme.typography.bodyLarge)
            }
        }
        Text(stringResource(R.string.pin_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
