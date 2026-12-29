package com.example.ui.screens

import android.view.KeyEvent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Star
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.ChannelEntity
import com.example.data.MarocBouquetBuilder
import com.example.player.LivePreviewStore
import com.example.ui.components.AppIcons
import com.example.ui.components.GoogleTvLandscapeCard
import com.example.ui.components.GoogleTvPosterCard
import com.example.ui.components.GoogleTvTopTabBar
import com.example.ui.components.rememberPreviewImageRequest
import com.example.ui.theme.LocalAppColors
import kotlinx.coroutines.delay
import androidx.tv.material3.Border as TvBorder
import androidx.tv.material3.Button as TvButton
import androidx.tv.material3.ButtonDefaults as TvButtonDefaults
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Icon as TvIcon
import androidx.tv.material3.MaterialTheme as TvMaterialTheme
import androidx.tv.material3.OutlinedButton as TvOutlinedButton
import androidx.tv.material3.Surface as TvSurface
import androidx.tv.material3.SurfaceDefaults as TvSurfaceDefaults
import androidx.tv.material3.Text as TvText

/**
 * Clean Google TV Channel Detail Screen built with androidx.tv.material3.
 * Features:
 * - Atmospheric backdrop with captured live preview (fallback to branded gradient stage)
 * - 1-click D-pad action row (Play, Favorite, Record, All Channels) with auto-focus on Play
 * - Google TV pill TabRow (Aperçu, Similaires, Flux & TV)
 * - Both 16:9 landscape cards and optional vertical 2:3 poster cards
 * - Explicit KEYCODE_BACK handling for predictable TV remote navigation
 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun ChannelDetailScreen(
    channel: ChannelEntity,
    relatedChannels: List<ChannelEntity>,
    showLogos: Boolean,
    previewVersion: Long,
    onPlay: (ChannelEntity) -> Unit,
    onToggleFavorite: (ChannelEntity) -> Unit,
    onStartRecording: (ChannelEntity) -> Unit,
    onOpenRelatedChannel: (ChannelEntity) -> Unit,
    onOpenAllChannels: () -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val palette = LocalAppColors.current
    val playFocusRequester = remember { FocusRequester() }
    var selectedTabIndex by remember { mutableIntStateOf(0) }

    val tabOverview = stringResource(R.string.detail_tab_overview)
    val tabSimilar = stringResource(R.string.detail_tab_similar)
    val tabStream = stringResource(R.string.detail_tab_stream)
    val detailTabs = remember(tabOverview, tabSimilar, tabStream) {
        listOf(tabOverview, tabSimilar, tabStream)
    }
    val qualityTag = remember(channel.name) {
        MarocBouquetBuilder.qualityTagForName(channel.name, defaultTag = "LIVE")
    }
    val accentColor = remember(channel.name) {
        runCatching {
            Color(android.graphics.Color.parseColor(MarocBouquetBuilder.accentForChannel(channel.name, "#8AB4F8")))
        }.getOrDefault(palette.broadcastBlue)
    }

    var previewFile by remember(channel.id, channel.name) { mutableStateOf<java.io.File?>(null) }
    LaunchedEffect(channel.id, channel.name, previewVersion) {
        previewFile = LivePreviewStore.getPreviewFileAsync(context, channel.id, channel.name)
    }
    val previewRequest = rememberPreviewImageRequest(previewFile, previewVersion)

    // Explicit Back navigation for both system gesture/button and TV remote KEYCODE_BACK.
    BackHandler(onBack = onBack)

    LaunchedEffect(channel.id) {
        delay(60L)
        runCatching { playFocusRequester.requestFocus() }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(TvMaterialTheme.colorScheme.background)
            .onPreviewKeyEvent { keyEvent ->
                if (keyEvent.nativeKeyEvent.keyCode == KeyEvent.KEYCODE_BACK &&
                    keyEvent.nativeKeyEvent.action == KeyEvent.ACTION_UP
                ) {
                    onBack()
                    true
                } else {
                    false
                }
            }
    ) {
        // Atmospheric backdrop image or branded gradient stage
        if (previewRequest != null) {
            AsyncImage(
                model = previewRequest,
                contentDescription = channel.name,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(420.dp)
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(420.dp)
                    .background(
                        Brush.radialGradient(
                            colors = listOf(
                                accentColor.copy(alpha = 0.34f),
                                TvMaterialTheme.colorScheme.surface,
                                TvMaterialTheme.colorScheme.background
                            )
                        )
                    )
            )
        }

        // Smooth cinema gradient scrim ensuring 3-meter legibility over backdrop
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.0f to TvMaterialTheme.colorScheme.background.copy(alpha = 0.35f),
                        0.40f to TvMaterialTheme.colorScheme.background.copy(alpha = 0.86f),
                        0.72f to TvMaterialTheme.colorScheme.background,
                        1.0f to TvMaterialTheme.colorScheme.background
                    )
                )
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.horizontalGradient(
                        0.0f to TvMaterialTheme.colorScheme.background.copy(alpha = 0.94f),
                        0.56f to TvMaterialTheme.colorScheme.background.copy(alpha = 0.56f),
                        1.0f to Color.Transparent
                    )
                )
        )

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing),
            contentPadding = PaddingValues(start = 36.dp, end = 36.dp, top = 24.dp, bottom = 44.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp)
        ) {
            // Top bar: Back pill + Channel category badge
            item(key = "detail_topbar") {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    TvOutlinedButton(
                        onClick = onBack,
                        scale = TvButtonDefaults.scale(focusedScale = 1.05f),
                        border = TvButtonDefaults.border(
                            border = TvBorder(
                                BorderStroke(1.dp, Color.White.copy(alpha = 0.24f)),
                                shape = RoundedCornerShape(999.dp)
                            ),
                            focusedBorder = TvBorder(
                                BorderStroke(2.dp, Color.White),
                                shape = RoundedCornerShape(999.dp)
                            )
                        ),
                        shape = TvButtonDefaults.shape(RoundedCornerShape(999.dp)),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("detail_back_button")
                    ) {
                        TvIcon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.action_back),
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        TvText(
                            text = stringResource(R.string.action_back),
                            style = TvMaterialTheme.typography.labelLarge
                        )
                    }

                    Spacer(modifier = Modifier.weight(1f))

                    DetailBadgePill(
                        text = qualityTag,
                        dotColor = if (qualityTag == "LIVE") palette.liveEmerald else accentColor
                    )
                    if (channel.groupTitle.isNotBlank()) {
                        DetailBadgePill(text = channel.groupTitle)
                    }
                }
            }

            // Hero info block (logo + display title + subtitle + 1-click D-pad actions)
            item(key = "detail_hero") {
                Column(
                    verticalArrangement = Arrangement.spacedBy(18.dp),
                    modifier = Modifier.widthIn(max = 780.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(20.dp)
                    ) {
                        if (showLogos) {
                            TvSurface(
                                shape = RoundedCornerShape(16.dp),
                                colors = TvSurfaceDefaults.colors(containerColor = Color(0xF5FFFFFF)),
                                border = TvBorder(
                                    BorderStroke(1.dp, Color.White.copy(alpha = 0.80f)),
                                    shape = RoundedCornerShape(16.dp)
                                ),
                                modifier = Modifier.size(width = 128.dp, height = 78.dp)
                            ) {
                                ChannelThumbBox(
                                    logoUrl = channel.logoUrl,
                                    channelName = channel.name,
                                    channelGroup = channel.groupTitle,
                                    tvgId = channel.tvgId,
                                    containerColor = Color.Transparent,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(10.dp)
                                )
                            }
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            TvText(
                                text = channel.name,
                                style = TvMaterialTheme.typography.displaySmall,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            TvText(
                                text = "Diffusion en direct • ${channel.groupTitle.ifBlank { "Bouquet TV" }} • Compatible télécommande D-pad",
                                style = TvMaterialTheme.typography.bodyLarge,
                                color = TvMaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2
                            )
                        }
                    }

                    // 1-click primary D-pad actions
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.padding(top = 4.dp)
                    ) {
                        TvButton(
                            onClick = { onPlay(channel) },
                            scale = TvButtonDefaults.scale(focusedScale = 1.05f),
                            shape = TvButtonDefaults.shape(RoundedCornerShape(999.dp)),
                            colors = TvButtonDefaults.colors(
                                containerColor = Color.White,
                                contentColor = Color(0xFF0E0F12),
                                focusedContainerColor = accentColor,
                                focusedContentColor = Color(0xFF0A0F18)
                            ),
                            contentPadding = PaddingValues(horizontal = 26.dp, vertical = 0.dp),
                            modifier = Modifier
                                .height(50.dp)
                                .focusRequester(playFocusRequester)
                                .testTag("detail_play_button")
                        ) {
                            TvIcon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            TvText(
                                text = stringResource(R.string.hero_play),
                                style = TvMaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        TvOutlinedButton(
                            onClick = { onToggleFavorite(channel) },
                            scale = TvButtonDefaults.scale(focusedScale = 1.05f),
                            shape = TvButtonDefaults.shape(RoundedCornerShape(999.dp)),
                            border = TvButtonDefaults.border(
                                border = TvBorder(
                                    BorderStroke(
                                        1.dp,
                                        if (channel.isFavorite) palette.favoriteGold.copy(alpha = 0.65f) else Color.White.copy(alpha = 0.25f)
                                    ),
                                    shape = RoundedCornerShape(999.dp)
                                ),
                                focusedBorder = TvBorder(
                                    BorderStroke(2.dp, Color.White),
                                    shape = RoundedCornerShape(999.dp)
                                )
                            ),
                            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 0.dp),
                            modifier = Modifier
                                .height(50.dp)
                                .testTag("detail_favorite_button")
                        ) {
                            TvIcon(
                                imageVector = if (channel.isFavorite) Icons.Rounded.Star else AppIcons.StarOutline,
                                contentDescription = null,
                                tint = if (channel.isFavorite) palette.favoriteGold else Color.White,
                                modifier = Modifier.size(19.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            TvText(
                                text = stringResource(
                                    if (channel.isFavorite) R.string.action_remove_favorite
                                    else R.string.action_add_favorite
                                ),
                                style = TvMaterialTheme.typography.labelLarge
                            )
                        }

                        TvOutlinedButton(
                            onClick = { onStartRecording(channel) },
                            scale = TvButtonDefaults.scale(focusedScale = 1.05f),
                            shape = TvButtonDefaults.shape(RoundedCornerShape(999.dp)),
                            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 0.dp),
                            modifier = Modifier
                                .height(50.dp)
                                .testTag("detail_record_button")
                        ) {
                            TvIcon(
                                imageVector = AppIcons.FiberManualRecord,
                                contentDescription = null,
                                tint = palette.recordingRed,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            TvText(
                                text = stringResource(R.string.overlay_rec),
                                style = TvMaterialTheme.typography.labelLarge
                            )
                        }

                        TvOutlinedButton(
                            onClick = onOpenAllChannels,
                            scale = TvButtonDefaults.scale(focusedScale = 1.05f),
                            shape = TvButtonDefaults.shape(RoundedCornerShape(999.dp)),
                            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 0.dp),
                            modifier = Modifier
                                .height(50.dp)
                                .testTag("detail_all_channels_button")
                        ) {
                            TvIcon(
                                imageVector = AppIcons.Tv,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            TvText(
                                text = stringResource(R.string.all_groups),
                                style = TvMaterialTheme.typography.labelLarge
                            )
                        }
                    }
                }
            }

            // Google TV top pill TabRow
            item(key = "detail_tabs") {
                GoogleTvTopTabBar(
                    tabs = detailTabs,
                    selectedIndex = selectedTabIndex,
                    onSelectTab = { selectedTabIndex = it },
                    testTagPrefix = "detail_tab"
                )
            }

            // Tab content
            when (selectedTabIndex) {
                0 -> {
                    item(key = "tab_overview") {
                        Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
                            TvSurface(
                                shape = RoundedCornerShape(16.dp),
                                colors = TvSurfaceDefaults.colors(
                                    containerColor = TvMaterialTheme.colorScheme.surface.copy(alpha = 0.90f)
                                ),
                                border = TvBorder(
                                    BorderStroke(1.dp, TvMaterialTheme.colorScheme.border),
                                    shape = RoundedCornerShape(16.dp)
                                ),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(28.dp),
                                    modifier = Modifier.padding(20.dp)
                                ) {
                                    DetailStatColumn(label = "Catégorie", value = channel.groupTitle.ifBlank { "Général" })
                                    DetailStatColumn(label = "Format", value = qualityTag)
                                    DetailStatColumn(
                                        label = "Favori",
                                        value = if (channel.isFavorite) "Oui" else "Non",
                                        valueColor = if (channel.isFavorite) palette.favoriteGold else TvMaterialTheme.colorScheme.onBackground
                                    )
                                    DetailStatColumn(label = "Raccourci TV", value = "OK pour lire • Retour pour quitter")
                                }
                            }

                            if (relatedChannels.isNotEmpty()) {
                                TvText(
                                    text = "À découvrir aussi",
                                    style = TvMaterialTheme.typography.titleLarge,
                                    color = TvMaterialTheme.colorScheme.onBackground
                                )
                                LazyRow(
                                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 10.dp)
                                ) {
                                    items(relatedChannels.take(12), key = { "poster_${it.id}" }) { rel ->
                                        GoogleTvPosterCard(
                                            channel = rel,
                                            showLogos = showLogos,
                                            onClick = { onOpenRelatedChannel(rel) }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                1 -> {
                    item(key = "tab_similar") {
                        if (relatedChannels.isEmpty()) {
                            TvSurface(
                                shape = RoundedCornerShape(16.dp),
                                colors = TvSurfaceDefaults.colors(containerColor = TvMaterialTheme.colorScheme.surface),
                                border = TvBorder(
                                    BorderStroke(1.dp, TvMaterialTheme.colorScheme.border),
                                    shape = RoundedCornerShape(16.dp)
                                ),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                TvText(
                                    text = "Aucune autre chaîne similaire dans ce bouquet pour le moment.",
                                    style = TvMaterialTheme.typography.bodyLarge,
                                    color = TvMaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(24.dp)
                                )
                            }
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                TvText(
                                    text = "Cartes 16:9 du même bouquet",
                                    style = TvMaterialTheme.typography.titleLarge,
                                    color = TvMaterialTheme.colorScheme.onBackground
                                )
                                LazyRow(
                                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 10.dp)
                                ) {
                                    items(relatedChannels, key = { "land_${it.id}" }) { rel ->
                                        GoogleTvLandscapeCard(
                                            channel = rel,
                                            showLogos = showLogos,
                                            onClick = { onOpenRelatedChannel(rel) }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                else -> {
                    item(key = "tab_technical") {
                        TvSurface(
                            shape = RoundedCornerShape(16.dp),
                            colors = TvSurfaceDefaults.colors(containerColor = TvMaterialTheme.colorScheme.surface),
                            border = TvBorder(
                                BorderStroke(1.dp, TvMaterialTheme.colorScheme.border),
                                shape = RoundedCornerShape(16.dp)
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(14.dp),
                                modifier = Modifier.padding(22.dp)
                            ) {
                                DetailKeyValueRow(label = "Identifiant TVG / EPG", value = channel.tvgId?.ifBlank { "Non renseigné" } ?: "Non renseigné")
                                DetailKeyValueRow(label = "Bouquet / Groupe", value = channel.groupTitle.ifBlank { "Non classé" })
                                DetailKeyValueRow(
                                    label = "Protocole de flux",
                                    value = when {
                                        channel.streamUrl.contains(".m3u8", ignoreCase = true) -> "HLS (Adaptive Streaming)"
                                        channel.streamUrl.contains(".mpd", ignoreCase = true) -> "MPEG-DASH"
                                        channel.streamUrl.startsWith("https://", ignoreCase = true) -> "HTTPS Direct"
                                        else -> "HTTP Direct"
                                    }
                                )
                                DetailKeyValueRow(label = "Navigation télécommande", value = "DPAD ↑/↓/←/→ • OK / CENTER • KEYCODE_BACK")
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun DetailBadgePill(
    text: String,
    dotColor: Color? = null
) {
    TvSurface(
        shape = RoundedCornerShape(999.dp),
        colors = TvSurfaceDefaults.colors(
            containerColor = Color(0x9916181D)
        ),
        border = TvBorder(
            BorderStroke(1.dp, Color.White.copy(alpha = 0.20f)),
            shape = RoundedCornerShape(999.dp)
        )
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp),
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
        ) {
            if (dotColor != null) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(dotColor)
                )
            }
            TvText(
                text = text,
                style = TvMaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                maxLines = 1
            )
        }
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun DetailStatColumn(
    label: String,
    value: String,
    valueColor: Color = TvMaterialTheme.colorScheme.onBackground
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        TvText(
            text = label,
            style = TvMaterialTheme.typography.labelSmall,
            color = TvMaterialTheme.colorScheme.onSurfaceVariant
        )
        TvText(
            text = value,
            style = TvMaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = valueColor
        )
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun DetailKeyValueRow(
    label: String,
    value: String
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth()
    ) {
        TvText(
            text = label,
            style = TvMaterialTheme.typography.bodyMedium,
            color = TvMaterialTheme.colorScheme.onSurfaceVariant
        )
        TvText(
            text = value,
            style = TvMaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = TvMaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
