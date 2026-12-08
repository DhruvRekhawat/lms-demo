package app.practicepal.ui

import android.content.Context
import android.content.res.Configuration
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import app.practicepal.content.Lang
import java.util.Locale

val LocalLang = staticCompositionLocalOf { Lang.EN }

/**
 * Applies the in-app language to everything below: string resources (via a localized
 * context) and content text (via [LocalLang]). Works on Android 9 without AppCompat.
 */
@Composable
fun Localized(lang: Lang, content: @Composable () -> Unit) {
    val base = LocalContext.current
    val localized: Context = remember(base, lang) {
        val config = Configuration(base.resources.configuration).apply {
            setLocale(if (lang == Lang.BN) Locale.forLanguageTag("bn-IN") else Locale.ENGLISH)
        }
        base.createConfigurationContext(config)
    }
    CompositionLocalProvider(
        LocalContext provides LocalizedContext(base, localized),
        LocalConfiguration provides localized.resources.configuration,
        LocalLang provides lang,
        content = content,
    )
}

/** Keeps the activity as the base context (for CameraX, permissions) but serves localized resources. */
private class LocalizedContext(base: Context, private val localized: Context) : android.content.ContextWrapper(base) {
    override fun getResources() = localized.resources
}

private const val BENGALI_ZERO = '০'

/** Writes digits in the current language: ৩/৫ in Bengali, 3/5 in English. */
fun Lang.digits(text: String): String =
    if (this == Lang.BN) text.map { if (it in '0'..'9') BENGALI_ZERO + (it - '0') else it }.joinToString("") else text

fun Lang.n(value: Int): String = digits(value.toString())
