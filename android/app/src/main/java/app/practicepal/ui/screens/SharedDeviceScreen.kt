package app.practicepal.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.Image
import app.practicepal.R
import app.practicepal.content.Lang
import app.practicepal.ui.BigButton
import app.practicepal.ui.Screen
import app.practicepal.ui.SecondaryButton

/** The start screen on a shared phone: scan your card, or enter teacher mode. */
@Composable
fun SharedDeviceScreen(
    lang: Lang,
    onLang: (Lang) -> Unit,
    onScan: () -> Unit,
    onTeacher: () -> Unit,
    hubStatus: @Composable () -> Unit = {},
) {
    Screen(stringResource(R.string.app_name), lang, onLang, subtitle = stringResource(R.string.shared_device)) {
        Column(
            Modifier.fillMaxSize().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Image(painterResource(R.drawable.ic_launcher), contentDescription = null, modifier = Modifier.size(88.dp))
            Spacer(Modifier.height(16.dp))
            Text(stringResource(R.string.welcome_title), style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
            Spacer(Modifier.height(8.dp))
            Text(
                stringResource(R.string.welcome_body),
                style = MaterialTheme.typography.bodyLarge,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(28.dp))
            BigButton(stringResource(R.string.scan_my_card), onScan)
            Spacer(Modifier.height(24.dp))
            hubStatus()
            Spacer(Modifier.weight(1f))
            SecondaryButton(stringResource(R.string.teacher_mode), onTeacher)
        }
    }
}
