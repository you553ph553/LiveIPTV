package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val LiveIptvColorScheme = darkColorScheme(
    primary = BroadcastBlue,
    onPrimary = TextPrimary,
    primaryContainer = BroadcastBluePressed,
    onPrimaryContainer = TextPrimary,
    secondary = BroadcastCyan,
    onSecondary = CinemaBackground,
    secondaryContainer = CinemaSurfaceElevated,
    onSecondaryContainer = TextPrimary,
    tertiary = LiveEmerald,
    background = CinemaBackground,
    onBackground = TextPrimary,
    surface = CinemaSurface,
    onSurface = TextPrimary,
    surfaceVariant = CinemaSurfaceVariant,
    onSurfaceVariant = TextSecondary,
    outline = OutlineSubtle,
    error = AlertRed,
    onError = TextPrimary
)

private val LiveIptvShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp)
)

@Composable
fun LiveIptvTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = LiveIptvColorScheme,
        typography = AppTypography,
        shapes = LiveIptvShapes,
        content = content
    )
}
