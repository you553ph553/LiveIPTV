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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.MaterialTheme as TvMaterialTheme
import androidx.tv.material3.Shapes as TvShapes
import androidx.tv.material3.Typography as TvTypography
import androidx.tv.material3.darkColorScheme as tvDarkColorScheme
import androidx.tv.material3.lightColorScheme as tvLightColorScheme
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

/**
 * Charcoal/anthracite Google TV color tokens for androidx.tv.material3 components.
 * Tuned for high contrast and zero glare at a 3-meter living-room viewing distance.
 */
@OptIn(ExperimentalTvMaterial3Api::class)
val GoogleTvDarkColorScheme = tvDarkColorScheme(
    primary = Color(0xFF8AB4F8),
    onPrimary = Color(0xFF0A0F18),
    primaryContainer = Color(0xFF1A2C4A),
    onPrimaryContainer = Color(0xFFE8F0FE),
    secondary = Color(0xFF93A5C6),
    onSecondary = Color(0xFF0D1117),
    secondaryContainer = Color(0xFF23262E),
    onSecondaryContainer = Color(0xFFF1F3F5),
    tertiary = Color(0xFF34D399),
    onTertiary = Color(0xFF052016),
    background = Color(0xFF0E0F12),
    onBackground = Color(0xFFF5F8FC),
    surface = Color(0xFF16181D),
    onSurface = Color(0xFFF5F8FC),
    surfaceVariant = Color(0xFF1F222A),
    onSurfaceVariant = Color(0xFFB4BCCB),
    border = Color(0xFF2F3440),
    borderVariant = Color(0x38FFFFFF),
    scrim = Color(0xCC06070A),
    error = Color(0xFFFB7185),
    onError = Color(0xFF1F060A),
    inverseSurface = Color(0xFFF8FAFC),
    inverseOnSurface = Color(0xFF0E0F12),
    inversePrimary = Color(0xFF1D5CD6)
)

@OptIn(ExperimentalTvMaterial3Api::class)
private val GoogleTvLightColorScheme = tvLightColorScheme(
    primary = LightPalette.broadcastBlue,
    onPrimary = LightPalette.onPrimaryAction,
    primaryContainer = LightPalette.broadcastBlueDeep,
    onPrimaryContainer = LightPalette.textPrimary,
    secondary = LightPalette.accentIndigo,
    onSecondary = Color.White,
    secondaryContainer = LightPalette.surfaceElevated,
    onSecondaryContainer = LightPalette.textPrimary,
    tertiary = LightPalette.liveEmerald,
    background = LightPalette.background,
    onBackground = LightPalette.textPrimary,
    surface = LightPalette.surface,
    onSurface = LightPalette.textPrimary,
    surfaceVariant = LightPalette.surfaceVariant,
    onSurfaceVariant = LightPalette.textSecondary,
    border = LightPalette.outlineSubtle,
    error = LightPalette.recordingRed,
    onError = Color.White
)

private val LiveIptvShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(16.dp)
)

@OptIn(ExperimentalTvMaterial3Api::class)
private val GoogleTvShapes = TvShapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(16.dp)
)

@OptIn(ExperimentalTvMaterial3Api::class)
private val GoogleTvTypography = TvTypography(
    displaySmall = AppTypography.displaySmall,
    headlineLarge = AppTypography.headlineLarge,
    headlineMedium = AppTypography.headlineMedium,
    headlineSmall = AppTypography.headlineSmall,
    titleLarge = AppTypography.titleLarge,
    titleMedium = AppTypography.titleMedium,
    titleSmall = AppTypography.titleSmall,
    bodyLarge = AppTypography.bodyLarge,
    bodyMedium = AppTypography.bodyMedium,
    bodySmall = AppTypography.bodySmall,
    labelLarge = AppTypography.labelLarge,
    labelMedium = AppTypography.labelMedium,
    labelSmall = AppTypography.labelSmall
)

@OptIn(ExperimentalTvMaterial3Api::class)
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
    val tvColorScheme = if (useDark) GoogleTvDarkColorScheme else GoogleTvLightColorScheme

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
        TvMaterialTheme(
            colorScheme = tvColorScheme,
            typography = GoogleTvTypography,
            shapes = GoogleTvShapes
        ) {
            MaterialTheme(
                colorScheme = colorScheme,
                typography = AppTypography,
                shapes = LiveIptvShapes,
                content = content
            )
        }
    }
}
