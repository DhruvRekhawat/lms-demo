package app.practicepal

import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import app.practicepal.content.ContentLoader
import app.practicepal.content.Lang
import app.practicepal.ui.HomeScreen
import app.practicepal.ui.PracticePalTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val content = runCatching { ContentLoader.load(this) }
            .onFailure { Log.e("PracticePal", "content failed to load", it) }
            .getOrNull()
        // Phase 5 adds the in-app language switch; until then follow the device language.
        val lang = if (resources.configuration.locales[0].language == "bn") Lang.BN else Lang.EN
        setContent {
            PracticePalTheme {
                HomeScreen(content, lang)
            }
        }
    }
}
