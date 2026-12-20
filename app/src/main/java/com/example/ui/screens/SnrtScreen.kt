package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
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
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.data.ChannelLogoResolver
import com.example.data.MarocBouquetBuilder
import com.example.data.MarocBouquetEntry
import com.example.data.SnrtChannels
import com.example.player.LivePreviewStore
import com.example.ui.components.rememberPreviewImageRequest
import com.example.ui.theme.LocalAppColors
import androidx.lifecycle.compose.collectAsStateWithLifecycle

private val SnrtCardShape = RoundedCornerShape(18.dp)

@Composable
fun SnrtScreen(
    channels: List<SnrtChannels.SnrtChannel>,
    bouquetEntries: List<MarocBouquetEntry> = emptyList(),
    configSource: String,
    isRefreshing: Boolean,
    showLogos: Boolean,
    statusMessage: String?,
    feedbackMessage: String?,
    onClearFeedback: () -> Unit,
    onRefreshConfig: () -> Unit,
    onPlayMarocEntry: (MarocBouquetEntry) -> Unit = {},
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

    val resolvedEntries = remember(bouquetEntries, channels) {
        if (bouquetEntries.isNotEmpty()) bouquetEntries
        else MarocBouquetBuilder.build(channels, emptyList())
    }
    val primaryCount = remember(resolvedEntries) { resolvedEntries.count { !it.optional } }
    val optionalCount = remember(resolvedEntries) { resolvedEntries.count { it.optional } }
    val visibleChannels = remember(resolvedEntries, showOptional) {
        if (showOptional) resolvedEntries else resolvedEntries.filter { !it.optional }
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
        containerColor = palette.background,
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
                    .widthIn(max = 1200.dp)
                    .padding(horizontal = 24.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Header row
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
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
                            tint = palette.textPrimary
                        )
                    }

                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "Maroc",
                                style = MaterialTheme.typography.headlineMedium,
                                fontWeight = FontWeight.Bold,
                                color = palette.textPrimary
                            )
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = palette.liveEmerald.copy(alpha = if (palette.isDark) 0.18f else 0.14f)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(6.dp)
                                            .background(palette.liveEmerald, CircleShape)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "DIRECT HLS",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 0.7.sp,
                                        color = palette.liveEmerald
                                    )
                                }
                            }
                        }
                        Text(
                            text = if (configSource == "remote") {
                                "Source : configuration en ligne • $primaryCount chaînes principales"
                            } else {
                                "Source : liste intégrée • $primaryCount chaînes principales"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    var isRefreshFocused by remember { mutableStateOf(false) }
                    Surface(
                        onClick = { if (!isRefreshing) onRefreshConfig() },
                        shape = RoundedCornerShape(999.dp),
                        color = if (isRefreshFocused) palette.focusBorder else palette.surfaceVariant,
                        border = BorderStroke(
                            if (isRefreshFocused) 2.dp else 1.dp,
                            if (isRefreshFocused) palette.focusBorder else palette.outlineSubtle.copy(alpha = 0.7f)
                        ),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .onFocusChanged { isRefreshFocused = it.isFocused }
                            .testTag("snrt_refresh_config_button")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp)
                        ) {
                            if (isRefreshing) {
                                CircularProgressIndicator(
                                    color = if (isRefreshFocused) palette.onFocusPill else palette.broadcastBlue,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(16.dp)
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = "Recharger config",
                                    tint = if (isRefreshFocused) palette.onFocusPill else palette.broadcastBlue,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Text(
                                text = "Actualiser",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = if (isRefreshFocused) palette.onFocusPill else palette.textPrimary,
                                maxLines = 1
                            )
                        }
                    }
                }

                if (isRefreshing) {
                    LinearProgressIndicator(
                        color = palette.broadcastBlue,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(4.dp))
                    )
                }

                // Filter & Venolie shortcut bar
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (optionalCount > 0) {
                        var isToggleFocused by remember { mutableStateOf(false) }
                        Surface(
                            onClick = { showOptional = !showOptional },
                            shape = RoundedCornerShape(999.dp),
                            color = when {
                                isToggleFocused -> palette.focusBorder
                                showOptional -> palette.broadcastBlue.copy(alpha = if (palette.isDark) 0.22f else 0.14f)
                                else -> palette.surface
                            },
                            border = BorderStroke(
                                if (isToggleFocused) 2.dp else 1.dp,
                                when {
                                    isToggleFocused -> palette.focusBorder
                                    showOptional -> palette.broadcastBlue
                                    else -> palette.outlineSubtle.copy(alpha = 0.72f)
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
                                        "+$optionalCount régionales"
                                    },
                                    style = MaterialTheme.typography.labelLarge,
                                    color = when {
                                        isToggleFocused -> palette.onFocusPill
                                        showOptional -> palette.broadcastBlue
                                        else -> palette.textPrimary
                                    }
                                )
                            }
                        }
                    }

                    var isVenolieFocused by remember { mutableStateOf(false) }
                    Surface(
                        onClick = onOpenVenolieAlAoula,
                        shape = RoundedCornerShape(999.dp),
                        color = if (isVenolieFocused) {
                            palette.focusBorder
                        } else {
                            palette.liveEmerald.copy(alpha = if (palette.isDark) 0.16f else 0.12f)
                        },
                        border = BorderStroke(
                            if (isVenolieFocused) 2.dp else 1.dp,
                            if (isVenolieFocused) palette.focusBorder else palette.liveEmerald.copy(alpha = 0.55f)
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
                                tint = if (isVenolieFocused) palette.onFocusPill else palette.liveEmerald,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Al Aoula (Venolie)",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = if (isVenolieFocused) palette.onFocusPill else palette.textPrimary,
                                maxLines = 1
                            )
                        }
                    }

                    if (!statusMessage.isNullOrBlank()) {
                        Text(
                            text = statusMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                // Cinema 16:9 channel grid
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 220.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    contentPadding = PaddingValues(top = 6.dp, bottom = 28.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    itemsIndexed(
                        items = visibleChannels,
                        key = { _, ch -> ch.id }
                    ) { index, entry ->
                        MarocBouquetCard(
                            entry = entry,
                            showLogos = showLogos,
                            onClick = {
                                if (bouquetEntries.isNotEmpty()) {
                                    onPlayMarocEntry(entry)
                                } else {
                                    entry.snrtChannel?.let(onPlayChannel)
                                }
                            },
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
    BrandChannelBadge(
        idKey = channel.id,
        name = channel.name,
        initials = channel.initials,
        accentColorHex = channel.accentColor,
        logoUrl = channel.logoUrl,
        tvgId = channel.tvgId,
        groupTitle = channel.groupTitle,
        showLogos = showLogos,
        modifier = modifier
    )
}

@Composable
fun BrandChannelBadge(
    idKey: String,
    name: String,
    initials: String,
    accentColorHex: String,
    logoUrl: String?,
    tvgId: String?,
    groupTitle: String,
    showLogos: Boolean,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val accentColor = remember(accentColorHex) {
        runCatching { Color(android.graphics.Color.parseColor(accentColorHex)) }
            .getOrDefault(Color(0xFF1E60D5))
    }
    var candidates by remember(idKey, logoUrl, showLogos) {
        val initial = if (showLogos) {
            buildList {
                ChannelLogoResolver.normalizeLogoUrl(logoUrl)?.let(::add)
                ChannelLogoResolver.getCachedLogo(context, name, tvgId)?.let { cached ->
                    if (!contains(cached)) add(cached)
                }
            }
        } else {
            emptyList()
        }
        mutableStateOf<List<String>>(initial)
    }
    var candidateIdx by remember(idKey, logoUrl, showLogos) { mutableStateOf(0) }
    var imageLoaded by remember(idKey, logoUrl, showLogos) { mutableStateOf(false) }

    LaunchedEffect(idKey, logoUrl, showLogos) {
        if (!showLogos) return@LaunchedEffect
        val resolved = ChannelLogoResolver.resolveLogoCandidates(
            context = context,
            channelName = name,
            channelGroup = groupTitle,
            tvgId = tvgId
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
            .background(
                Brush.linearGradient(
                    colors = listOf(accentColor, accentColor.copy(alpha = 0.72f), Color(0xFF0E1626))
                )
            )
    ) {
        if (!imageLoaded) {
            Text(
                text = initials,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.ExtraBold,
                color = Color.White
            )
        }
        if (!currentLogoUrl.isNullOrBlank()) {
            val request = remember(currentLogoUrl) {
                ImageRequest.Builder(context)
                    .data(currentLogoUrl)
                    .crossfade(true)
                    .size(280, 168)
                    .allowHardware(true)
                    .build()
            }
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(10.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(
                        if (imageLoaded) Color(0xF7FFFFFF) else Color.Transparent
                    )
            ) {
                AsyncImage(
                    model = request,
                    contentDescription = name,
                    contentScale = ContentScale.Fit,
                    onSuccess = {
                        imageLoaded = true
                        ChannelLogoResolver.rememberWorkingLogo(
                            context = context,
                            channelName = name,
                            url = currentLogoUrl,
                            tvgId = tvgId
                        )
                    },
                    onError = {
                        imageLoaded = false
                        ChannelLogoResolver.markFailed(
                            context = context,
                            channelName = name,
                            url = currentLogoUrl,
                            tvgId = tvgId
                        )
                        if (candidateIdx + 1 < candidates.size) {
                            candidateIdx++
                        }
                    },
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                )
            }
        }
    }
}

@Composable
private fun MarocBouquetCard(
    entry: MarocBouquetEntry,
    showLogos: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val palette = LocalAppColors.current
    val previewVersion by LivePreviewStore.previewVersion.collectAsStateWithLifecycle()
    val previewFile = remember(entry.entityId, entry.name, previewVersion) {
        LivePreviewStore.getPreviewFile(context, entry.entityId, entry.name)
    }
    var isFocused by remember { mutableStateOf(false) }

    val scale by animateFloatAsState(
        targetValue = if (isFocused) 1.045f else 1f,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMedium),
        label = "maroc_card_scale"
    )

    val accent = remember(entry.accentColor) {
        runCatching { Color(android.graphics.Color.parseColor(entry.accentColor)) }
            .getOrDefault(Color(0xFF1E60D5))
    }

    Surface(
        shape = SnrtCardShape,
        color = if (isFocused) palette.surfaceElevated else palette.surface,
        border = BorderStroke(
            if (isFocused) 2.dp else 1.dp,
            if (isFocused) palette.focusBorder else palette.outlineSubtle.copy(alpha = if (palette.isDark) 0.55f else 0.82f)
        ),
        modifier = modifier
            .fillMaxWidth()
            .zIndex(if (isFocused) 3f else 0f)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .shadow(
                elevation = if (isFocused) 20.dp else if (palette.isDark) 0.dp else 4.dp,
                shape = SnrtCardShape,
                ambientColor = if (isFocused) accent.copy(alpha = 0.42f) else Color.Black.copy(alpha = 0.14f),
                spotColor = if (isFocused) accent.copy(alpha = 0.45f) else Color.Black.copy(alpha = 0.14f)
            )
            .onFocusChanged { isFocused = it.isFocused }
            .clip(SnrtCardShape)
            .clickable(onClick = onClick)
            .testTag("snrt_channel_card_${entry.id}")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
            ) {
                BrandChannelBadge(
                    idKey = entry.id,
                    name = entry.name,
                    initials = entry.initials,
                    accentColorHex = entry.accentColor,
                    logoUrl = entry.logoUrl,
                    tvgId = entry.tvgId,
                    groupTitle = entry.groupTitle,
                    showLogos = showLogos,
                    modifier = Modifier.fillMaxSize()
                )

                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = palette.badgeScrim,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .background(
                                    if (previewFile != null) Color(0xFF34D399) else accent,
                                    CircleShape
                                )
                        )
                        Text(
                            text = if (entry.optional) "OPT." else entry.qualityTag,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.5.sp,
                            color = Color.White
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(8.dp)
                ) {
                    androidx.compose.animation.AnimatedVisibility(
                        visible = isFocused,
                        enter = fadeIn() + scaleIn(initialScale = 0.72f),
                        exit = fadeOut() + scaleOut(targetScale = 0.72f)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = palette.broadcastBlue,
                            shadowElevation = 6.dp,
                            modifier = Modifier.size(30.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.PlayArrow,
                                    contentDescription = null,
                                    tint = palette.onPrimaryAction,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                        }
                    }
                }
            }

            Column(
                verticalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp)
            ) {
                Text(
                    text = entry.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = if (isFocused) FontWeight.Bold else FontWeight.SemiBold,
                    color = palette.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (isFocused) "Regarder en direct • Maroc" else "${entry.qualityTag} • Maroc",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isFocused) palette.broadcastBlue else palette.textSecondary,
                    maxLines = 1
                )
            }
        }
    }
}
