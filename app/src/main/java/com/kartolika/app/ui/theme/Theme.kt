package com.kartolika.app.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

/*
private val LightColorScheme = lightColorScheme(
    primary = BrandTeal,
    onPrimary = TextOnBrand,
    primaryContainer = BrandTealLight,
    onPrimaryContainer = BrandTealDark,

    secondary = BrandCoral,
    onSecondary = TextOnBrand,
    tertiary = BrandCoralDark,

    background = BackgroundCream,
    onBackground = TextGraphite,
    surface = SurfaceLight,
    onSurface = TextGraphite,
    surfaceVariant = DividerWarm,
    onSurfaceVariant = TextSecondary,
    outline = GrayWarm,

    error = SyncError,
    onError = onErrorLight
)

private val DarkColorScheme = darkColorScheme(
    primary = BrandTealLight,
    onPrimary = BrandTealDark,
    primaryContainer = BrandTeal,
    onPrimaryContainer = BrandTealLight,

    secondary = BrandCoral,
    onSecondary = BackgroundDark,
    tertiary = BrandCoralDark,

    background = BackgroundDark,
    onBackground = onBackgroundDark,
    surface = SurfaceDark,
    onSurface = onSurfaceDark,
    surfaceVariant = DividerWarmDark,
    onSurfaceVariant = onSurfaceVariantDark,
    outline = GrayWarm,

    error = SyncError,
    onError = onErrorDark
)
 */

private val LightColors = lightColorScheme(
    primary = Chir,
    onPrimary = Color.White,
    primaryContainer = ChirContainer,
    onPrimaryContainer = OnChirContainer,

    secondary = Coral,
    onSecondary = Color.White,
    secondaryContainer = CoralContainer,
    onSecondaryContainer = OnCoralContainer,

    tertiary = DarkChir,
    onTertiary = Color.White,
    tertiaryContainer = DarkChirContainer,
    onTertiaryContainer = OnDarkChirContainer,

    background = Cream,
    onBackground = Graphite,
    surface = Cream,
    onSurface = Graphite,

    surfaceVariant = WarmGray,
    onSurfaceVariant = OnSurfaceVariantLight,
    outline = WarmGrayDark,

    error = ErrorLight,
    onError = OnErrorLight,
    errorContainer = ErrorContainerLight,
    onErrorContainer = OnErrorContainerLight,
)

private val DarkColors = darkColorScheme(
    primary = ChirLight,
    onPrimary = OnChirDark,
    primaryContainer = DarkChirOnDarkContainer,
    onPrimaryContainer = OnDarkChirOnDarkContainer,

    secondary = CoralOnDark,
    onSecondary = OnCoralDark,
    secondaryContainer = Color(0xFF8A3413),
    onSecondaryContainer = CoralContainer,

    tertiary = Chir,
    onTertiary = Color.White,
    tertiaryContainer = DarkChir,
    onTertiaryContainer = DarkChirContainer,

    background = Graphite,
    onBackground = TextOnDark,
    surface = Graphite,
    onSurface = TextOnDark,

    surfaceVariant = GraphiteSurfaceVariant,
    onSurfaceVariant = OnSurfaceVariantDark,
    outline = OutlineDark,

    error = ErrorDark,
    onError = OnErrorDark,
    errorContainer = ErrorContainerDark,
    onErrorContainer = OnErrorContainerDark,
)

@Composable
fun KartolicaTheme(
    darkTheme: Boolean? = null,
    // Dynamic color is available on Android 12+
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    /*val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }

        darkTheme -> DarkColorScheme
        else -> LightColorScheme
    } */

    //val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    val themeMode by ThemeSettings.mode.collectAsState()
    val dark = darkTheme ?: when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> MaterialTheme.colorScheme
        dark -> DarkColors
        else -> LightColors
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content
    )
}