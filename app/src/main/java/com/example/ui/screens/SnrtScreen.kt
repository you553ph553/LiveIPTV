package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.data.ChannelLogoResolver
import com.example.data.SnrtChannels
import com.example.ui.components.AppIcons
import com.example.ui.theme.BroadcastBlue
import com.example.ui.theme.CinemaBackground
import com.example.ui.theme.CinemaSurface
import com.example.ui.theme.CinemaSurfaceElevated
import com.example.ui.theme.CinemaSurfaceVariant
import com.example.ui.theme.LiveEmerald
import com.example.ui.theme.LocalAppColors
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun SnrtScreen(
    channels: List<SnrtChannels.SnrtChannel>,
    configSource: String,
    isRefreshing: Boolean,
    showLogos: Boolean,
    statusMessage: String?,
    feedbackMessage: String?,
    onClearFeedback: () -> Unit,
    onRefreshConfig: () -> Unit,
    onPlayChannel: (SnrtChannels.SnrtChannel) -> Unit,
    onOpenVenolieAlAoula: () -> Unit = {},
    onBack: () -> Unit
) {
    val palette = LocalAppColors.current
    val bgBrush = remember(palette.backgroundTop, palette.background) {
        Brush.verticalGradient(colors = listOf(palette.backgroundTop, palette.background))
    }
    val snackbarHostState = remember { SnackbarHostState() }
    var showOptional by remember { mutableStateOf(false) }
    val firstCardFocus = remember { FocusRequester() }

    val primaryCount = remember(channels) { channels.count { !it.optional } }
    val optionalCount = remember(channels) { channels.count { it.optional } }
    val visibleChannels = remember(channels, showOptional) {
        if (showOptional) channels else channels.filter { !it.optional }
    }

    LaunchedEffect(feedbackMessage) {
        if (!feedbackMessage.isNullOrBlank()) {
            snackbarHostState.showSnackbar(feedbackMessage)
            onClearFeedback()
        }
    }

    LaunchedEffect(visibleChannels.isNotEmpty()) {
        if (visibleChannels.isNotEmpty()) {
            runCatching { firstCardFocus.requestFocus() }
        }
    }

    Scaffold(
        containerColor = CinemaBackground,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(bgBrush)
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 1140.dp)
                    .padding(horizontal = 24.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Header row
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("snrt_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Retour",
                            tint = TextPrimary
                        )
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "SNRT Maroc",
                                style = MaterialTheme.typography.headlineMedium,
                                fontWeight = FontWeight.Bold,
                                color = TextPrimary
                            )
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = LiveEmerald.copy(alpha = if (palette.isDark) 0.18f else 0.14f)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(6.dp)
                                            .background(LiveEmerald, CircleShape)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "DIRECT HLS",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = LiveEmerald
                                    )
                                }
                            }
                        }
                        Text(
                            text = if (configSource == "remote") {
                                "Source : configuration en ligne • $primaryCount chaînes principales"
                            } else {
                                "Source : liste locale intégrée • $primaryCount chaînes principales"
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    var isRefreshFocused by remember { mutableStateOf(false) }
                    Surface(
                        onClick = { if (!isRefreshing) onRefreshConfig() },
                        shape = RoundedCornerShape(24.dp),
                        color = if (isRefreshFocused) palette.focusBorder else CinemaSurfaceElevated,
                        border = BorderStroke(
                            if (isRefreshFocused) 2.dp else 1.dp,
                            if (isRefreshFocused) palette.focusBorder else palette.outlineSubtle
                        ),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .onFocusChanged { isRefreshFocused = it.isFocused }
                            .testTag("snrt_refresh_config_button")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                        ) {
                            if (isRefreshing) {
                                CircularProgressIndicator(
                                    color = if (isRefreshFocused) palette.onFocusPill else BroadcastBlue,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(16.dp)
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = "Recharger config",
                                    tint = if (isRefreshFocused) palette.onFocusPill else BroadcastBlue,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Text(
                                text = "Recharger config",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = if (isRefreshFocused) palette.onFocusPill else TextPrimary,
                                maxLines = 1
                            )
                        }
                    }
                }

                if (isRefreshing) {
                    LinearProgressIndicator(
                        color = BroadcastBlue,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(4.dp))
                    )
                }

                // Filter & info strip
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (optionalCount > 0) {
                        var isToggleFocused by remember { mutableStateOf(false) }
                        Surface(
                            onClick = { showOptional = !showOptional },
                            shape = RoundedCornerShape(22.dp),
                            color = when {
                                isToggleFocused -> palette.focusBorder
                                showOptional -> BroadcastBlue.copy(alpha = if (palette.isDark) 0.22f else 0.14f)
                                else -> CinemaSurface
                            },
                            border = BorderStroke(
                                if (isToggleFocused) 2.dp else 1.dp,
                                when {
                                    isToggleFocused -> palette.focusBorder
                                    showOptional -> BroadcastBlue
                                    else -> palette.outlineSubtle
                                }
                            ),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .onFocusChanged { isToggleFocused = it.isFocused }
                                .testTag("snrt_toggle_optional_button")
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                            ) {
                                Text(
                                    text = if (showOptional) {
                                        "Masquer les régionales ($optionalCount)"
                                    } else {
                                        "+$optionalCount chaînes (Tamazight, Laayoune)"
                                    },
                                    style = MaterialTheme.typography.labelLarge,
                                    color = when {
                                        isToggleFocused -> palette.onFocusPill
                                        showOptional -> BroadcastBlue
                                        else -> TextPrimary
                                    }
                                )
                            }
                        }
                    }

                    var isVenolieFocused by remember { mutableStateOf(false) }
                    Surface(
                        onClick = onOpenVenolieAlAoula,
                        shape = RoundedCornerShape(22.dp),
                        color = if (isVenolieFocused) palette.focusBorder else LiveEmerald.copy(alpha = if (palette.isDark) 0.16f else 0.12f),
                        border = BorderStroke(
                            if (isVenolieFocused) 2.dp else 1.dp,
                            if (isVenolieFocused) palette.focusBorder else LiveEmerald.copy(alpha = 0.65f)
                        ),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .onFocusChanged { isVenolieFocused = it.isFocused }
                            .testTag("snrt_venolie_al_aoula_button")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = "Lire Al Aoula via Venolie",
                                tint = if (isVenolieFocused) palette.onFocusPill else LiveEmerald,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Al Aoula (Venolie)",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = if (isVenolieFocused) palette.onFocusPill else TextPrimary,
                                maxLines = 1
                            )
                        }
                    }

                    if (!statusMessage.isNullOrBlank()) {
                        Text(
                            text = statusMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                // Channel grid
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 210.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    contentPadding = PaddingValues(bottom = 24.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    itemsIndexed(
                        items = visibleChannels,
                        key = { _, ch -> ch.id }
                    ) { index, channel ->
                        SnrtChannelCard(
                            channel = channel,
                            showLogos = showLogos,
                            onClick = { onPlayChannel(channel) },
                            modifier = if (index == 0) {
                                Modifier.focusRequester(firstCardFocus)
                            } else {
                                Modifier
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun SnrtChannelBadge(
    channel: SnrtChannels.SnrtChannel,
    showLogos: Boolean,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val accentColor = remember(channel.accentColor) {
        runCatching { Color(android.graphics.Color.parseColor(channel.accentColor)) }
            .getOrDefault(Color(0xFF1E60D5))
    }
    var candidates by remember(channel.id, channel.logoUrl, showLogos) {
        val initial = if (showLogos) {
            buildList {
                ChannelLogoResolver.normalizeLogoUrl(channel.logoUrl)?.let(::add)
                ChannelLogoResolver.getCachedLogo(context, channel.name, channel.tvgId)?.let { cached ->
                    if (!contains(cached)) add(cached)
                }
            }
        } else {
            emptyList()
        }
        mutableStateOf<List<String>>(initial)
    }
    var candidateIdx by remember(channel.id, channel.logoUrl, showLogos) { mutableStateOf(0) }
    var imageLoaded by remember(channel.id, channel.logoUrl, showLogos) { mutableStateOf(false) }

    LaunchedEffect(channel.id, channel.logoUrl, showLogos) {
        if (!showLogos) return@LaunchedEffect
        val resolved = ChannelLogoResolver.resolveLogoCandidates(
            context = context,
            channelName = channel.name,
            channelGroup = channel.groupTitle,
            tvgId = channel.tvgId
        )
        if (resolved.isNotEmpty()) {
            val merged = (candidates + resolved).distinct()
            if (merged != candidates) {
                candidates = merged
            }
        }
    }

    val currentLogoUrl = candidates.getOrNull(candidateIdx)

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(
                Brush.linearGradient(
                    colors = listOf(accentColor, accentColor.copy(alpha = 0.72f))
                )
            )
    ) {
        // Fallback bold initials always visible until an official logo loads cleanly
        if (!imageLoaded) {
            Text(
                text = channel.initials,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.ExtraBold,
                color = Color.White
            )
        }
        if (!currentLogoUrl.isNullOrBlank()) {
            val request = remember(currentLogoUrl) {
                ImageRequest.Builder(context)
                    .data(currentLogoUrl)
                    .crossfade(false)
                    .size(160, 120)
                    .allowHardware(true)
                    .build()
            }
            AsyncImage(
                model = request,
                contentDescription = channel.name,
                contentScale = ContentScale.Fit,
                onSuccess = {
                    imageLoaded = true
                    ChannelLogoResolver.rememberWorkingLogo(
                        context = context,
                        channelName = channel.name,
                        url = currentLogoUrl,
                        tvgId = channel.tvgId
                    )
                },
                onError = {
                    imageLoaded = false
                    ChannelLogoResolver.markFailed(
                        context = context,
                        channelName = channel.name,
                        url = currentLogoUrl,
                        tvgId = channel.tvgId
                    )
                    if (candidateIdx + 1 < candidates.size) {
                        candidateIdx++
                    }
                },
                modifier = Modifier
                    .fillMaxSize()
                    .background(if (imageLoaded) Color(0xFF0E131B) else Color.Transparent)
                    .padding(6.dp)
            )
        }
    }
}

@Composable
private fun SnrtChannelCard(
    channel: SnrtChannels.SnrtChannel,
    showLogos: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalAppColors.current
    var isFocused by remember { mutableStateOf(false) }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (isFocused) CinemaSurfaceVariant else CinemaSurface,
        border = BorderStroke(
            if (isFocused) 2.5.dp else 1.dp,
            if (isFocused) palette.focusBorder else palette.outlineSubtle
        ),
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 160.dp)
            .onFocusChanged { isFocused = it.isFocused }
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .testTag("snrt_channel_card_${channel.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                SnrtChannelBadge(
                    channel = channel,
                    showLogos = showLogos,
                    modifier = Modifier.size(width = 76.dp, height = 52.dp)
                )

                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = LiveEmerald.copy(alpha = if (palette.isDark) 0.16f else 0.12f)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .background(LiveEmerald, CircleShape)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = if (channel.optional) "OPT." else "LIVE",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = LiveEmerald
                        )
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = channel.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = AppIcons.LiveTv,
                        contentDescription = null,
                        tint = BroadcastBlue,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = "HLS direct • SNRT",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        maxLines = 1
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = null,
                    tint = if (isFocused) BroadcastBlue else TextSecondary,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = "Regarder en direct",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = if (isFocused) FontWeight.Bold else FontWeight.Medium,
                    color = if (isFocused) BroadcastBlue else TextSecondary
                )
            }
        }
    }
}
