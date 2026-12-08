package app.practicepal.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.practicepal.BuildConfig
import app.practicepal.content.Item

/** Debug builds only: a small dot on items whose Bengali text has not been checked yet. */
@Composable
fun BnCheckDot(item: Item, modifier: Modifier = Modifier) {
    if (!BuildConfig.DEBUG || item.bnChecked) return
    Box(
        modifier
            .size(8.dp)
            .background(Color(0xFFE8710A), CircleShape)
            .semantics { contentDescription = "Bengali not yet checked" },
    )
}
