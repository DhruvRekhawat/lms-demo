package app.practicepal.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.practicepal.R
import app.practicepal.content.Lang

/** The "Sample content" strip required at the top of every screen. */
@Composable
fun SampleBanner() {
    Text(
        text = stringResource(R.string.sample_content_banner),
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xFFFFE08A))
            .padding(vertical = 3.dp)
            .semantics { heading() },
        color = Color(0xFF4A3B00),
        fontSize = 13.sp,
        fontWeight = FontWeight.SemiBold,
        textAlign = TextAlign.Center,
    )
}

/** The বাংলা / English switch shown in every screen's top bar. */
@Composable
fun LanguageSwitch(lang: Lang, onChange: (Lang) -> Unit) {
    Row {
        listOf(Lang.BN to "বাংলা", Lang.EN to "English").forEach { (l, label) ->
            val selected = l == lang
            TextButton(
                onClick = { onChange(l) },
                modifier = Modifier.background(
                    if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
                    MaterialTheme.shapes.small,
                ),
            ) {
                Text(label, color = if (selected) Color.White else MaterialTheme.colorScheme.primary, fontFamily = NotoBengali)
            }
        }
    }
}

/**
 * Every screen is built inside this: banner, a title bar with the language switch, then content.
 */
@Composable
fun Screen(
    title: String,
    lang: Lang,
    onLang: (Lang) -> Unit,
    subtitle: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).safeDrawingPadding()) {
        SampleBanner()
        Row(
            Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface).padding(start = 16.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (subtitle != null) {
                    Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                }
            }
            LanguageSwitch(lang, onLang)
        }
        content()
    }
}
