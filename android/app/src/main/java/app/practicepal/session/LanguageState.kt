package app.practicepal.session

import android.content.SharedPreferences
import app.practicepal.content.Lang
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * The UI and content language. Each student keeps their own choice in their database;
 * the device default applies when nobody is signed in.
 */
class LanguageState(private val prefs: SharedPreferences, systemLang: Lang) {
    private val deviceDefault: Lang = prefs.getString(KEY, null)?.let(Lang::valueOf) ?: systemLang
    private val _lang = MutableStateFlow(deviceDefault)
    val lang: StateFlow<Lang> = _lang.asStateFlow()

    /** Applies a student's saved choice, or the device default if they have none. */
    fun useStudentChoice(saved: Lang?) {
        _lang.value = saved ?: prefs.getString(KEY, null)?.let(Lang::valueOf) ?: deviceDefault
    }

    fun useDeviceDefault() {
        _lang.value = prefs.getString(KEY, null)?.let(Lang::valueOf) ?: deviceDefault
    }

    /** Sets the language; [persistForDevice] is false while a student is signed in (their database stores it). */
    fun set(lang: Lang, persistForDevice: Boolean) {
        _lang.value = lang
        if (persistForDevice) prefs.edit().putString(KEY, lang.name).apply()
    }

    private companion object {
        const val KEY = "device_language"
    }
}
