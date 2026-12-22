package com.kartolika.app.util

import android.os.SystemClock
import android.util.Log

/**
 * Тайминг холодного старта (раздел 2.9 курсовой работы).
 * Отсчёт ведётся от начала Application.onCreate по SystemClock.elapsedRealtime
 *
 * Этапы размечаются вызовами mark() в коде приложения; сводка печатается
 * методом summary() после последнего этапа.
 *
 * Замер внешним способом: adb shell am start -W com.kartolica.app/.MainActivity
 * (TotalTime/WaitTime) + logcat по тегу KartolikaStartup.
 */
object StartupTimer {

    private const val TAG = "KartolikaStartup"

    private var startMs = -1L
    private val marks = mutableListOf<Pair<String, Long>>()

    /** Начало отсчёта: вызывается первым действием в Application.onCreate(). */
    fun begin() {
        startMs = SystemClock.elapsedRealtime()
        marks.clear()
        Log.i(TAG, "отсчёт начат (Application.onCreate)")
    }

    /** Отметка этапа: печатает время от начала отсчёта. */
    fun mark(stage: String) {
        if (startMs < 0) begin()
        val elapsed = SystemClock.elapsedRealtime() - startMs
        marks += stage to elapsed
        Log.i(TAG, "$stage: $elapsed мс")
    }

    /** Сводка по всем этапам */
    fun summary() {
        if (startMs < 0) return
        Log.i(TAG, "ИТОГО: " + marks.joinToString(" | ") { "${it.first}=${it.second} мс" })
    }
}