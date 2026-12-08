package app.practicepal.ui.screens

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.fillMaxWidth
import app.practicepal.R
import app.practicepal.content.Lang
import app.practicepal.sync.SyncProgress
import app.practicepal.ui.BigButton
import app.practicepal.ui.Panel
import app.practicepal.ui.SectionTitle
import app.practicepal.ui.digits
import app.practicepal.ui.n
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Teacher: the outbox waiting for the server, the last sync and a Sync now button. */
@Composable
fun SyncSection(
    lang: Lang,
    serverUrl: String,
    onServerUrl: (String) -> Unit,
    waiting: Int,
    lastSyncedAt: Long?,
    progress: SyncProgress,
    onSync: () -> Unit,
) {
    Panel {
        SectionTitle(stringResource(R.string.sync_title))
        OutlinedTextField(
            value = serverUrl,
            onValueChange = onServerUrl,
            label = { Text(stringResource(R.string.server_address)) },
            singleLine = true,
            enabled = !progress.running,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
            modifier = Modifier.fillMaxWidth(),
        )
        Text(
            stringResource(R.string.items_waiting, lang.n(waiting)),
            style = MaterialTheme.typography.titleSmall,
            modifier = Modifier.padding(top = 8.dp),
        )
        Text(
            if (lastSyncedAt == null) stringResource(R.string.never_synced)
            else stringResource(R.string.last_synced, formatTime(lang, lastSyncedAt)),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (progress.running) {
            val total = progress.chunkCount
            Text(
                if (total > 0) stringResource(R.string.syncing_part, lang.n(minOf(progress.chunksDone + 1, total)), lang.n(total))
                else stringResource(R.string.syncing),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(top = 6.dp),
            )
            if (total > 0) {
                LinearProgressIndicator(
                    progress = { progress.chunksDone.toFloat() / total },
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                )
            } else {
                LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 4.dp))
            }
        }
        progress.error?.let {
            Text(
                stringResource(R.string.sync_failed, it),
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(top = 6.dp),
            )
        }
        BigButton(stringResource(R.string.sync_now), onSync, Modifier.padding(top = 10.dp), enabled = !progress.running && serverUrl.isNotBlank())
    }
}

private fun formatTime(lang: Lang, millis: Long): String {
    val locale = if (lang == Lang.BN) Locale.forLanguageTag("bn-IN") else Locale.ENGLISH
    return lang.digits(SimpleDateFormat("d MMM, HH:mm", locale).format(Date(millis)))
}
