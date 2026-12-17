package io.github.ailnard.bikecomputer.pages

import android.content.Context
import io.github.ailnard.bikecomputer.core.DisplaySettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Anzeige-Einstellungen, dauerhaft in den App-Einstellungen (Format: `DisplaySettings.encode`). */
object DisplaySettingsStore {
    private const val PREFS = "display"
    private const val KEY = "settings"

    private val _settings = MutableStateFlow(DisplaySettings())
    val settings: StateFlow<DisplaySettings> = _settings
    private var loaded = false

    fun load(context: Context) {
        if (loaded) return
        val text = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null)
        _settings.value = text?.let { DisplaySettings.decode(it) } ?: DisplaySettings()
        loaded = true
    }

    fun update(context: Context, change: (DisplaySettings) -> DisplaySettings) {
        val s = change(_settings.value)
        _settings.value = s
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, s.encode()).apply()
    }
}
