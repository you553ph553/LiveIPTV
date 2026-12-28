package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Star
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Border as TvBorder
import androidx.tv.material3.Card as TvCard
import androidx.tv.material3.CardDefaults as TvCardDefaults
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Glow
import androidx.tv.material3.Icon as TvIcon
import androidx.tv.material3.MaterialTheme as TvMaterialTheme
import androidx.tv.material3.Tab
import androidx.tv.material3.TabDefaults
import androidx.tv.material3.TabRow
import androidx.tv.material3.TabRowDefaults
import androidx.tv.material3.Text as TvText
import com.example.data.ChannelEntity
import com.example.data.MarocBouquetBuilder
import com.example.ui.screens.ChannelThumbBox
import com.example.ui.theme.LocalAppColors

/**
 * Reusable Google TV top pill TabRow built on androidx.tv.material3.TabRow.
 * Provides predictable D-pad left/right traversal and high-contrast pill selection.
 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun GoogleTvTopTabBar(
    tabs: List<String>,
    selectedIndex: Int,
    onSelectTab: (Int) -> Unit,
    modifier: Modifier = Modifier,
    testTagPrefix: String = "gtv_tab"
) {
    val palette = LocalAppColors.current
    val safeIndex = selectedIndex.coerceIn(0, (tabs.size - 1).coerceAtLeast(0))

    TabRow(
        selectedTabIndex = safeIndex,
        indicator = { tabPositions, doesTabRowHaveFocus ->
            tabPositions.getOrNull(safeIndex)?.let { currentPosition ->
                TabRowDefaults.PillIndicator(
                    currentTabPosition = currentPosition,
                    doesTabRowHaveFocus = doesTabRowHaveFocus,
                    activeColor = if (doesTabRowHaveFocus) Color.White else TvMaterialTheme.colorScheme.surfaceVariant,
                    inactiveColor = TvMaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f)
                )
            }
        },
        separator = { Spacer(modifier = Modifier.width(8.dp)) },
        modifier = modifier
    ) {
        tabs.forEachIndexed { index, title ->
            val selected = index == safeIndex
            Tab(
                selected = selected,
                onFocus = { onSelectTab(index) },
                onClick = { onSelectTab(index) },
                colors = TabDefaults.pillIndicatorTabColors(
                    contentColor = palette.textSecondary,
                    selectedContentColor = if (palette.isDark) Color.White else palette.textPrimary,
                    focusedContentColor = Color(0xFF0E0F12),
                    focusedSelectedContentColor = Color(0xFF0E0F12)
                ),
                modifier = Modifier
                    .height(48.dp)
                    .testTag("${testTagPrefix}_$index")
            ) {
                TvText(
                    text = title,
                    style = TvMaterialTheme.typography.labelLarge,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp)
                )
            }
        }
    }
}

/**
 * 16:9 Google TV landscape card using androidx.tv.material3.Card:
 * rounded 14dp corners, crisp focused border + subtle halo glow, and gentle zoom without clipping.
 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun GoogleTvLandscapeCard(
    channel: ChannelEntity,
    showLogos: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    cardWidth: Dp = 236.dp,
    onFocused: (() -> Unit)? = null
) {
    val palette = LocalAppColors.current
    val shape = RoundedCornerShape(14.dp)
    val accent = remember(channel.name) {
        runCatching {
            Color(android.graphics.Color.parseColor(MarocBouquetBuilder.accentForChannel(channel.name, "#8AB4F8")))
        }.getOrDefault(palette.broadcastBlue)
    }

    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier.width(cardWidth)
    ) {
        TvCard(
            onClick = { onClick() },
            shape = TvCardDefaults.shape(shape = shape),
            scale = TvCardDefaults.scale(focusedScale = 1.045f),
            border = TvCardDefaults.border(
                border = TvBorder(
                    border = androidx.compose.foundation.BorderStroke(
                        1.dp,
                        TvMaterialTheme.colorScheme.border.copy(alpha = 0.72f)
                    ),
                    shape = shape
                ),
                focusedBorder = TvBorder(
                    border = androidx.compose.foundation.BorderStroke(2.5.dp, Color.White),
                    inset = 0.dp,
                    shape = shape
                )
            ),
            glow = TvCardDefaults.glow(
                focusedGlow = Glow(
                    elevationColor = accent.copy(alpha = 0.42f),
                    elevation = 16.dp
                )
            ),
            colors = TvCardDefaults.colors(
                containerColor = TvMaterialTheme.colorScheme.surface,
                focusedContainerColor = TvMaterialTheme.colorScheme.surfaceVariant
            ),
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .testTag("gtv_landscape_card_${channel.id}")
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                accent.copy(alpha = 0.16f),
                                TvMaterialTheme.colorScheme.surface
                            )
                        )
                    )
            ) {
                ChannelThumbBox(
                    logoUrl = if (showLogos) channel.logoUrl else null,
                    channelName = if (showLogos) channel.name else null,
                    channelGroup = if (showLogos) channel.groupTitle else null,
                    tvgId = if (showLogos) channel.tvgId else null,
                    containerColor = Color.Transparent,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 18.dp, vertical = 14.dp)
                )

                if (channel.isFavorite) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(8.dp)
                            .size(26.dp)
                            .clip(CircleShape)
                            .background(Color(0xB80E0F12))
                    ) {
                        TvIcon(
                            imageVector = Icons.Rounded.Star,
                            contentDescription = "Favori",
                            tint = palette.favoriteGold,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
            }
        }

        Column(
            verticalArrangement = Arrangement.spacedBy(2.dp),
            modifier = Modifier.padding(horizontal = 4.dp)
        ) {
            TvText(
                text = channel.name,
                style = TvMaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = TvMaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            TvText(
                text = channel.groupTitle.ifBlank { "Chaîne TV" },
                style = TvMaterialTheme.typography.bodySmall,
                color = TvMaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Optional vertical poster card (2:3 aspect ratio) using androidx.tv.material3.Card
 * with crisp Google TV focus border, glow halo, and subtle zoom without clipping.
 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun GoogleTvPosterCard(
    channel: ChannelEntity,
    showLogos: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    cardWidth: Dp = 146.dp
) {
    val palette = LocalAppColors.current
    val shape = RoundedCornerShape(14.dp)
    val accent = remember(channel.name) {
        runCatching {
            Color(android.graphics.Color.parseColor(MarocBouquetBuilder.accentForChannel(channel.name, "#8AB4F8")))
        }.getOrDefault(palette.broadcastBlue)
    }
    val quality = remember(channel.name) {
        MarocBouquetBuilder.qualityTagForName(channel.name, defaultTag = "LIVE")
    }

    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier.width(cardWidth)
    ) {
        TvCard(
            onClick = { onClick() },
            shape = TvCardDefaults.shape(shape = shape),
            scale = TvCardDefaults.scale(focusedScale = 1.05f),
            border = TvCardDefaults.border(
                border = TvBorder(
                    border = androidx.compose.foundation.BorderStroke(
                        1.dp,
                        TvMaterialTheme.colorScheme.border.copy(alpha = 0.72f)
                    ),
                    shape = shape
                ),
                focusedBorder = TvBorder(
                    border = androidx.compose.foundation.BorderStroke(2.5.dp, Color.White),
                    inset = 0.dp,
                    shape = shape
                )
            ),
            glow = TvCardDefaults.glow(
                focusedGlow = Glow(
                    elevationColor = accent.copy(alpha = 0.44f),
                    elevation = 18.dp
                )
            ),
            colors = TvCardDefaults.colors(
                containerColor = TvMaterialTheme.colorScheme.surface,
                focusedContainerColor = TvMaterialTheme.colorScheme.surfaceVariant
            ),
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
                .testTag("gtv_poster_card_${channel.id}")
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0.0f to accent.copy(alpha = 0.28f),
                            0.55f to TvMaterialTheme.colorScheme.surface,
                            1.0f to Color(0xFF0A0C10)
                        )
                    )
            ) {
                // Quality badge top-left
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(10.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(Color(0xB80E0F12))
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    TvText(
                        text = quality,
                        style = TvMaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (quality == "LIVE") palette.liveEmerald else Color.White
                    )
                }

                if (channel.isFavorite) {
                    TvIcon(
                        imageVector = Icons.Rounded.Star,
                        contentDescription = "Favori",
                        tint = palette.favoriteGold,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(10.dp)
                            .size(18.dp)
                    )
                }

                // Centered logo emblem
                ChannelThumbBox(
                    logoUrl = if (showLogos) channel.logoUrl else null,
                    channelName = if (showLogos) channel.name else null,
                    channelGroup = if (showLogos) channel.groupTitle else null,
                    tvgId = if (showLogos) channel.tvgId else null,
                    containerColor = Color.Transparent,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .fillMaxWidth()
                        .height(92.dp)
                        .padding(horizontal = 14.dp)
                )

                // Bottom caption inside poster for clean 3m readability
                Column(
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .padding(12.dp)
                ) {
                    TvText(
                        text = channel.name,
                        style = TvMaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    TvText(
                        text = channel.groupTitle.ifBlank { "En direct" },
                        style = TvMaterialTheme.typography.labelSmall,
                        color = Color(0xFFB8C4D9),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
