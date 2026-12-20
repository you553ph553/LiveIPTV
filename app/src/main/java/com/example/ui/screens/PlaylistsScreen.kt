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
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.R
import com.example.data.ChannelEntity
import com.example.data.ChannelLogoResolver
import com.example.data.PlaylistEntity
import com.example.data.SnrtChannels
import com.example.ui.components.AppIcons
import com.example.ui.components.TopTab
import com.example.ui.components.TvSideNavScaffold
import com.example.ui.theme.BroadcastBlue
import com.example.ui.theme.FavoriteGold
import com.example.ui.theme.LiveEmerald
import com.example.ui.theme.LocalAppColors
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

private val ThumbBoxShape = RoundedCornerShape(12.dp)
private val HeroShape = RoundedCornerShape(26.dp)
private val HomeCardShape = RoundedCornerShape(18.dp)

@Composable
fun PlaylistsScreen(
    playlists: List<PlaylistEntity>,
    favoriteChannels: List<ChannelEntity>,
    recentChannels: List<ChannelEntity>,
    firstChannel: ChannelEntity?,
    showLogos: Boolean,
    isBusy: Boolean,
    feedbackMessage: String?,
    onClearFeedback: () -> Unit,
    onNavigateChannels: () -> Unit = {},
    onNavigateFavorites: () -> Unit,
    onNavigateRecordings: () -> Unit,
    onNavigateSettings: () -> Unit,
    onOpenPlaylist: (PlaylistEntity) -> Unit,
    onPlayChannel: (ChannelEntity) -> Unit,
    onRefreshPlaylist: (PlaylistEntity) -> Unit,
    onRenamePlaylist: (PlaylistEntity, String) -> Unit,
    onDeletePlaylist: (PlaylistEntity) -> Unit,
    updateBadgeTag: String? = null,
    onClickUpdateBadge: () -> Unit = onNavigateSettings,
    snrtChannels: List<SnrtChannels.SnrtChannel> = emptyList(),
    onPlaySnrtChannel: (SnrtChannels.SnrtChannel) -> Unit = {},
    onOpenSnrtScreen: () -> Unit = {},
    allChannelCount: Int = 0,
    onOpenAllChannels: () -> Unit = onNavigateChannels
) {
    val palette = LocalAppColors.current
    val snackbarHostState = remember { SnackbarHostState() }
    var showSourcesDialog by remember { mutableStateOf(false) }
    var optionsPlaylist by remember { mutableStateOf<PlaylistEntity?>(null) }
    var renamePlaylist by remember { mutableStateOf<PlaylistEntity?>(null) }
    var deletePlaylist by remember { mutableStateOf<PlaylistEntity?>(null) }

    LaunchedEffect(feedbackMessage) {
        if (!feedbackMessage.isNullOrBlank()) {
            snackbarHostState.showSnackbar(feedbackMessage)
            onClearFeedback()
        }
    }

    val heroChannel = recentChannels.firstOrNull()
        ?: favoriteChannels.firstOrNull()
        ?: firstChannel
    val heroKicker = when {
        recentChannels.isNotEmpty() -> "REPRENDRE LA LECTURE"
        favoriteChannels.isNotEmpty() -> "CHAÎNE FAVORITE"
        heroChannel != null -> "EN DIRECT MAINTENANT"
        else -> "BIENVENUE"
    }
    val totalCount = if (allChannelCount > 0) allChannelCount else playlists.sumOf { it.channelCount }

    val homeBgBrush = remember(palette.backgroundTop, palette.background) {
        Brush.verticalGradient(colors = listOf(palette.backgroundTop, palette.background))
    }

    Scaffold(
        containerColor = palette.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) }
    ) { innerPadding ->
        TvSideNavScaffold(
            activeTab = TopTab.HOME,
            onNavigateHome = {},
            onNavigateChannels = onNavigateChannels,
            onNavigateFavorites = onNavigateFavorites,
            onNavigateRecordings = onNavigateRecordings,
            onNavigateSettings = onNavigateSettings,
            updateBadgeTag = updateBadgeTag,
            onClickUpdateBadge = onClickUpdateBadge,
            modifier = Modifier
                .fillMaxSize()
                .background(homeBgBrush)
                .padding(innerPadding)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 1260.dp)
                    .padding(top = 14.dp)
            ) {
                if (isBusy) {
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp)
                            .clip(RoundedCornerShape(4.dp)),
                        color = palette.broadcastBlue
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                }

                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 24.dp, bottom = 36.dp),
                    verticalArrangement = Arrangement.spacedBy(24.dp)
                ) {
                    item(key = "hero_showcase") {
                        HeroBannerCard(
                            kicker = heroKicker,
                            channel = heroChannel,
                            totalChannels = totalCount,
                            showLogos = showLogos,
                            onOpenGrid = onOpenAllChannels,
                            onAction = {
                                if (heroChannel != null) {
                                    onPlayChannel(heroChannel)
                                } else {
                                    onNavigateSettings()
                                }
                            }
                        )
                    }

                    if (snrtChannels.isNotEmpty()) {
                        item(key = "snrt_section") {
                            val primarySnrt = remember(snrtChannels) {
                                snrtChannels.filter { !it.optional }
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                HomeSectionHeader(
                                    title = "Maroc",
                                    subtitle = "Bouquet national en direct",
                                    accentDotColor = palette.liveEmerald,
                                    actionLabel = "Tout voir",
                                    actionTestTag = "open_snrt_screen_button",
                                    onAction = onOpenSnrtScreen
                                )
                                LazyRow(
                                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                                    contentPadding = PaddingValues(vertical = 4.dp)
                                ) {
                                    items(primarySnrt, key = { "snrt_${it.id}" }) { ch ->
                                        HomeSnrtChannelCard(
                                            channel = ch,
                                            showLogos = showLogos,
                                            onClick = { onPlaySnrtChannel(ch) }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (favoriteChannels.isNotEmpty()) {
                        item(key = "favorites_section") {
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Surface(
                                        shape = CircleShape,
                                        color = palette.favoriteGold.copy(alpha = 0.16f),
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.Rounded.Star,
                                                contentDescription = null,
                                                tint = palette.favoriteGold,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                    Column {
                                        Text(
                                            text = stringResource(R.string.favorites_section),
                                            style = MaterialTheme.typography.titleLarge,
                                            color = palette.textPrimary
                                        )
                                    }
                                }
                                LazyRow(
                                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                                    contentPadding = PaddingValues(vertical = 4.dp)
                                ) {
                                    items(favoriteChannels, key = { "fav_${it.id}" }) { ch ->
                                        HomeChannelCard(
                                            channel = ch,
                                            showLogos = showLogos,
                                            onClick = { onPlayChannel(ch) }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (recentChannels.isNotEmpty()) {
                        item(key = "recent_section") {
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                HomeSectionHeader(
                                    title = stringResource(R.string.recent_section),
                                    subtitle = "Reprenez là où vous vous êtes arrêté",
                                    accentDotColor = palette.broadcastBlue
                                )
                                LazyRow(
                                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                                    contentPadding = PaddingValues(vertical = 4.dp)
                                ) {
                                    items(recentChannels, key = { "rec_${it.id}" }) { ch ->
                                        HomeChannelCard(
                                            channel = ch,
                                            showLogos = showLogos,
                                            onClick = { onPlayChannel(ch) }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    item(key = "unified_channels_section") {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            HomeSectionHeader(
                                title = "Toutes les chaînes",
                                subtitle = "Liste unique fusionnée • Zapping continu sans interruption",
                                accentDotColor = palette.accentIndigo,
                                actionLabel = if (playlists.isNotEmpty()) "Sources (${playlists.size})" else null,
                                actionTestTag = "manage_sources_button",
                                onAction = if (playlists.isNotEmpty()) ({ showSourcesDialog = true }) else null
                            )

                            if (playlists.isEmpty() && allChannelCount == 0) {
                                Surface(
                                    color = palette.surface,
                                    border = BorderStroke(1.dp, palette.outlineSubtle),
                                    shape = RoundedCornerShape(22.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(32.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Surface(
                                            shape = CircleShape,
                                            color = palette.broadcastBlue.copy(alpha = 0.14f),
                                            modifier = Modifier.size(64.dp)
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(
                                                    imageVector = AppIcons.LiveTv,
                                                    contentDescription = null,
                                                    tint = palette.broadcastBlue,
                                                    modifier = Modifier.size(30.dp)
                                                )
                                            }
                                        }
                                        Text(
                                            text = stringResource(R.string.empty_playlists),
                                            style = MaterialTheme.typography.titleMedium,
                                            color = palette.textPrimary
                                        )
                                        Text(
                                            text = "Ajoutez une liste M3U par URL ou fichier depuis les Réglages.",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = palette.textSecondary
                                        )
                                    }
                                }
                            } else {
                                UnifiedChannelsCard(
                                    totalChannels = totalCount,
                                    sourceCount = playlists.size,
                                    onClick = onOpenAllChannels,
                                    onManageSources = { showSourcesDialog = true }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showSourcesDialog) {
        AlertDialog(
            onDismissRequest = { showSourcesDialog = false },
            title = { Text("Gérer les sources M3U (${playlists.size})") },
            text = {
                if (playlists.isEmpty()) {
                    Text(
                        text = stringResource(R.string.empty_playlists),
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 360.dp)
                            .widthIn(max = 520.dp)
                    ) {
                        items(playlists, key = { "src_${it.id}" }) { playlist ->
                            PlaylistRowCard(
                                playlist = playlist,
                                onClick = {
                                    showSourcesDialog = false
                                    optionsPlaylist = playlist
                                },
                                onLongClick = {
                                    showSourcesDialog = false
                                    optionsPlaylist = playlist
                                },
                                onMoreClick = {
                                    showSourcesDialog = false
                                    optionsPlaylist = playlist
                                }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showSourcesDialog = false
                        onNavigateSettings()
                    },
                    modifier = Modifier.testTag("sources_dialog_settings_button")
                ) {
                    Text("Ajouter dans Réglages")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showSourcesDialog = false },
                    modifier = Modifier.testTag("sources_dialog_close_button")
                ) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }

    optionsPlaylist?.let { target ->
        AlertDialog(
            onDismissRequest = { optionsPlaylist = null },
            title = {
                Text(
                    text = target.name,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OptionActionRow(
                        icon = Icons.Rounded.PlayArrow,
                        label = "Ouvrir",
                        testTag = "option_open_button",
                        onClick = {
                            optionsPlaylist = null
                            onOpenPlaylist(target)
                        }
                    )
                    if (!target.isLocalFile) {
                        OptionActionRow(
                            icon = Icons.Rounded.Refresh,
                            label = stringResource(R.string.action_refresh),
                            testTag = "option_refresh_button",
                            onClick = {
                                optionsPlaylist = null
                                onRefreshPlaylist(target)
                            }
                        )
                    }
                    OptionActionRow(
                        icon = Icons.Rounded.Edit,
                        label = stringResource(R.string.action_rename),
                        testTag = "option_rename_button",
                        onClick = {
                            optionsPlaylist = null
                            renamePlaylist = target
                        }
                    )
                    OptionActionRow(
                        icon = AppIcons.DeleteOutline,
                        label = stringResource(R.string.action_delete),
                        tint = MaterialTheme.colorScheme.error,
                        testTag = "option_delete_button",
                        onClick = {
                            optionsPlaylist = null
                            deletePlaylist = target
                        }
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { optionsPlaylist = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }

    renamePlaylist?.let { target ->
        RenamePlaylistDialog(
            currentName = target.name,
            onDismiss = { renamePlaylist = null },
            onConfirm = { newName ->
                renamePlaylist = null
                onRenamePlaylist(target, newName)
            }
        )
    }

    deletePlaylist?.let { target ->
        AlertDialog(
            onDismissRequest = { deletePlaylist = null },
            title = { Text("Supprimer « ${target.name} » ?") },
            text = {
                Text("Voulez-vous supprimer « ${target.name} » et ses ${target.channelCount} chaînes ?")
            },
            confirmButton = {
                Button(
                    onClick = {
                        deletePlaylist = null
                        onDeletePlaylist(target)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.testTag("confirm_delete_button")
                ) {
                    Text(stringResource(R.string.action_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { deletePlaylist = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }
}

@Composable
private fun HomeSectionHeader(
    title: String,
    subtitle: String? = null,
    accentDotColor: Color? = null,
    actionLabel: String? = null,
    actionTestTag: String? = null,
    onAction: (() -> Unit)? = null
) {
    val palette = LocalAppColors.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(9.dp)
            ) {
                if (accentDotColor != null) {
                    Box(
                        modifier = Modifier
                            .size(9.dp)
                            .background(accentDotColor, CircleShape)
                    )
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    color = palette.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(start = if (accentDotColor != null) 18.dp else 0.dp)
                )
            }
        }

        if (actionLabel != null && onAction != null) {
            Spacer(modifier = Modifier.width(12.dp))
            var isFocused by remember { mutableStateOf(false) }
            val scale by animateFloatAsState(
                targetValue = if (isFocused) 1.04f else 1f,
                animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMedium),
                label = "section_action_scale"
            )
            Surface(
                onClick = onAction,
                shape = RoundedCornerShape(999.dp),
                color = if (isFocused) palette.focusBorder else palette.surfaceVariant,
                border = BorderStroke(
                    1.dp,
                    if (isFocused) palette.focusBorder else palette.outlineSubtle.copy(alpha = 0.7f)
                ),
                modifier = Modifier
                    .height(48.dp)
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                    }
                    .onFocusChanged { isFocused = it.isFocused }
                    .then(if (actionTestTag != null) Modifier.testTag(actionTestTag) else Modifier)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.padding(horizontal = 16.dp)
                ) {
                    Text(
                        text = actionLabel,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = if (isFocused) palette.onFocusPill else palette.broadcastBlue,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun HeroBannerCard(
    kicker: String,
    channel: ChannelEntity?,
    totalChannels: Int,
    showLogos: Boolean,
    onOpenGrid: () -> Unit,
    onAction: () -> Unit
) {
    val palette = LocalAppColors.current
    var btnFocused by remember { mutableStateOf(false) }
    var gridBtnFocused by remember { mutableStateOf(false) }

    val primaryScale by animateFloatAsState(
        targetValue = if (btnFocused) 1.04f else 1f,
        animationSpec = spring(dampingRatio = 0.76f, stiffness = Spring.StiffnessMedium),
        label = "hero_primary_scale"
    )
    val secondaryScale by animateFloatAsState(
        targetValue = if (gridBtnFocused) 1.04f else 1f,
        animationSpec = spring(dampingRatio = 0.76f, stiffness = Spring.StiffnessMedium),
        label = "hero_secondary_scale"
    )

    // Always use dark cinema gradient over the generated aurora artwork for editorial legibility.
    val vignetteScrim = remember {
        Brush.horizontalGradient(
            0.0f to Color(0xEC050811),
            0.46f to Color(0xCC060C19),
            0.78f to Color(0x52091224),
            1.0f to Color(0x1A091224)
        )
    }
    val bottomScrim = remember {
        Brush.verticalGradient(
            0.0f to Color.Transparent,
            0.65f to Color(0x20050811),
            1.0f to Color(0x88050811)
        )
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(
                elevation = if (palette.isDark) 20.dp else 14.dp,
                shape = HeroShape,
                ambientColor = palette.heroGlow.copy(alpha = 0.30f),
                spotColor = Color.Black.copy(alpha = 0.45f)
            )
            .clip(HeroShape)
            .border(
                width = 1.dp,
                brush = Brush.linearGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.20f),
                        palette.broadcastBlue.copy(alpha = 0.24f),
                        Color.White.copy(alpha = 0.08f)
                    )
                ),
                shape = HeroShape
            )
    ) {
        val isCompact = maxWidth < 580.dp

        Image(
            painter = painterResource(id = R.drawable.img_hero_backdrop_1797761958183),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.matchParentSize()
        )
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(vignetteScrim)
        )
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(bottomScrim)
        )

        if (isCompact) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 22.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                HeroKickerPill(
                    kicker = kicker,
                    isLive = channel != null
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    if (channel != null) {
                        Box(
                            modifier = Modifier
                                .size(76.dp, 48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(0x880B1220))
                                .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(12.dp))
                        ) {
                            ChannelThumbBox(
                                logoUrl = if (showLogos) channel.logoUrl else null,
                                channelName = if (showLogos) channel.name else null,
                                channelGroup = if (showLogos) channel.groupTitle else null,
                                tvgId = if (showLogos) channel.tvgId else null,
                                containerColor = Color.Transparent,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = channel?.name ?: "Live IPTV",
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (channel != null) {
                                "${channel.groupTitle}${if (totalChannels > 0) " • $totalChannels chaînes" else ""}"
                            } else {
                                "Ajoutez votre première liste M3U dans les Réglages"
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color(0xFFD0DCF0),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = onAction,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (btnFocused) Color(0xFF56A8FF) else Color.White,
                            contentColor = Color(0xFF060B14)
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .graphicsLayer {
                                scaleX = primaryScale
                                scaleY = primaryScale
                            }
                            .onFocusChanged { btnFocused = it.isFocused }
                            .testTag("hero_action_button")
                    ) {
                        Icon(
                            imageVector = if (channel != null) Icons.Rounded.PlayArrow else AppIcons.AddLink,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (channel != null) stringResource(R.string.hero_play) else stringResource(R.string.action_add),
                            fontWeight = FontWeight.Bold
                        )
                    }
                    if (channel != null) {
                        Surface(
                            onClick = onOpenGrid,
                            shape = RoundedCornerShape(14.dp),
                            color = if (gridBtnFocused) Color.White else Color(0x38FFFFFF),
                            border = BorderStroke(
                                if (gridBtnFocused) 2.dp else 1.dp,
                                if (gridBtnFocused) Color.White else Color.White.copy(alpha = 0.24f)
                            ),
                            modifier = Modifier
                                .height(48.dp)
                                .graphicsLayer {
                                    scaleX = secondaryScale
                                    scaleY = secondaryScale
                                }
                                .onFocusChanged { gridBtnFocused = it.isFocused }
                                .testTag("hero_grid_button")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 16.dp)
                            ) {
                                Icon(
                                    imageVector = AppIcons.Tv,
                                    contentDescription = null,
                                    tint = if (gridBtnFocused) Color(0xFF060B14) else Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Grille",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (gridBtnFocused) Color(0xFF060B14) else Color.White
                                )
                            }
                        }
                    }
                }
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 212.dp)
                    .padding(horizontal = 32.dp, vertical = 28.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    HeroKickerPill(
                        kicker = kicker,
                        isLive = channel != null
                    )

                    Text(
                        text = channel?.name ?: "Bienvenue sur Live IPTV",
                        style = MaterialTheme.typography.displaySmall,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    Text(
                        text = if (channel != null) {
                            buildString {
                                append(channel.groupTitle)
                                if (totalChannels > 0) {
                                    append("  •  $totalChannels chaînes disponibles")
                                }
                            }
                        } else {
                            "Importez votre première liste M3U par URL ou depuis un fichier."
                        },
                        style = MaterialTheme.typography.bodyLarge,
                        color = Color(0xFFD0DCF0),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    Spacer(modifier = Modifier.height(4.dp))

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Button(
                            onClick = onAction,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (btnFocused) Color(0xFF56A8FF) else Color.White,
                                contentColor = Color(0xFF060B14)
                            ),
                            shape = RoundedCornerShape(14.dp),
                            contentPadding = PaddingValues(horizontal = 24.dp, vertical = 0.dp),
                            modifier = Modifier
                                .height(50.dp)
                                .graphicsLayer {
                                    scaleX = primaryScale
                                    scaleY = primaryScale
                                }
                                .onFocusChanged { btnFocused = it.isFocused }
                                .testTag("hero_action_button")
                        ) {
                            Icon(
                                imageVector = if (channel != null) Icons.Rounded.PlayArrow else AppIcons.AddLink,
                                contentDescription = null,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (channel != null) stringResource(R.string.hero_play) else stringResource(R.string.action_add),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        if (channel != null) {
                            Surface(
                                onClick = onOpenGrid,
                                shape = RoundedCornerShape(14.dp),
                                color = if (gridBtnFocused) Color.White else Color(0x30FFFFFF),
                                border = BorderStroke(
                                    if (gridBtnFocused) 2.dp else 1.dp,
                                    if (gridBtnFocused) Color.White else Color.White.copy(alpha = 0.24f)
                                ),
                                modifier = Modifier
                                    .height(50.dp)
                                    .graphicsLayer {
                                        scaleX = secondaryScale
                                        scaleY = secondaryScale
                                    }
                                    .onFocusChanged { gridBtnFocused = it.isFocused }
                                    .testTag("hero_grid_button")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 20.dp)
                                ) {
                                    Icon(
                                        imageVector = AppIcons.Tv,
                                        contentDescription = null,
                                        tint = if (gridBtnFocused) Color(0xFF060B14) else Color.White,
                                        modifier = Modifier.size(19.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "Grille TV",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (gridBtnFocused) Color(0xFF060B14) else Color.White
                                    )
                                }
                            }
                        }
                    }
                }

                if (channel != null) {
                    Spacer(modifier = Modifier.width(24.dp))
                    Box(
                        modifier = Modifier
                            .size(178.dp, 108.dp)
                            .shadow(16.dp, RoundedCornerShape(20.dp), ambientColor = Color.Black, spotColor = Color.Black)
                            .clip(RoundedCornerShape(20.dp))
                            .background(Color(0x9E080F1E))
                            .border(1.dp, Color.White.copy(alpha = 0.20f), RoundedCornerShape(20.dp))
                    ) {
                        ChannelThumbBox(
                            logoUrl = if (showLogos) channel.logoUrl else null,
                            channelName = if (showLogos) channel.name else null,
                            channelGroup = if (showLogos) channel.groupTitle else null,
                            tvgId = if (showLogos) channel.tvgId else null,
                            containerColor = Color.Transparent,
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(12.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HeroKickerPill(
    kicker: String,
    isLive: Boolean
) {
    val dotColor = if (isLive) Color(0xFF34D399) else Color(0xFF56A8FF)
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = Color(0x66060C18),
        border = BorderStroke(1.dp, dotColor.copy(alpha = 0.42f))
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp),
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .background(dotColor, CircleShape)
            )
            Text(
                text = kicker,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp,
                color = dotColor
            )
        }
    }
}

@Composable
private fun HomeChannelCard(
    channel: ChannelEntity,
    showLogos: Boolean,
    onClick: () -> Unit
) {
    val palette = LocalAppColors.current
    var isFocused by remember { mutableStateOf(false) }

    val scale by animateFloatAsState(
        targetValue = if (isFocused) 1.045f else 1f,
        animationSpec = spring(dampingRatio = 0.76f, stiffness = Spring.StiffnessMedium),
        label = "home_channel_scale"
    )
    val stageBrush = remember(isFocused, palette.stageFocusedCenter, palette.stageFocusedEdge, palette.stageIdleTop, palette.stageIdleBottom) {
        if (isFocused) {
            Brush.radialGradient(colors = listOf(palette.stageFocusedCenter, palette.stageFocusedEdge))
        } else {
            Brush.verticalGradient(colors = listOf(palette.stageIdleTop, palette.stageIdleBottom))
        }
    }

    Surface(
        shape = HomeCardShape,
        color = if (isFocused) palette.surfaceElevated else palette.surface,
        border = BorderStroke(
            if (isFocused) 2.dp else 1.dp,
            if (isFocused) palette.focusBorder else palette.outlineSubtle.copy(alpha = if (palette.isDark) 0.55f else 0.85f)
        ),
        modifier = Modifier
            .width(214.dp)
            .zIndex(if (isFocused) 2f else 0f)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .shadow(
                elevation = if (isFocused) 18.dp else if (palette.isDark) 0.dp else 4.dp,
                shape = HomeCardShape,
                ambientColor = if (isFocused) palette.broadcastBlue.copy(alpha = 0.42f) else Color.Black.copy(alpha = 0.14f),
                spotColor = if (isFocused) palette.broadcastBlue.copy(alpha = 0.42f) else Color.Black.copy(alpha = 0.14f)
            )
            .onFocusChanged { isFocused = it.isFocused }
            .clip(HomeCardShape)
            .clickable(onClick = onClick)
            .testTag("home_channel_card_${channel.id}")
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .background(stageBrush)
            ) {
                ChannelThumbBox(
                    logoUrl = if (showLogos) channel.logoUrl else null,
                    channelName = if (showLogos) channel.name else null,
                    channelGroup = if (showLogos) channel.groupTitle else null,
                    tvgId = if (showLogos) channel.tvgId else null,
                    containerColor = Color.Transparent,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                )

                if (channel.isFavorite) {
                    Surface(
                        shape = CircleShape,
                        color = palette.badgeScrim,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Star,
                            contentDescription = "Favori",
                            tint = Color(0xFFFBBF24),
                            modifier = Modifier
                                .padding(5.dp)
                                .size(12.dp)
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
                            modifier = Modifier.size(28.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.PlayArrow,
                                    contentDescription = null,
                                    tint = palette.onPrimaryAction,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }

            Column(
                verticalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                Text(
                    text = channel.name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = if (isFocused) FontWeight.Bold else FontWeight.SemiBold,
                    color = palette.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = channel.groupTitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun ChannelThumbBox(
    logoUrl: String?,
    modifier: Modifier = Modifier,
    channelName: String? = null,
    channelGroup: String? = null,
    tvgId: String? = null,
    containerColor: Color = LocalAppColors.current.thumbBg
) {
    val thumbIconTint = LocalAppColors.current.thumbIconTint
    val context = LocalContext.current
    val normalizedDirect = remember(logoUrl) { ChannelLogoResolver.normalizeLogoUrl(logoUrl) }

    var candidates by remember(normalizedDirect, channelName, tvgId) {
        val initial = buildList {
            if (normalizedDirect != null) add(normalizedDirect)
            if (normalizedDirect == null && (!channelName.isNullOrBlank() || !tvgId.isNullOrBlank())) {
                ChannelLogoResolver.getCachedLogo(context, channelName, tvgId)?.let { add(it) }
            }
        }
        mutableStateOf(initial)
    }
    var candidateIdx by remember(normalizedDirect, channelName, tvgId) { mutableIntStateOf(0) }
    var lookupAttempted by remember(normalizedDirect, channelName, tvgId) { mutableStateOf(false) }
    var hasLoaded by remember(normalizedDirect, channelName, tvgId) { mutableStateOf(false) }

    val activeUrl = candidates.getOrNull(candidateIdx)

    LaunchedEffect(normalizedDirect, channelName, channelGroup, tvgId, activeUrl, lookupAttempted) {
        if (activeUrl == null && !lookupAttempted && (!channelName.isNullOrBlank() || !tvgId.isNullOrBlank())) {
            lookupAttempted = true
            val resolved = ChannelLogoResolver.resolveLogoCandidates(
                context = context,
                channelName = channelName.orEmpty(),
                channelGroup = channelGroup,
                tvgId = tvgId
            )
            if (resolved.isNotEmpty()) {
                candidates = resolved
                candidateIdx = 0
            }
        }
    }

    Surface(
        shape = ThumbBoxShape,
        color = containerColor,
        modifier = modifier
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
            if (!hasLoaded) {
                Icon(
                    imageVector = AppIcons.Tv,
                    contentDescription = null,
                    tint = thumbIconTint
                )
            }
            if (!activeUrl.isNullOrBlank()) {
                val request = remember(activeUrl) {
                    ImageRequest.Builder(context)
                        .data(activeUrl)
                        .size(160, 96)
                        .allowHardware(true)
                        .crossfade(false)
                        .build()
                }
                AsyncImage(
                    model = request,
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    onSuccess = {
                        hasLoaded = true
                        if ((!channelName.isNullOrBlank() || !tvgId.isNullOrBlank()) && activeUrl != normalizedDirect) {
                            ChannelLogoResolver.rememberWorkingLogo(context, channelName, activeUrl, tvgId)
                        }
                    },
                    onError = {
                        hasLoaded = false
                        ChannelLogoResolver.markFailed(context, channelName, activeUrl, tvgId)
                        if (candidateIdx + 1 < candidates.size) {
                            candidateIdx += 1
                        } else {
                            candidates = emptyList()
                            candidateIdx = 0
                        }
                    },
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(8.dp)
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun UnifiedChannelsCard(
    totalChannels: Int,
    sourceCount: Int,
    onClick: () -> Unit,
    onManageSources: () -> Unit
) {
    val palette = LocalAppColors.current
    var isFocused by remember { mutableStateOf(false) }

    val scale by animateFloatAsState(
        targetValue = if (isFocused) 1.015f else 1f,
        animationSpec = spring(dampingRatio = 0.80f, stiffness = Spring.StiffnessMedium),
        label = "unified_card_scale"
    )
    val channelUnit = if (totalChannels <= 1) "chaîne fusionnée" else "chaînes fusionnées"
    val sourceUnit = if (sourceCount <= 1) "source" else "sources"

    val cardBrush = remember(isFocused, palette.surface, palette.surfaceElevated, palette.broadcastBlueDeep, palette.isDark) {
        if (isFocused) {
            Brush.horizontalGradient(
                colors = listOf(palette.broadcastBlueDeep, palette.surfaceElevated)
            )
        } else {
            Brush.horizontalGradient(
                colors = listOf(
                    palette.surface,
                    if (palette.isDark) palette.surfaceVariant else palette.surfaceElevated.copy(alpha = 0.45f)
                )
            )
        }
    }

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = Color.Transparent,
        border = BorderStroke(
            if (isFocused) 2.dp else 1.dp,
            if (isFocused) palette.focusBorder else palette.outlineSubtle.copy(alpha = 0.8f)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .onFocusChanged { isFocused = it.isFocused }
            .clip(RoundedCornerShape(22.dp))
            .background(cardBrush)
            .combinedClickable(
                onClick = onClick,
                onLongClick = onManageSources
            )
            .testTag("unified_all_channels_card")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 18.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = if (isFocused) palette.broadcastBlue else palette.broadcastBlue.copy(alpha = 0.14f),
                modifier = Modifier.size(54.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = AppIcons.LiveTv,
                        contentDescription = null,
                        tint = if (isFocused) palette.onPrimaryAction else palette.broadcastBlue,
                        modifier = Modifier.size(26.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.width(18.dp))

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = "Ouvrir la grille complète",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = palette.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "$totalChannels $channelUnit • $sourceCount $sourceUnit réunies",
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Surface(
                shape = RoundedCornerShape(999.dp),
                color = palette.broadcastBlue.copy(alpha = if (palette.isDark) 0.20f else 0.14f)
            ) {
                Text(
                    text = "$totalChannels",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = palette.broadcastBlue,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                )
            }

            Spacer(modifier = Modifier.width(8.dp))

            IconButton(
                onClick = onManageSources,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("unified_card_manage_sources")
            ) {
                Icon(
                    imageVector = Icons.Rounded.MoreVert,
                    contentDescription = "Gérer les sources",
                    tint = palette.textSecondary
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PlaylistRowCard(
    playlist: PlaylistEntity,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onMoreClick: () -> Unit
) {
    val palette = LocalAppColors.current
    var isFocused by remember { mutableStateOf(false) }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (isFocused) palette.surfaceVariant else palette.surface,
        border = BorderStroke(
            if (isFocused) 2.dp else 1.dp,
            if (isFocused) palette.focusBorder else palette.outlineSubtle
        ),
        modifier = Modifier
            .fillMaxWidth()
            .onFocusChanged { isFocused = it.isFocused }
            .clip(RoundedCornerShape(14.dp))
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
            .testTag("playlist_card_${playlist.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = if (isFocused) palette.broadcastBlue else palette.surfaceVariant,
                modifier = Modifier.size(44.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (playlist.isLocalFile) {
                            AppIcons.PlaylistPlay
                        } else {
                            AppIcons.Public
                        },
                        contentDescription = null,
                        tint = if (isFocused) palette.onPrimaryAction else palette.broadcastBlue
                    )
                }
            }

            Spacer(modifier = Modifier.width(14.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = playlist.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = palette.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(3.dp))
                val kindLabel = if (playlist.isLocalFile) {
                    "Fichier M3U"
                } else if (playlist.source.startsWith("liveiptv://")) {
                    "Liste intégrée"
                } else {
                    playlist.source
                }
                val countUnit = if (playlist.channelCount <= 1) "chaîne" else "chaînes"
                Text(
                    text = "${playlist.channelCount} $countUnit • $kindLabel",
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Surface(
                shape = RoundedCornerShape(10.dp),
                color = palette.surfaceElevated
            ) {
                Text(
                    text = "${playlist.channelCount}",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = palette.broadcastBlue,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
            Spacer(modifier = Modifier.width(4.dp))

            IconButton(
                onClick = onMoreClick,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("playlist_more_${playlist.id}")
            ) {
                Icon(
                    imageVector = Icons.Rounded.MoreVert,
                    contentDescription = "Options de ${playlist.name}",
                    tint = palette.textSecondary
                )
            }
        }
    }
}

@Composable
private fun OptionActionRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tint: Color = TextPrimary,
    testTag: String,
    onClick: () -> Unit
) {
    val palette = LocalAppColors.current
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = palette.surfaceVariant,
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(imageVector = icon, contentDescription = null, tint = tint)
            Spacer(modifier = Modifier.width(12.dp))
            Text(text = label, style = MaterialTheme.typography.bodyLarge, color = tint)
        }
    }
}

@Composable
private fun RenamePlaylistDialog(
    currentName: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var name by rememberSaveable(currentName) { mutableStateOf(currentName) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Renommer la liste") },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Nom de la liste") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("rename_input")
            )
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(name) },
                enabled = name.isNotBlank(),
                modifier = Modifier.testTag("confirm_rename_button")
            ) {
                Text(stringResource(R.string.action_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
}

@Composable
private fun HomeSnrtChannelCard(
    channel: SnrtChannels.SnrtChannel,
    showLogos: Boolean,
    onClick: () -> Unit
) {
    val palette = LocalAppColors.current
    var isFocused by remember { mutableStateOf(false) }

    val scale by animateFloatAsState(
        targetValue = if (isFocused) 1.05f else 1f,
        animationSpec = spring(dampingRatio = 0.76f, stiffness = Spring.StiffnessMedium),
        label = "home_snrt_scale"
    )

    Surface(
        onClick = onClick,
        shape = HomeCardShape,
        color = if (isFocused) palette.surfaceElevated else palette.surface,
        border = BorderStroke(
            if (isFocused) 2.dp else 1.dp,
            if (isFocused) palette.focusBorder else palette.outlineSubtle.copy(alpha = if (palette.isDark) 0.55f else 0.85f)
        ),
        modifier = Modifier
            .width(178.dp)
            .zIndex(if (isFocused) 2f else 0f)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .shadow(
                elevation = if (isFocused) 18.dp else if (palette.isDark) 0.dp else 4.dp,
                shape = HomeCardShape,
                ambientColor = if (isFocused) palette.liveEmerald.copy(alpha = 0.35f) else Color.Black.copy(alpha = 0.14f),
                spotColor = if (isFocused) palette.broadcastBlue.copy(alpha = 0.40f) else Color.Black.copy(alpha = 0.14f)
            )
            .onFocusChanged { isFocused = it.isFocused }
            .testTag("home_snrt_${channel.id}")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(92.dp)
            ) {
                SnrtChannelBadge(
                    channel = channel,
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
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .background(Color(0xFF34D399), CircleShape)
                        )
                        Text(
                            text = "LIVE",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            letterSpacing = 0.5.sp
                        )
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                Text(
                    text = channel.name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = if (isFocused) FontWeight.Bold else FontWeight.SemiBold,
                    color = palette.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (isFocused) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        tint = palette.broadcastBlue,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}
