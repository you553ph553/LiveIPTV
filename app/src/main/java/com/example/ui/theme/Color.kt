package com.example.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

@Immutable
data class LiveIptvPalette(
    val isDark: Boolean,
    val background: Color,
    val backgroundTop: Color,
    val surface: Color,
    val surfaceVariant: Color,
    val surfaceElevated: Color,
    val broadcastBlue: Color,
    val broadcastBlueDeep: Color,
    val accentIndigo: Color,
    val favoriteGold: Color,
    val recordingRed: Color,
    val liveEmerald: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val outlineSubtle: Color,
    val focusBorder: Color,
    val onFocusPill: Color,
    val onPrimaryAction: Color,
    val thumbBg: Color,
    val thumbIconTint: Color,
    val stageIdleTop: Color,
    val stageIdleBottom: Color,
    val stageFocusedCenter: Color,
    val stageFocusedEdge: Color,
    val heroStart: Color,
    val heroEnd: Color,
    val heroGlow: Color,
    val railTop: Color,
    val railBottom: Color,
    val glassBorder: Color,
    val badgeScrim: Color,
    val scrimOverlay: Color,
    val panelInset: Color,
    val errorContainer: Color,
    val errorBorder: Color,
    val warningContainer: Color,
    val warningText: Color,
    val successContainer: Color,
    val successBorder: Color
)

val DarkPalette = LiveIptvPalette(
    isDark = true,
    background = Color(0xFF04060A),
    backgroundTop = Color(0xFF0C1425),
    surface = Color(0xFF0F1625),
    surfaceVariant = Color(0xFF162035),
    surfaceElevated = Color(0xFF1E2B46),
    broadcastBlue = Color(0xFF60AEFF),
    broadcastBlueDeep = Color(0xFF162C4D),
    accentIndigo = Color(0xFF8191FF),
    favoriteGold = Color(0xFFFBBF24),
    recordingRed = Color(0xFFFB7185),
    liveEmerald = Color(0xFF34D399),
    textPrimary = Color(0xFFF5F8FC),
    textSecondary = Color(0xFF97A6BF),
    outlineSubtle = Color(0xFF26334E),
    focusBorder = Color(0xFFFFFFFF),
    onFocusPill = Color(0xFF070A10),
    onPrimaryAction = Color(0xFF060B14),
    thumbBg = Color(0xFF0A0F1A),
    thumbIconTint = Color(0xFF5D6B85),
    stageIdleTop = Color(0xFF141D30),
    stageIdleBottom = Color(0xFF0A0F1A),
    stageFocusedCenter = Color(0xFF213860),
    stageFocusedEdge = Color(0xFF0A101C),
    heroStart = Color(0xFF0A1324),
    heroEnd = Color(0xFF132240),
    heroGlow = Color(0xFF3A82F6),
    railTop = Color(0xFF161F33),
    railBottom = Color(0xFF090E18),
    glassBorder = Color(0x33FFFFFF),
    badgeScrim = Color(0xCC06090F),
    scrimOverlay = Color(0xC204060A),
    panelInset = Color(0xFF0B101A),
    errorContainer = Color(0x26FB7185),
    errorBorder = Color(0x66FB7185),
    warningContainer = Color(0x24F59E0B),
    warningText = Color(0xFFFBBF24),
    successContainer = Color(0x2434D399),
    successBorder = Color(0x5934D399)
)

val LightPalette = LiveIptvPalette(
    isDark = false,
    background = Color(0xFFF4F7FC),
    backgroundTop = Color(0xFFE6EEF9),
    surface = Color(0xFFFFFFFF),
    surfaceVariant = Color(0xFFECF2FA),
    surfaceElevated = Color(0xFFDDE8F8),
    broadcastBlue = Color(0xFF1D5CD6),
    broadcastBlueDeep = Color(0xFFD5E4FA),
    accentIndigo = Color(0xFF4F46E5),
    favoriteGold = Color(0xFFB45309),
    recordingRed = Color(0xFFC81E1E),
    liveEmerald = Color(0xFF15803D),
    textPrimary = Color(0xFF0B1324),
    textSecondary = Color(0xFF475569),
    outlineSubtle = Color(0xFFD4DEEE),
    focusBorder = Color(0xFF1D5CD6),
    onFocusPill = Color.White,
    onPrimaryAction = Color.White,
    thumbBg = Color(0xFF131C2D),
    thumbIconTint = Color(0xFF94A3B8),
    stageIdleTop = Color(0xFF1C263B),
    stageIdleBottom = Color(0xFF0F1624),
    stageFocusedCenter = Color(0xFF1E3E72),
    stageFocusedEdge = Color(0xFF0F172A),
    heroStart = Color(0xFF0F1E3A),
    heroEnd = Color(0xFF1A3461),
    heroGlow = Color(0xFF3B82F6),
    railTop = Color(0xFFFFFFFF),
    railBottom = Color(0xFFF1F5FC),
    glassBorder = Color(0xCCE2E8F0),
    badgeScrim = Color(0xD60B1324),
    scrimOverlay = Color(0x8A0F172A),
    panelInset = Color(0xFFF1F5F9),
    errorContainer = Color(0xFFFEF2F2),
    errorBorder = Color(0xFFFECACA),
    warningContainer = Color(0xFFFFFBEB),
    warningText = Color(0xFFB45309),
    successContainer = Color(0xFFF0FDF4),
    successBorder = Color(0xFFBBF7D0)
)

val LocalAppColors = staticCompositionLocalOf { DarkPalette }

val CinemaBackground: Color
    @Composable @ReadOnlyComposable get() = LocalAppColors.current.background

val CinemaBackgroundTop: Color
    @Composable @ReadOnlyComposable get() = LocalAppColors.current.backgroundTop

val CinemaSurface: Color
    @Composable @ReadOnlyComposable get() = LocalAppColors.current.surface

val CinemaSurfaceVariant: Color
    @Composable @ReadOnlyComposable get() = LocalAppColors.current.surfaceVariant

val CinemaSurfaceElevated: Color
    @Composable @ReadOnlyComposable get() = LocalAppColors.current.surfaceElevated

val BroadcastBlue: Color
    @Composable @ReadOnlyComposable get() = LocalAppColors.current.broadcastBlue

val BroadcastBlueDeep: Color
    @Composable @ReadOnlyComposable get() = LocalAppColors.current.broadcastBlueDeep

val BroadcastCyan: Color
    @Composable @ReadOnlyComposable get() = LocalAppColors.current.broadcastBlue

val FavoriteGold: Color
    @Composable @ReadOnlyComposable get() = LocalAppColors.current.favoriteGold

val RecordingRed: Color
    @Composable @ReadOnlyComposable get() = LocalAppColors.current.recordingRed

val LiveEmerald: Color
    @Composable @ReadOnlyComposable get() = LocalAppColors.current.liveEmerald

val AlertRed: Color
    @Composable @ReadOnlyComposable get() = LocalAppColors.current.recordingRed

val TextPrimary: Color
    @Composable @ReadOnlyComposable get() = LocalAppColors.current.textPrimary

val TextSecondary: Color
    @Composable @ReadOnlyComposable get() = LocalAppColors.current.textSecondary

val OutlineSubtle: Color
    @Composable @ReadOnlyComposable get() = LocalAppColors.current.outlineSubtle

val FocusBorderColor: Color
    @Composable @ReadOnlyComposable get() = LocalAppColors.current.focusBorder

val OnFocusPillColor: Color
    @Composable @ReadOnlyComposable get() = LocalAppColors.current.onFocusPill

val OnPrimaryActionColor: Color
    @Composable @ReadOnlyComposable get() = LocalAppColors.current.onPrimaryAction
