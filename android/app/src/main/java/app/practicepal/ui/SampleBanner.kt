package app.practicepal.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.practicepal.R

/** The "Sample content" strip required at the top of every screen. */
@Composable
fun SampleBanner() {
    Text(
        text = stringResource(R.string.sample_content_banner),
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xFFFFE08A))
            .padding(vertical = 4.dp)
            .semantics { heading() },
        color = Color(0xFF4A3B00),
        fontSize = 13.sp,
        fontWeight = FontWeight.SemiBold,
        textAlign = TextAlign.Center,
    )
}

/** Every screen is built inside this, so the banner cannot be forgotten. */
@Composable
fun Screen(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        SampleBanner()
        content()
    }
}
