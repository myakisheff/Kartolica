package com.kartolika.app.ui.theme

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/**
 * Семантические цвета редизайна, которых нет в базовой схеме M3:
 * фон экранов, карточки, мятные акценты, тексты и служебные оттенки.
 * Светлые значения — из макетов, тёмные — адаптация под графитовую тему.
 */
data class ExtraColors(
    // Фон экранов (кремовый в светлой теме)
    val screenBackground: Color,
    // Карточки и контролы
    val card: Color,
    // Мятные акценты
    val mintActive: Color,
    val mintFab: Color,
    val mintBanner: Color,
    // Цвет содержимого на мятном (иконки FAB, текст активного сегмента)
    val onMint: Color,
    // Акценты: тёмный чирок для текста, чирок для границ и кнопок-контуров
    val accentDark: Color,
    val accentTeal: Color,
    val dotTeal: Color,
    // Тексты и иконки
    val inkDark: Color,
    val inkGray: Color,
    val iconGray: Color,
    // Поля ввода и шиты
    val fieldBorder: Color,
    val sheetSurface: Color,
    val placeholderBg: Color,
    val placeholderIcon: Color,
    // Прочее
    val dotInactive: Color,
    val deleteRed: Color,
    val divider: Color,
    val offTrack: Color,
    val offThumb: Color,
    val offBorder: Color,
)

val LightExtras = ExtraColors(
    screenBackground = Color(0xFFF2EFE9),
    card = Color(0xFFE4E2EC),
    mintActive = Color(0xFFA9D8C5),
    mintFab = Color(0xFFB8E0D2),
    mintBanner = Color(0xFFE7F2EC),
    onMint = Color(0xFF1F5C4E),
    accentDark = Color(0xFF1F5C4E),
    accentTeal = Color(0xFF2E7D6B),
    dotTeal = Color(0xFF1A7A5E),
    inkDark = Color(0xFF2A2F35),
    inkGray = Color(0xFF6E7378),
    iconGray = Color(0xFF3F4750),
    fieldBorder = Color(0xFFD9D6CE),
    sheetSurface = Color(0xFFFFFFFF),
    placeholderBg = Color(0xFFF1EFE9),
    placeholderIcon = Color(0xFFB8B4A6),
    dotInactive = Color(0xFFE4E2EC),
    deleteRed = Color(0xFFD0502A),
    divider = Color(0xFFEAE8E1),
    offTrack = Color(0xFFF2EFE9),
    offThumb = Color(0xFF8A8578),
    offBorder = Color(0xFFC9C6BF),
)

val DarkExtras = ExtraColors(
    screenBackground = Color(0xFF1F2933),
    card = Color(0xFF2A313D),
    mintActive = Color(0xFF4E8D77),
    mintFab = Color(0xFF6FC0A7),
    mintBanner = Color(0xFF23423A),
    onMint = Color(0xFF0C3B31),
    accentDark = Color(0xFF6FC0A7),
    accentTeal = Color(0xFF6FC0A7),
    dotTeal = Color(0xFF6FC0A7),
    inkDark = Color(0xFFF2EFE9),
    inkGray = Color(0xFFB9BEC2),
    iconGray = Color(0xFFC6C8C3),
    fieldBorder = Color(0xFF4A545E),
    sheetSurface = Color(0xFF2A313D),
    placeholderBg = Color(0xFF333B44),
    placeholderIcon = Color(0xFF8A8F96),
    dotInactive = Color(0xFF4A545E),
    deleteRed = Color(0xFFE57B5A),
    divider = Color(0xFF3E4650),
    offTrack = Color(0xFF2E3540),
    offThumb = Color(0xFF9BA1A6),
    offBorder = Color(0xFF4A545E),
)

val LocalKartolikaColors = staticCompositionLocalOf { LightExtras }
