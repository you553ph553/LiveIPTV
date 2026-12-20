package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.example.data.ThemeMode

private val DarkColorScheme = darkColorScheme(
    primary = DarkPalette.broadcastBlue,
    onPrimary = DarkPalette.onPrimaryAction,
    primaryContainer = DarkPalette.broadcastBlueDeep,
    onPrimaryContainer = DarkPalette.textPrimary,
    secondary = DarkPalette.broadcastBlue,
    onSecondary = DarkPalette.background,
    secondaryContainer = DarkPalette.surfaceElevated,
    onSecondaryContainer = DarkPalette.textPrimary,
    tertiary = DarkPalette.liveEmerald,
    background = DarkPalette.background,
    onBackground = DarkPalette.textPrimary,
    surface = DarkPalette.surface,
    onSurface = DarkPalette.textPrimary,
    surfaceVariant = DarkPalette.surfaceVariant,
    onSurfaceVariant = DarkPalette.textSecondary,
    outline = DarkPalette.outlineSubtle,
    error = DarkPalette.recordingRed,
    onError = DarkPalette.textPrimary
)

private val LightColorScheme = lightColorScheme(
    primary = LightPalette.broadcastBlue,
    onPrimary = LightPalette.onPrimaryAction,
    primaryContainer = LightPalette.broadcastBlueDeep,
    onPrimaryContainer = LightPalette.textPrimary,
    secondary = LightPalette.broadcastBlue,
    onSecondary = LightPalette.background,
    secondaryContainer = LightPalette.surfaceElevated,
    onSecondaryContainer = LightPalette.textPrimary,
    tertiary = LightPalette.liveEmerald,
    background = LightPalette.background,
    onBackground = LightPalette.textPrimary,
    surface = LightPalette.surface,
    onSurface = LightPalette.textPrimary,
    surfaceVariant = LightPalette.surfaceVariant,
    onSurfaceVariant = LightPalette.textSecondary,
    outline = LightPalette.outlineSubtle,
    error = LightPalette.recordingRed,
    onError = LightPalette.onPrimaryAction
)

private val LiveIptvShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp)
)

@Composable
fun LiveIptvTheme(
    themeMode: ThemeMode = ThemeMode.DARK,
    content: @Composable () -> Unit
) {
    val useDark = when (themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    val palette = if (useDark) DarkPalette else LightPalette
    val colorScheme = if (useDark) DarkColorScheme else LightColorScheme

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !useDark
            controller.isAppearanceLightNavigationBars = !useDark
        }
    }

    CompositionLocalProvider(LocalAppColors provides palette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = AppTypography,
            shapes = LiveIptvShapes,
            content = content
        )
    }
}
