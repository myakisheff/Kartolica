package com.kartolika.app.ui.theme

import androidx.compose.ui.graphics.Color
/*
// Бренд
val BrandTeal = Color(0xFF2C6E63)        // доминанта: шапки, кнопки, FAB
val BrandTealDark = Color(0xFF1F4F47)    // нажатые состояния
val BrandTealLight = Color(0xFFA8C8BF)   // заливки, чипы фона
val BrandCoral = Color(0xFFE2725B)       // акцент: до 5–10% экрана
val BrandCoralDark = Color(0xFFC25A45)   // нажатый коралл

// Поверхности (светлая тема)
val BackgroundCream = Color(0xFFF9F3E7)  // фон экранов
val SurfaceLight = Color(0xFFFFFDF7)     // карточки, диалоги
val DividerWarm = Color(0xFFE2DACB)
val GrayWarm = Color(0xFF8A8579)         // вторичный текст, неактивные элементы

// Поверхности (тёмная тема) — тёплый графит с лёгким тёплым подтоном
val BackgroundDark = Color(0xFF1B1A17)
val SurfaceDark = Color(0xFF232220)
val DividerWarmDark = Color(0xFF34322D)

// Текст
val TextGraphite = Color(0xFF33322E)
val TextSecondary = Color(0xFF6B665C)
val TextOnBrand = Color(0xFFF9F3E7)      // текст на чироке

// Состояния (в схему не входят, используем напрямую в статус-чипах)
val SyncPending = Color(0xFFE2A93B)
val SyncError = Color(0xFFB3402E)
val SyncOk = Color(0xFF3E7C4F)

val onErrorLight = Color.White
val onErrorDark = Color.White
val onSurfaceDark = Color(0xFFE8E2D6)
val onSurfaceVariantDark = Color(0xFFB7B1A4)
val onBackgroundDark = Color(0xFFE8E2D6)
 */

// Чирок (основной) - шапки, кнопки, акцентные элементы, иконка метки
val Chir = Color(0xFF2E7D6B)
// Тёмный чирок — нажатия, градиенты, нижние панели
val DarkChir = Color(0xFF1F5C4E)
// Коралл (акцент) — FAB, активный фильтр, прогресс синхронизации
val Coral = Color(0xFFF2794B)
// Кремовый — основной фон светлой темы, карточки
val Cream = Color(0xFFFAF6EF)
// Тёплый серый — разделители, неактивные чипы, скелетоны
val WarmGray = Color(0xFFE8E2D8)
// Графит — основной текст, иконки; фон тёмной темы
val Graphite = Color(0xFF1F2933)

// ── (тинты/шейды палитры для Material 3)
// Светлая тема
val ChirContainer = Color(0xFFC9E8DC)      // светлый чирок — контейнеры кнопок
val OnChirContainer = Color(0xFF0F4A3C)
val CoralContainer = Color(0xFFFFDCCB)     // светлый коралл — контейнеры акцентов
val OnCoralContainer = Color(0xFF8A3413)
val DarkChirContainer = Color(0xFFA8D3C4)
val OnDarkChirContainer = Color(0xFF0B3B2F)
val WarmGrayDark = Color(0xFFB4AEA1)       // затемнённый тёплый серый — outline
val OnSurfaceVariantLight = Color(0xFF4A545E)

// Тёмная тема
val ChirLight = Color(0xFF6FC0A7)          // осветлённый чирок — primary на тёмном фоне
val OnChirDark = Color(0xFF0C3B31)
val CoralOnDark = Color(0xFFF2794B)        // коралл хорошо читается и на тёмном
val OnCoralDark = Color(0xFF441A00)
val DarkChirOnDarkContainer = Color(0xFF356858)
val OnDarkChirOnDarkContainer = Color(0xFFC9E8DC)
val GraphiteSurface = Color(0xFF2A313D)    // приподнятые поверхности тёмной темы
val GraphiteSurfaceVariant = Color(0xFF333B44)
val OnSurfaceVariantDark = Color(0xFFC6C8C3)
val OutlineDark = Color(0xFF918C7E)
val TextOnDark = Color(0xFFF2EFE9)         // кремовый текст на графите

// Ошибки - стандартные значения Material 3
val ErrorLight = Color(0xFFB3261E)
val OnErrorLight = Color(0xFFFFFFFF)
val ErrorContainerLight = Color(0xFFF9DEDC)
val OnErrorContainerLight = Color(0xFF410E0B)
val ErrorDark = Color(0xFFF2B8B5)
val OnErrorDark = Color(0xFF601410)
val ErrorContainerDark = Color(0xFF8C1D18)
val OnErrorContainerDark = Color(0xFFF9DEDC)