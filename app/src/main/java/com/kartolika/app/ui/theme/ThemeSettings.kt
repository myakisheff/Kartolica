package com.kartolika.app.ui.theme

import android.content.Context
import com.kartolika.app.di.ServiceLocator
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import androidx.core.content.edit

/** Режим темы приложения. */
enum class ThemeMode { SYSTEM, LIGHT, DARK }

/**
 * Выбранный режим темы. Хранится в SharedPreferences
 */
object ThemeSettings {

    private const val PREFS_NAME = "kartolika_prefs"
    private const val KEY_THEME_MODE = "theme_mode"

    private val _mode = MutableStateFlow(loadInitial())
    val mode: StateFlow<ThemeMode> = _mode.asStateFlow()

    fun set(mode: ThemeMode) {
        _mode.value = mode
        runCatching {
            ServiceLocator.appContext
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit {
                    putString(KEY_THEME_MODE, mode.name)
                }
        }
    }

    private fun loadInitial(): ThemeMode = runCatching {
        val saved = ServiceLocator.appContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_THEME_MODE, null)
        saved?.let { name -> runCatching { ThemeMode.valueOf(name) }.getOrNull() }
            ?: ThemeMode.SYSTEM
    }.getOrDefault(ThemeMode.SYSTEM)
}