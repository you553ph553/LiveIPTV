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
    background = Color(0xFF07090D),
    backgroundTop = Color(0xFF111726),
    surface = Color(0xFF131722),
    surfaceVariant = Color(0xFF1E2433),
    surfaceElevated = Color(0xFF23304C),
    broadcastBlue = Color(0xFF60A5FA),
    broadcastBlueDeep = Color(0xFF1D3557),
    favoriteGold = Color(0xFFFFD93D),
    recordingRed = Color(0xFFFF6B6B),
    liveEmerald = Color(0xFF5CE07D),
    textPrimary = Color(0xFFF1F3F5),
    textSecondary = Color(0xFF9AA4B8),
    outlineSubtle = Color(0xFF232B3D),
    focusBorder = Color.White,
    onFocusPill = Color(0xFF07090D),
    onPrimaryAction = Color(0xFF07090D),
    thumbBg = Color(0xFF0E1014),
    thumbIconTint = Color(0xFF5F6B80),
    stageIdleTop = Color(0xFF121826),
    stageIdleBottom = Color(0xFF0A0D14),
    stageFocusedCenter = Color(0xFF203456),
    stageFocusedEdge = Color(0xFF0A0E16),
    heroStart = Color(0xFF1D3557),
    heroEnd = Color(0xFF131722),
    scrimOverlay = Color(0xB305070A),
    panelInset = Color(0xFF0E131B),
    errorContainer = Color(0x26FF5252),
    errorBorder = Color(0x66FF5252),
    warningContainer = Color(0x24F59E0B),
    warningText = Color(0xFFFBBF24),
    successContainer = Color(0x2434D399),
    successBorder = Color(0x5534D399)
)

val LightPalette = LiveIptvPalette(
    isDark = false,
    background = Color(0xFFF3F6FB),
    backgroundTop = Color(0xFFE6EDF8),
    surface = Color(0xFFFFFFFF),
    surfaceVariant = Color(0xFFEBF0F8),
    surfaceElevated = Color(0xFFDCE7F7),
    broadcastBlue = Color(0xFF1A64CC),
    broadcastBlueDeep = Color(0xFFD2E2F9),
    favoriteGold = Color(0xFFB45309),
    recordingRed = Color(0xFFC81E1E),
    liveEmerald = Color(0xFF15803D),
    textPrimary = Color(0xFF0F172A),
    textSecondary = Color(0xFF475569),
    outlineSubtle = Color(0xFFCBD5E1),
    focusBorder = Color(0xFF1A64CC),
    onFocusPill = Color.White,
    onPrimaryAction = Color.White,
    thumbBg = Color(0xFF161D29),
    thumbIconTint = Color(0xFF94A3B8),
    stageIdleTop = Color(0xFF1A2232),
    stageIdleBottom = Color(0xFF101520),
    stageFocusedCenter = Color(0xFF1E3A64),
    stageFocusedEdge = Color(0xFF0F172A),
    heroStart = Color(0xFFD6E6FA),
    heroEnd = Color(0xFFFFFFFF),
    scrimOverlay = Color(0x990F172A),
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
