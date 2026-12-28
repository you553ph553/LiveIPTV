package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.example.R
import com.example.ui.theme.LocalAppColors
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class TopTab {
    HOME,
    CHANNELS,
    FAVORITES,
    RECORDINGS,
    SETTINGS,
    NONE
}

private val RailShape = RoundedCornerShape(34.dp)
private val RailItemShape = RoundedCornerShape(999.dp)

// Matches PlayerScreen remote button colors 1:1
private val RailRemoteRed = Color(0xFFFF6B6B)
private val RailRemoteGreen = Color(0xFF5CE07D)
private val RailRemoteYellow = Color(0xFFFFD93D)
private val RailRemoteBlue = Color(0xFF60A5FA)
private val RailRemoteWhite = Color.White
private val RailOnBrightInk = Color(0xFF0B0F17)

/**
 * Floating Google TV 2027 glass capsule navigation shell:
 * - Collapsed by default into an iconic vertically-centered floating pill rail.
 * - Glides open with spring physics on D-pad focus or mouse hover to reveal labels,
 *   brand identity, and live clock over a soft atmospheric scrim with zero content reflow.
 */
@Composable
fun TvSideNavScaffold(
    activeTab: TopTab,
    onNavigateHome: () -> Unit,
    onNavigateChannels: () -> Unit = {},
    onNavigateFavorites: () -> Unit,
    onNavigateRecordings: () -> Unit,
    onNavigateSettings: () -> Unit,
    updateBadgeTag: String? = null,
    onClickUpdateBadge: () -> Unit = onNavigateSettings,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val palette = LocalAppColors.current
    val railHoverSource = remember { MutableInteractionSource() }
    val isRailHovered by railHoverSource.collectIsHoveredAsState()
    var railOpenedByFocus by remember { mutableStateOf(false) }
    var allowFocusExpand by remember { mutableStateOf(false) }

    LaunchedEffect(activeTab) {
        allowFocusExpand = false
        railOpenedByFocus = false
        delay(500L)
        allowFocusExpand = true
    }

    val isExpanded = isRailHovered || railOpenedByFocus

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val isCompact = maxWidth < 540.dp
        val isTightHeight = maxHeight < 500.dp
        val railStartOffset: Dp = 10.dp
        val collapsedWidth: Dp = if (isCompact) 62.dp else 70.dp
        val expandedWidth: Dp = if (isCompact) 228.dp else 256.dp
        val railGutter: Dp = if (isCompact) 14.dp else 18.dp
        val contentStartPadding: Dp = railStartOffset + collapsedWidth + railGutter

        val railWidth by animateDpAsState(
            targetValue = if (isExpanded) expandedWidth else collapsedWidth,
            animationSpec = spring(
                dampingRatio = 0.82f,
                stiffness = Spring.StiffnessMediumLow
            ),
            label = "tv_rail_width"
        )
        val scrimAlpha by animateFloatAsState(
            targetValue = if (isExpanded) (if (palette.isDark) 0.66f else 0.30f) else 0f,
            animationSpec = tween(durationMillis = 240),
            label = "tv_rail_scrim"
        )

        // Main screen content stays pinned (no reflow jitter when rail expands).
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = contentStartPadding),
            contentAlignment = Alignment.TopCenter,
            content = content
        )

        // Cinematic atmospheric edge scrim behind expanded floating capsule.
        if (scrimAlpha > 0.01f) {
            val scrimBase = palette.scrimOverlay.copy(alpha = 1f)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .zIndex(5f)
                    .background(
                        Brush.horizontalGradient(
                            0.0f to scrimBase.copy(alpha = scrimAlpha),
                            0.32f to scrimBase.copy(alpha = scrimAlpha * 0.45f),
                            0.70f to Color.Transparent,
                            1.0f to Color.Transparent
                        )
                    )
            )
        }

        TvFloatingRail(
            activeTab = activeTab,
            isExpanded = isExpanded,
            railWidth = railWidth,
            isCompact = isCompact,
            isTightHeight = isTightHeight,
            updateBadgeTag = updateBadgeTag,
            onNavigateHome = onNavigateHome,
            onNavigateChannels = onNavigateChannels,
            onNavigateFavorites = onNavigateFavorites,
            onNavigateRecordings = onNavigateRecordings,
            onNavigateSettings = onNavigateSettings,
            onClickUpdateBadge = onClickUpdateBadge,
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(start = railStartOffset, top = 12.dp, bottom = 12.dp)
                .zIndex(10f)
                .hoverable(railHoverSource)
                .onFocusChanged { focusState ->
                    railOpenedByFocus = if (focusState.hasFocus) {
                        allowFocusExpand
                    } else {
                        false
                    }
                }
        )
    }
}

@Composable
private fun TvFloatingRail(
    activeTab: TopTab,
    isExpanded: Boolean,
    railWidth: Dp,
    isCompact: Boolean,
    isTightHeight: Boolean,
    updateBadgeTag: String?,
    onNavigateHome: () -> Unit,
    onNavigateChannels: () -> Unit,
    onNavigateFavorites: () -> Unit,
    onNavigateRecordings: () -> Unit,
    onNavigateSettings: () -> Unit,
    onClickUpdateBadge: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalAppColors.current
    val timeFormatter = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }
    val dateFormatter = remember { SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()) }
    var clockText by remember { mutableStateOf(timeFormatter.format(Date())) }
    var dateText by remember { mutableStateOf(dateFormatter.format(Date())) }
    LaunchedEffect(timeFormatter, dateFormatter) {
        while (true) {
            val now = Date()
            clockText = timeFormatter.format(now)
            dateText = dateFormatter.format(now)
            delay(30_000L)
        }
    }

    val railBrush = remember(palette.railTop, palette.railBottom, palette.isDark, isExpanded) {
        val topAlpha = if (palette.isDark) {
            if (isExpanded) 0.94f else 0.78f
        } else {
            if (isExpanded) 0.97f else 0.90f
        }
        val midAlpha = if (palette.isDark) {
            if (isExpanded) 0.92f else 0.74f
        } else {
            if (isExpanded) 0.96f else 0.88f
        }
        val bottomAlpha = if (palette.isDark) {
            if (isExpanded) 0.96f else 0.86f
        } else {
            if (isExpanded) 0.98f else 0.93f
        }
        Brush.verticalGradient(
            0.0f to palette.railTop.copy(alpha = topAlpha),
            0.48f to palette.surface.copy(alpha = midAlpha),
            1.0f to palette.railBottom.copy(alpha = bottomAlpha)
        )
    }

    val borderBrush = remember(palette.isDark, isExpanded, palette.broadcastBlue, palette.glassBorder, palette.outlineSubtle) {
        if (isExpanded) {
            Brush.verticalGradient(
                colors = listOf(
                    Color.White.copy(alpha = if (palette.isDark) 0.44f else 0.80f),
                    palette.broadcastBlue.copy(alpha = if (palette.isDark) 0.42f else 0.35f),
                    palette.outlineSubtle.copy(alpha = 0.55f),
                    Color.White.copy(alpha = if (palette.isDark) 0.16f else 0.30f)
                )
            )
        } else {
            Brush.verticalGradient(
                colors = listOf(
                    palette.glassBorder,
                    palette.outlineSubtle.copy(alpha = if (palette.isDark) 0.42f else 0.70f),
                    palette.glassBorder.copy(alpha = if (palette.isDark) 0.14f else 0.45f)
                )
            )
        }
    }

    val itemGap = if (isTightHeight) 4.dp else 8.dp
    val railVerticalPad = if (isTightHeight) 10.dp else 16.dp
    val railHorizontalPad = if (isCompact) 7.dp else 10.dp

    Box(
        modifier = modifier
            .width(railWidth)
            .shadow(
                elevation = if (isExpanded) 32.dp else 16.dp,
                shape = RailShape,
                ambientColor = if (palette.isDark) Color.Black else palette.broadcastBlue.copy(alpha = 0.18f),
                spotColor = if (palette.isDark) Color.Black else palette.broadcastBlue.copy(alpha = 0.24f)
            )
            .clip(RailShape)
            .background(railBrush)
            .border(width = 1.dp, brush = borderBrush, shape = RailShape)
    ) {
        // Subtle luminous top refraction sheen
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp)
                .align(Alignment.TopCenter)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.White.copy(alpha = if (palette.isDark) 0.10f else 0.55f),
                            Color.Transparent
                        )
                    )
                )
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = railHorizontalPad, vertical = railVerticalPad)
                .focusGroup(),
            horizontalAlignment = Alignment.Start
        ) {
            // Brand emblem inside subtle halo
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        start = if (isCompact) 5.dp else 6.dp,
                        end = 4.dp,
                        bottom = if (isTightHeight) 8.dp else 14.dp
                    )
            ) {
                Box(modifier = Modifier.size(if (isTightHeight) 34.dp else 38.dp)) {
                    Surface(
                        shape = CircleShape,
                        color = Color.White,
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.65f)),
                        shadowElevation = 4.dp,
                        modifier = Modifier.fillMaxSize()
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.ic_launcher_artwork),
                            contentDescription = stringResource(R.string.app_name),
                            modifier = Modifier.padding(4.dp)
                        )
                    }
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .size(11.dp)
                            .background(palette.railTop, CircleShape)
                            .padding(2.dp)
                            .background(palette.liveEmerald, CircleShape)
                    )
                }

                AnimatedVisibility(
                    visible = isExpanded,
                    enter = fadeIn(tween(180)) + expandHorizontally(tween(210)),
                    exit = fadeOut(tween(110)) + shrinkHorizontally(tween(150))
                ) {
                    Column(
                        modifier = Modifier.padding(start = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(1.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = palette.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${stringResource(R.string.live_badge)} • TV",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.9.sp,
                            color = palette.liveEmerald,
                            maxLines = 1
                        )
                    }
                }
            }

            // Hairline translucent separator
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp)
                    .height(1.dp)
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(
                                Color.Transparent,
                                palette.glassBorder.copy(alpha = if (palette.isDark) 0.28f else 0.7f),
                                Color.Transparent
                            )
                        )
                    )
            )

            Spacer(modifier = Modifier.height(if (isTightHeight) 8.dp else 14.dp))

            Column(
                verticalArrangement = Arrangement.spacedBy(itemGap),
                horizontalAlignment = Alignment.Start,
                modifier = Modifier.fillMaxWidth()
            ) {
                TvRailItem(
                    label = stringResource(R.string.nav_home),
                    icon = Icons.Rounded.Home,
                    selected = activeTab == TopTab.HOME,
                    expanded = isExpanded,
                    isCompact = isCompact,
                    activeAccent = RailRemoteGreen,
                    testTag = "nav_home",
                    onClick = onNavigateHome
                )
                TvRailItem(
                    label = stringResource(R.string.nav_channels),
                    icon = if (activeTab == TopTab.CHANNELS) AppIcons.LiveTv else AppIcons.Tv,
                    selected = activeTab == TopTab.CHANNELS,
                    expanded = isExpanded,
                    isCompact = isCompact,
                    activeAccent = RailRemoteBlue,
                    testTag = "nav_channels",
                    onClick = onNavigateChannels
                )
                TvRailItem(
                    label = stringResource(R.string.nav_favorites),
                    icon = if (activeTab == TopTab.FAVORITES) Icons.Rounded.Star else AppIcons.StarOutline,
                    selected = activeTab == TopTab.FAVORITES,
                    expanded = isExpanded,
                    isCompact = isCompact,
                    activeAccent = RailRemoteYellow,
                    testTag = "nav_favorites",
                    onClick = onNavigateFavorites
                )
                TvRailItem(
                    label = stringResource(R.string.nav_recordings),
                    icon = AppIcons.FiberManualRecord,
                    selected = activeTab == TopTab.RECORDINGS,
                    expanded = isExpanded,
                    isCompact = isCompact,
                    activeAccent = RailRemoteRed,
                    testTag = "nav_recordings",
                    onClick = onNavigateRecordings
                )
                TvRailItem(
                    label = stringResource(R.string.nav_settings),
                    icon = Icons.Rounded.Settings,
                    selected = activeTab == TopTab.SETTINGS,
                    expanded = isExpanded,
                    isCompact = isCompact,
                    activeAccent = RailRemoteWhite,
                    showBadgeDot = !updateBadgeTag.isNullOrBlank() && !isExpanded,
                    badgeDotColor = RailRemoteGreen,
                    testTag = "nav_settings",
                    onClick = onNavigateSettings
                )
            }

            if (!updateBadgeTag.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(if (isTightHeight) 6.dp else 10.dp))
                TvRailItem(
                    label = "Maj $updateBadgeTag",
                    icon = AppIcons.SystemUpdate,
                    selected = false,
                    expanded = isExpanded,
                    isCompact = isCompact,
                    activeAccent = RailRemoteGreen,
                    showBadgeDot = !isExpanded,
                    badgeDotColor = RailRemoteGreen,
                    testTag = "nav_update_badge",
                    onClick = onClickUpdateBadge
                )
            }

            Spacer(modifier = Modifier.height(if (isTightHeight) 8.dp else 14.dp))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp)
                    .height(1.dp)
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(
                                Color.Transparent,
                                palette.glassBorder.copy(alpha = if (palette.isDark) 0.24f else 0.65f),
                                Color.Transparent
                            )
                        )
                    )
            )

            Spacer(modifier = Modifier.height(if (isTightHeight) 8.dp else 12.dp))

            // Frosted pill clock chip
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = if (palette.isDark) Color.White.copy(alpha = 0.06f) else palette.surfaceVariant.copy(alpha = 0.85f),
                border = BorderStroke(1.dp, palette.glassBorder.copy(alpha = if (palette.isDark) 0.14f else 0.45f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = if (isExpanded) 4.dp else 0.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = if (isExpanded) Arrangement.SpaceBetween else Arrangement.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = if (isExpanded) 14.dp else 4.dp, vertical = 7.dp)
                ) {
                    Text(
                        text = clockText,
                        style = if (isExpanded) MaterialTheme.typography.titleSmall else MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = palette.textPrimary,
                        maxLines = 1,
                        modifier = Modifier.testTag("topbar_clock")
                    )
                    AnimatedVisibility(
                        visible = isExpanded,
                        enter = fadeIn(tween(180)) + expandHorizontally(tween(180)),
                        exit = fadeOut(tween(100)) + shrinkHorizontally(tween(140))
                    ) {
                        Text(
                            text = dateText,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Medium,
                            color = palette.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag("topbar_date")
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TvRailItem(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    expanded: Boolean,
    isCompact: Boolean,
    testTag: String,
    activeAccent: Color? = null,
    showBadgeDot: Boolean = false,
    badgeDotColor: Color? = null,
    onClick: () -> Unit
) {
    val palette = LocalAppColors.current
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()
    var isFocused by remember { mutableStateOf(false) }

    val highlighted = isFocused || isHovered
    val accent = activeAccent ?: palette.broadcastBlue

    val scale by animateFloatAsState(
        targetValue = if (highlighted) 1.045f else 1f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMedium),
        label = "rail_item_scale"
    )

    val containerColor = when {
        highlighted -> accent
        selected -> if (accent == RailRemoteWhite && !palette.isDark) {
            Color(0xFF1F2937).copy(alpha = 0.12f)
        } else {
            accent.copy(alpha = if (palette.isDark) 0.22f else 0.18f)
        }
        else -> Color.Transparent
    }
    val selectedReadableAccent = if (accent == RailRemoteWhite && !palette.isDark) {
        palette.textPrimary
    } else if (accent == RailRemoteYellow && !palette.isDark) {
        Color(0xFFB45309)
    } else {
        accent
    }
    val contentColor = when {
        highlighted -> RailOnBrightInk
        selected -> if (palette.isDark) Color.White else selectedReadableAccent
        else -> palette.textSecondary
    }
    val iconColor = when {
        highlighted -> RailOnBrightInk
        selected -> selectedReadableAccent
        else -> palette.textSecondary
    }
    val border = when {
        isFocused -> BorderStroke(
            width = 1.5.dp,
            color = if (accent == RailRemoteWhite && !palette.isDark) Color(0xFF334155) else Color.White
        )
        selected -> BorderStroke(
            width = 1.dp,
            color = selectedReadableAccent.copy(alpha = if (palette.isDark) 0.52f else 0.38f)
        )
        else -> null
    }

    Surface(
        shape = RailItemShape,
        color = containerColor,
        border = border,
        shadowElevation = if (highlighted) 12.dp else 0.dp,
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(RailItemShape)
            .hoverable(interactionSource)
            .onFocusChanged { isFocused = it.isFocused }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Tab,
                onClick = onClick
            )
            .semantics {
                contentDescription = label
            }
            .testTag(testTag)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
            contentAlignment = if (expanded) Alignment.CenterStart else Alignment.Center
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = if (expanded) Arrangement.Start else Arrangement.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = if (expanded) 13.dp else if (isCompact) 8.dp else 12.dp)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.size(24.dp)
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = iconColor,
                        modifier = Modifier.size(22.dp)
                    )
                    if (showBadgeDot && badgeDotColor != null) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .size(8.dp)
                                .background(palette.railTop, CircleShape)
                                .padding(1.5.dp)
                                .background(badgeDotColor, CircleShape)
                        )
                    }
                }

                AnimatedVisibility(
                    visible = expanded,
                    enter = fadeIn(tween(170)) + expandHorizontally(tween(190)),
                    exit = fadeOut(tween(100)) + shrinkHorizontally(tween(150))
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 13.dp)
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = if (selected || highlighted) FontWeight.Bold else FontWeight.Medium,
                            color = contentColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        if (selected) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .background(if (highlighted) RailOnBrightInk else selectedReadableAccent, CircleShape)
                            )
                        }
                    }
                }
            }
        }
    }
}
