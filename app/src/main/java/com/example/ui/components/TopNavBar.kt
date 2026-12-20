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

private val RailShape = RoundedCornerShape(28.dp)
private val RailItemShape = RoundedCornerShape(16.dp)

/**
 * Floating 2027-inspired Android TV glass navigation shell:
 * - Collapsed by default into an iconic vertical glass rail.
 * - Glides open with spring physics on D-pad focus or mouse hover to reveal labels,
 *   brand identity, and clock over a soft gradient scrim with zero content reflow.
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
        val collapsedWidth: Dp = if (isCompact) 62.dp else 72.dp
        val expandedWidth: Dp = if (isCompact) 216.dp else 242.dp
        val contentStartPadding: Dp = collapsedWidth + 16.dp

        val railWidth by animateDpAsState(
            targetValue = if (isExpanded) expandedWidth else collapsedWidth,
            animationSpec = spring(
                dampingRatio = 0.84f,
                stiffness = Spring.StiffnessMediumLow
            ),
            label = "tv_rail_width"
        )
        val scrimAlpha by animateFloatAsState(
            targetValue = if (isExpanded) (if (palette.isDark) 0.62f else 0.30f) else 0f,
            animationSpec = tween(durationMillis = 220),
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

        // Cinematic edge scrim behind expanded rail.
        if (scrimAlpha > 0.01f) {
            val scrimBase = palette.scrimOverlay.copy(alpha = 1f)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .zIndex(5f)
                    .background(
                        Brush.horizontalGradient(
                            0.0f to scrimBase.copy(alpha = scrimAlpha),
                            0.34f to scrimBase.copy(alpha = scrimAlpha * 0.42f),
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
            updateBadgeTag = updateBadgeTag,
            onNavigateHome = onNavigateHome,
            onNavigateChannels = onNavigateChannels,
            onNavigateFavorites = onNavigateFavorites,
            onNavigateRecordings = onNavigateRecordings,
            onNavigateSettings = onNavigateSettings,
            onClickUpdateBadge = onClickUpdateBadge,
            modifier = Modifier
                .align(Alignment.CenterStart)
                .fillMaxHeight()
                .padding(start = 10.dp, top = 12.dp, bottom = 12.dp)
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
    var clockText by remember { mutableStateOf(timeFormatter.format(Date())) }
    LaunchedEffect(timeFormatter) {
        while (true) {
            clockText = timeFormatter.format(Date())
            delay(30_000L)
        }
    }

    val railBrush = remember(palette.railTop, palette.railBottom, palette.isDark, isExpanded) {
        val topAlpha = if (palette.isDark) {
            if (isExpanded) 0.96f else 0.88f
        } else {
            if (isExpanded) 0.98f else 0.92f
        }
        val bottomAlpha = if (palette.isDark) {
            if (isExpanded) 0.98f else 0.92f
        } else {
            if (isExpanded) 0.98f else 0.94f
        }
        Brush.verticalGradient(
            colors = listOf(
                palette.railTop.copy(alpha = topAlpha),
                palette.railBottom.copy(alpha = bottomAlpha)
            )
        )
    }

    val borderBrush = remember(palette.isDark, isExpanded, palette.broadcastBlue, palette.glassBorder, palette.outlineSubtle) {
        if (isExpanded) {
            Brush.verticalGradient(
                colors = listOf(
                    palette.broadcastBlue.copy(alpha = if (palette.isDark) 0.58f else 0.45f),
                    palette.outlineSubtle.copy(alpha = 0.72f),
                    palette.broadcastBlue.copy(alpha = if (palette.isDark) 0.28f else 0.22f)
                )
            )
        } else {
            Brush.verticalGradient(
                colors = listOf(
                    palette.glassBorder,
                    palette.outlineSubtle.copy(alpha = if (palette.isDark) 0.52f else 0.78f)
                )
            )
        }
    }

    Box(
        modifier = modifier
            .width(railWidth)
            .shadow(
                elevation = if (isExpanded) 28.dp else 12.dp,
                shape = RailShape,
                ambientColor = if (palette.isDark) Color.Black else palette.broadcastBlue.copy(alpha = 0.16f),
                spotColor = if (palette.isDark) Color.Black else palette.broadcastBlue.copy(alpha = 0.20f)
            )
            .clip(RailShape)
            .background(railBrush)
            .border(width = 1.dp, brush = borderBrush, shape = RailShape)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = if (isCompact) 6.dp else 10.dp, vertical = 16.dp)
                .focusGroup(),
            horizontalAlignment = Alignment.Start
        ) {
            // Brand emblem
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = if (isCompact) 5.dp else 6.dp, end = 6.dp, bottom = 12.dp)
            ) {
                Box(modifier = Modifier.size(38.dp)) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color.White,
                        border = BorderStroke(1.dp, palette.outlineSubtle.copy(alpha = 0.5f)),
                        shadowElevation = 2.dp,
                        modifier = Modifier.fillMaxSize()
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.ic_launcher_artwork),
                            contentDescription = stringResource(R.string.app_name),
                            modifier = Modifier.padding(3.dp)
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
                    enter = fadeIn(tween(180)) + expandHorizontally(tween(200)),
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
                            text = "DIRECT • TV",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.8.sp,
                            color = palette.liveEmerald,
                            maxLines = 1
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp)
                    .height(1.dp)
                    .background(palette.outlineSubtle.copy(alpha = 0.52f))
            )

            Spacer(modifier = Modifier.weight(1f))

            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                horizontalAlignment = Alignment.Start,
                modifier = Modifier.fillMaxWidth()
            ) {
                TvRailItem(
                    label = stringResource(R.string.nav_home),
                    icon = Icons.Rounded.Home,
                    selected = activeTab == TopTab.HOME,
                    expanded = isExpanded,
                    testTag = "nav_home",
                    onClick = onNavigateHome
                )
                TvRailItem(
                    label = "Chaînes",
                    icon = if (activeTab == TopTab.CHANNELS) AppIcons.LiveTv else AppIcons.Tv,
                    selected = activeTab == TopTab.CHANNELS,
                    expanded = isExpanded,
                    testTag = "nav_channels",
                    onClick = onNavigateChannels
                )
                TvRailItem(
                    label = stringResource(R.string.nav_favorites),
                    icon = if (activeTab == TopTab.FAVORITES) Icons.Rounded.Star else AppIcons.StarOutline,
                    selected = activeTab == TopTab.FAVORITES,
                    expanded = isExpanded,
                    activeAccent = palette.favoriteGold,
                    testTag = "nav_favorites",
                    onClick = onNavigateFavorites
                )
                TvRailItem(
                    label = stringResource(R.string.nav_recordings),
                    icon = AppIcons.FiberManualRecord,
                    selected = activeTab == TopTab.RECORDINGS,
                    expanded = isExpanded,
                    activeAccent = palette.recordingRed,
                    testTag = "nav_recordings",
                    onClick = onNavigateRecordings
                )
                TvRailItem(
                    label = stringResource(R.string.nav_settings),
                    icon = Icons.Rounded.Settings,
                    selected = activeTab == TopTab.SETTINGS,
                    expanded = isExpanded,
                    showBadgeDot = !updateBadgeTag.isNullOrBlank() && !isExpanded,
                    badgeDotColor = palette.liveEmerald,
                    testTag = "nav_settings",
                    onClick = onNavigateSettings
                )
            }

            Spacer(modifier = Modifier.weight(1f))

            if (!updateBadgeTag.isNullOrBlank()) {
                TvRailItem(
                    label = "Maj $updateBadgeTag",
                    icon = AppIcons.SystemUpdate,
                    selected = false,
                    expanded = isExpanded,
                    activeAccent = palette.liveEmerald,
                    showBadgeDot = !isExpanded,
                    badgeDotColor = palette.liveEmerald,
                    testTag = "nav_update_badge",
                    onClick = onClickUpdateBadge
                )
                Spacer(modifier = Modifier.height(10.dp))
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp)
                    .height(1.dp)
                    .background(palette.outlineSubtle.copy(alpha = 0.45f))
            )

            Spacer(modifier = Modifier.height(12.dp))

            Box(
                contentAlignment = if (isExpanded) Alignment.CenterStart else Alignment.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = if (isExpanded) 10.dp else 0.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = clockText,
                        style = if (isExpanded) MaterialTheme.typography.titleMedium else MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.textPrimary,
                        maxLines = 1,
                        modifier = Modifier.testTag("topbar_clock")
                    )
                    AnimatedVisibility(
                        visible = isExpanded,
                        enter = fadeIn(tween(180)) + expandHorizontally(tween(180)),
                        exit = fadeOut(tween(100)) + shrinkHorizontally(tween(140))
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .background(palette.liveEmerald, CircleShape)
                            )
                            Text(
                                text = "En direct",
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.textSecondary,
                                maxLines = 1
                            )
                        }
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
        targetValue = if (highlighted) 1.04f else 1f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMedium),
        label = "rail_item_scale"
    )

    val containerColor = when {
        highlighted -> palette.focusBorder
        selected -> accent.copy(alpha = if (palette.isDark) 0.18f else 0.13f)
        else -> Color.Transparent
    }
    val contentColor = when {
        highlighted -> palette.onFocusPill
        selected -> accent
        else -> palette.textSecondary
    }
    val border = when {
        isFocused -> BorderStroke(1.5.dp, palette.focusBorder)
        selected -> BorderStroke(1.dp, accent.copy(alpha = if (palette.isDark) 0.36f else 0.30f))
        else -> null
    }

    Surface(
        shape = RailItemShape,
        color = containerColor,
        border = border,
        shadowElevation = if (highlighted) 8.dp else 0.dp,
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minWidth = 48.dp, minHeight = 50.dp)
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
                .height(50.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            if (selected && !highlighted) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .padding(start = 3.dp)
                        .width(3.5.dp)
                        .height(22.dp)
                        .clip(CircleShape)
                        .background(accent)
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 13.dp)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.size(24.dp)
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = contentColor,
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
                    Text(
                        text = label,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = if (selected || highlighted) FontWeight.Bold else FontWeight.Medium,
                        color = contentColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(start = 14.dp)
                    )
                }
            }
        }
    }
}
