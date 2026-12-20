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
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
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

private val RailShape = RoundedCornerShape(26.dp)
private val RailItemShape = RoundedCornerShape(16.dp)

/**
 * Floating 2027-inspired Android TV navigation shell:
 * - Collapsed by default into a sleek vertical glassmorphic icon rail.
 * - Smoothly glides open to reveal labels, brand mark, and clock whenever the user
 *   focuses any rail item (D-pad) or hovers over the rail (mouse/trackpad).
 * - Overlays content with a cinematic gradient scrim so screens never reflow or jump.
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
    var isRailFocused by remember { mutableStateOf(false) }

    val isExpanded = isRailFocused || isRailHovered

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val isCompact = maxWidth < 540.dp
        val collapsedWidth: Dp = if (isCompact) 62.dp else 72.dp
        val expandedWidth: Dp = if (isCompact) 214.dp else 238.dp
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
            targetValue = if (isExpanded) (if (palette.isDark) 0.58f else 0.28f) else 0f,
            animationSpec = tween(durationMillis = 220),
            label = "tv_rail_scrim"
        )

        // Main screen content stays anchored (zero layout reflow on rail expansion).
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = contentStartPadding),
            contentAlignment = Alignment.TopCenter,
            content = content
        )

        // Cinematic edge scrim behind expanded rail.
        if (scrimAlpha > 0.01f) {
            val scrimBase = if (palette.isDark) Color(0xFF04060A) else Color(0xFF0F172A)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .zIndex(5f)
                    .background(
                        Brush.horizontalGradient(
                            0.0f to scrimBase.copy(alpha = scrimAlpha),
                            0.36f to scrimBase.copy(alpha = scrimAlpha * 0.45f),
                            0.72f to Color.Transparent,
                            1.0f to Color.Transparent
                        )
                    )
            )
        }

        // Floating vertical glassmorphic navigation rail.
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
                    isRailFocused = focusState.hasFocus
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

    val railBrush = remember(palette.isDark, isExpanded, palette.surface, palette.surfaceElevated) {
        if (palette.isDark) {
            Brush.verticalGradient(
                colors = listOf(
                    Color(0xFF141B29).copy(alpha = if (isExpanded) 0.96f else 0.86f),
                    Color(0xFF0C111B).copy(alpha = if (isExpanded) 0.97f else 0.88f),
                    Color(0xFF0B0F18).copy(alpha = if (isExpanded) 0.98f else 0.90f)
                )
            )
        } else {
            Brush.verticalGradient(
                colors = listOf(
                    Color(0xFFFFFFFF).copy(alpha = if (isExpanded) 0.97f else 0.90f),
                    Color(0xFFF4F7FC).copy(alpha = if (isExpanded) 0.98f else 0.92f)
                )
            )
        }
    }
    val borderBrush = remember(palette.isDark, isExpanded, palette.broadcastBlue, palette.outlineSubtle) {
        if (isExpanded) {
            Brush.verticalGradient(
                colors = listOf(
                    palette.broadcastBlue.copy(alpha = if (palette.isDark) 0.50f else 0.40f),
                    palette.outlineSubtle.copy(alpha = 0.70f),
                    palette.broadcastBlue.copy(alpha = if (palette.isDark) 0.25f else 0.20f)
                )
            )
        } else {
            Brush.verticalGradient(
                colors = listOf(
                    (if (palette.isDark) Color.White else palette.outlineSubtle).copy(alpha = if (palette.isDark) 0.14f else 0.85f),
                    palette.outlineSubtle.copy(alpha = if (palette.isDark) 0.55f else 0.65f)
                )
            )
        }
    }

    Box(
        modifier = modifier
            .width(railWidth)
            .shadow(
                elevation = if (isExpanded) 24.dp else 10.dp,
                shape = RailShape,
                ambientColor = if (palette.isDark) Color.Black else palette.broadcastBlue.copy(alpha = 0.18f),
                spotColor = if (palette.isDark) Color.Black else palette.broadcastBlue.copy(alpha = 0.18f)
            )
            .clip(RailShape)
            .background(railBrush)
            .border(width = 1.dp, brush = borderBrush, shape = RailShape)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = if (isCompact) 6.dp else 10.dp, vertical = 14.dp)
                .focusGroup(),
            horizontalAlignment = Alignment.Start
        ) {
            // Brand emblem (compact icon when collapsed, expands to Live IPTV + live indicator)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = if (isCompact) 5.dp else 6.dp, end = 6.dp, top = 2.dp, bottom = 10.dp)
            ) {
                Box(modifier = Modifier.size(38.dp)) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color.White,
                        border = BorderStroke(1.dp, palette.outlineSubtle.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.ic_launcher_artwork),
                            contentDescription = stringResource(R.string.app_name),
                            modifier = Modifier.padding(3.dp)
                        )
                    }
                    // Tiny live pulse dot in bottom-right corner
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .size(10.dp)
                            .background(palette.surface, CircleShape)
                            .padding(1.5.dp)
                            .background(palette.liveEmerald, CircleShape)
                    )
                }

                AnimatedVisibility(
                    visible = isExpanded,
                    enter = fadeIn(tween(180)) + expandHorizontally(tween(200)),
                    exit = fadeOut(tween(120)) + shrinkHorizontally(tween(160))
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
                            text = "DIRECT TV",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = palette.liveEmerald,
                            maxLines = 1
                        )
                    }
                }
            }

            // Hairline divider under brand
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp)
                    .height(1.dp)
                    .background(palette.outlineSubtle.copy(alpha = 0.55f))
            )

            Spacer(modifier = Modifier.weight(1f))

            // Primary vertical navigation icons (expand labels on hover/focus)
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

            // Optional floating update pill when a newer GitHub release is detected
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

            // Hairline divider above clock
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp)
                    .height(1.dp)
                    .background(palette.outlineSubtle.copy(alpha = 0.45f))
            )

            Spacer(modifier = Modifier.height(10.dp))

            // Minimalist TV clock anchored at the bottom of the rail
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
        targetValue = if (highlighted) 1.035f else 1f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMedium),
        label = "rail_item_scale"
    )

    val containerColor = when {
        highlighted -> if (palette.isDark) Color.White else palette.broadcastBlue
        selected -> accent.copy(alpha = if (palette.isDark) 0.18f else 0.14f)
        else -> Color.Transparent
    }
    val contentColor = when {
        highlighted -> if (palette.isDark) Color(0xFF07090D) else Color.White
        selected -> accent
        else -> palette.textSecondary
    }
    val border = when {
        isFocused -> BorderStroke(1.5.dp, palette.focusBorder)
        selected -> BorderStroke(1.dp, accent.copy(alpha = if (palette.isDark) 0.34f else 0.28f))
        else -> null
    }

    Surface(
        shape = RailItemShape,
        color = containerColor,
        border = border,
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minWidth = 48.dp, minHeight = 50.dp)
            .scale(scale)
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
            // Subtle vertical glowing indicator bar on active destination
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
                                .background(palette.surface, CircleShape)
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
