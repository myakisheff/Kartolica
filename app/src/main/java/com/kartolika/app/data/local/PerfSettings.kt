package com.kartolika.app.data.local

import android.content.Context
import com.kartolika.app.di.ServiceLocator
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Настройки экспериментов производительности (раздел 2.10).
 *
 * Кластеризация — переключатель вкл/выкл, чтобы на одном и том же наборе
 * данных замерять рендер «до» и «после». Панель производительности —
 * отладочный оверлей на экране карты (FPS + бенчмарк рендера).
 */
object PerfSettings {

    private const val PREFS_NAME = "kartolika_prefs"
    private const val KEY_CLUSTERING = "clustering_enabled"
    private const val KEY_PERF_PANEL = "perf_panel_enabled"

    private val prefs get() =
        ServiceLocator.appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _clusteringEnabled =
        MutableStateFlow(runCatching { prefs.getBoolean(KEY_CLUSTERING, true) }.getOrDefault(true))
    val clusteringEnabled: StateFlow<Boolean> = _clusteringEnabled

    private val _perfPanelEnabled =
        MutableStateFlow(runCatching { prefs.getBoolean(KEY_PERF_PANEL, false) }.getOrDefault(false))
    val perfPanelEnabled: StateFlow<Boolean> = _perfPanelEnabled

    fun setClusteringEnabled(value: Boolean) {
        prefs.edit().putBoolean(KEY_CLUSTERING, value).apply()
        _clusteringEnabled.value = value
    }

    fun setPerfPanelEnabled(value: Boolean) {
        prefs.edit().putBoolean(KEY_PERF_PANEL, value).apply()
        _perfPanelEnabled.value = value
    }

    // Время последней успешной синхронизации (0 — ещё не синхронизировались)
    private const val KEY_LAST_SYNC = "last_sync_at"
    private val _lastSyncAt =
        MutableStateFlow(runCatching { prefs.getLong(KEY_LAST_SYNC, 0L) }.getOrDefault(0L))
    val lastSyncAt: StateFlow<Long> = _lastSyncAt

    fun setLastSyncAt(millis: Long) {
        prefs.edit().putLong(KEY_LAST_SYNC, millis).apply()
        _lastSyncAt.value = millis
    }
}