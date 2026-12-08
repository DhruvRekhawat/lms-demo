package app.practicepal.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import app.practicepal.content.Lang
import app.practicepal.ui.Screen
import app.practicepal.ui.SecondaryButton

/** Full-screen camera with a framing square, an instruction and an optional error. */
@Composable
fun ScanScreen(
    title: String,
    instruction: String,
    error: String?,
    cancelLabel: String,
    lang: Lang,
    onLang: (Lang) -> Unit,
    onCancel: () -> Unit,
    camera: @Composable () -> Unit,
) {
    Screen(title, lang, onLang) {
        Box(Modifier.weight(1f).fillMaxWidth().background(Color.Black), contentAlignment = Alignment.Center) {
            camera()
            Box(Modifier.size(240.dp).border(3.dp, Color.White, MaterialTheme.shapes.medium))
        }
        Column(Modifier.padding(16.dp)) {
            Text(instruction, style = MaterialTheme.typography.bodyLarge)
            if (error != null) {
                Text(
                    error,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
            SecondaryButton(cancelLabel, onCancel, Modifier.padding(top = 12.dp))
        }
    }
}

/** What JVM screenshot tests show in place of the live camera. */
@Composable
fun CameraPlaceholder() {
    Box(Modifier.fillMaxSize().background(Color(0xFF263238)))
}
