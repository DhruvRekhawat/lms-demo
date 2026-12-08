package app.practicepal.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.practicepal.BuildConfig
import app.practicepal.R
import app.practicepal.content.Content
import app.practicepal.content.Lang

/** Phase 0/1 placeholder: shows that content loaded. Later phases replace it with sign-in. */
@Composable
fun HomeScreen(content: Content?, lang: Lang) {
    Screen {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineMedium)
            Text(stringResource(R.string.scaffold_tagline), style = MaterialTheme.typography.bodyLarge)
            Text(
                if (content == null) stringResource(R.string.content_load_failed)
                else stringResource(R.string.content_loaded, content.items.size, content.topics.size),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        if (content != null && BuildConfig.DEBUG) {
            Text(
                stringResource(R.string.debug_bn_unchecked),
                Modifier.padding(horizontal = 16.dp),
                style = MaterialTheme.typography.labelSmall,
            )
            LazyColumn(Modifier.fillMaxWidth()) {
                items(content.items, key = { it.id }) { item ->
                    Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        BnCheckDot(item)
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text("${item.id} · ${content.topic(item.topic).name[lang]}", style = MaterialTheme.typography.labelMedium)
                            Text(item.stem[lang], style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                    HorizontalDivider()
                }
            }
        }
    }
}
