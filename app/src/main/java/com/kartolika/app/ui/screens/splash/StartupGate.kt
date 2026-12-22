package com.kartolika.app.ui.screens.splash

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Флаг готовности первого экрана (оптимизация холодного старта, раздел 2.9).
 * Устанавливается из MapsListViewModel в момент первой загрузки списка карт
 * из Room. Стартовый оверлей закрывается по этому флагу событийно, а не по
 * фиксированному таймеру — «воспринимаемое» время запуска сокращается.
 */
object StartupGate {
    var contentReady: Boolean by mutableStateOf(false)
}
