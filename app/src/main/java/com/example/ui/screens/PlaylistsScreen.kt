package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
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
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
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
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.R
import com.example.data.ChannelEntity
import com.example.data.ChannelLogoResolver
import com.example.data.PlaylistEntity
import com.example.data.SnrtChannels
import com.example.ui.components.AppIcons
import com.example.ui.components.TopNavBar
import com.example.ui.components.TopTab
import com.example.ui.theme.BroadcastBlue
import com.example.ui.theme.BroadcastBlueDeep
import com.example.ui.theme.CinemaBackground
import com.example.ui.theme.CinemaBackgroundTop
import com.example.ui.theme.CinemaSurface
import com.example.ui.theme.CinemaSurfaceElevated
import com.example.ui.theme.CinemaSurfaceVariant
import com.example.ui.theme.FavoriteGold
import com.example.ui.theme.LiveEmerald
import com.example.ui.theme.LocalAppColors
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

private val ThumbBoxShape = RoundedCornerShape(10.dp)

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
        favoriteChannels.isNotEmpty() -> "CHAÎNE FAVORI"
        heroChannel != null -> "EN DIRECT"
        else -> "BIENVENUE"
    }

    val bgTop = CinemaBackgroundTop
    val bgBottom = CinemaBackground
    val homeBgBrush = remember(bgTop, bgBottom) { Brush.verticalGradient(colors = listOf(bgTop, bgBottom)) }

    Scaffold(
        containerColor = bgBottom,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(homeBgBrush)
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 1140.dp)
            ) {
                TopNavBar(
                    activeTab = TopTab.HOME,
                    onNavigateHome = {},
                    onNavigateChannels = onNavigateChannels,
                    onNavigateFavorites = onNavigateFavorites,
                    onNavigateRecordings = onNavigateRecordings,
                    onNavigateSettings = onNavigateSettings,
                    updateBadgeTag = updateBadgeTag,
                    onClickUpdateBadge = onClickUpdateBadge
                )

                if (isBusy) {
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp)
                            .clip(RoundedCornerShape(4.dp)),
                        color = BroadcastBlue
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                }

                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 24.dp, end = 24.dp, bottom = 32.dp),
                    verticalArrangement = Arrangement.spacedBy(20.dp)
                ) {
                    item {
                        HeroBannerCard(
                            kicker = heroKicker,
                            channel = heroChannel,
                            showLogos = showLogos,
                            onOpenGrid = onNavigateChannels,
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
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(9.dp)
                                                .background(LiveEmerald, CircleShape)
                                        )
                                        Text(
                                            text = "SNRT Maroc — Direct",
                                            style = MaterialTheme.typography.titleLarge,
                                            color = TextPrimary
                                        )
                                    }
                                    var isMoreFocused by remember { mutableStateOf(false) }
                                    Surface(
                                        onClick = onOpenSnrtScreen,
                                        shape = RoundedCornerShape(20.dp),
                                        color = if (isMoreFocused) LocalAppColors.current.focusBorder else CinemaSurfaceVariant,
                                        modifier = Modifier
                                            .height(48.dp)
                                            .onFocusChanged { isMoreFocused = it.isFocused }
                                            .testTag("open_snrt_screen_button")
                                    ) {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier.padding(horizontal = 14.dp)
                                        ) {
                                            Text(
                                                text = "Tout voir",
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight = FontWeight.SemiBold,
                                                color = if (isMoreFocused) LocalAppColors.current.onFocusPill else BroadcastBlue
                                            )
                                        }
                                    }
                                }
                                LazyRow(
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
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
                        item {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Rounded.Star,
                                        contentDescription = null,
                                        tint = FavoriteGold,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = stringResource(R.string.favorites_section),
                                        style = MaterialTheme.typography.titleLarge,
                                        color = TextPrimary
                                    )
                                }
                                LazyRow(
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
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
                        item {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text(
                                    text = stringResource(R.string.recent_section),
                                    style = MaterialTheme.typography.titleLarge,
                                    color = TextPrimary
                                )
                                LazyRow(
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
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

                    item(key = "unified_channels_header") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = "Toutes les chaînes",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = TextPrimary
                                )
                                Text(
                                    text = "Liste unique fusionnée • Défilez sans interruption entre toutes vos chaînes",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextSecondary
                                )
                            }
                            if (playlists.isNotEmpty()) {
                                Spacer(modifier = Modifier.width(12.dp))
                                var isManageFocused by remember { mutableStateOf(false) }
                                Surface(
                                    onClick = { showSourcesDialog = true },
                                    shape = RoundedCornerShape(20.dp),
                                    color = if (isManageFocused) LocalAppColors.current.focusBorder else CinemaSurfaceVariant,
                                    modifier = Modifier
                                        .height(48.dp)
                                        .onFocusChanged { isManageFocused = it.isFocused }
                                        .testTag("manage_sources_button")
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier.padding(horizontal = 14.dp)
                                    ) {
                                        Text(
                                            text = "Sources (${playlists.size})",
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (isManageFocused) LocalAppColors.current.onFocusPill else BroadcastBlue
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (playlists.isEmpty() && allChannelCount == 0) {
                        item(key = "empty_unified_channels") {
                            Card(
                                colors = CardDefaults.cardColors(containerColor = CinemaSurface),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                shape = RoundedCornerShape(18.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(28.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Icon(
                                        imageVector = AppIcons.LiveTv,
                                        contentDescription = null,
                                        tint = BroadcastBlue,
                                        modifier = Modifier.size(40.dp)
                                    )
                                    Spacer(modifier = Modifier.height(12.dp))
                                    Text(
                                        text = stringResource(R.string.empty_playlists),
                                        style = MaterialTheme.typography.titleMedium,
                                        color = TextPrimary
                                    )
                                }
                            }
                        }
                    } else {
                        item(key = "unified_all_channels_card") {
                            UnifiedChannelsCard(
                                totalChannels = if (allChannelCount > 0) allChannelCount else playlists.sumOf { it.channelCount },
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
private fun HeroBannerCard(
    kicker: String,
    channel: ChannelEntity?,
    showLogos: Boolean,
    onOpenGrid: () -> Unit,
    onAction: () -> Unit
) {
    var btnFocused by remember { mutableStateOf(false) }

    val palette = LocalAppColors.current
    val heroBannerBrush = remember(palette.heroStart, palette.heroEnd) {
        Brush.horizontalGradient(colors = listOf(palette.heroStart, palette.heroEnd))
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(heroBannerBrush)
    ) {
        val isCompact = maxWidth < 560.dp
        if (isCompact) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ChannelThumbBox(
                        logoUrl = if (showLogos) channel?.logoUrl else null,
                        channelName = if (showLogos) channel?.name else null,
                        channelGroup = if (showLogos) channel?.groupTitle else null,
                        tvgId = if (showLogos) channel?.tvgId else null,
                        modifier = Modifier.size(78.dp, 48.dp)
                    )
                    Spacer(modifier = Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (channel != null) {
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .background(LiveEmerald, CircleShape)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                            }
                            Text(
                                text = kicker,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (channel != null) LiveEmerald else BroadcastBlue
                            )
                        }
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = channel?.name ?: "Ajoutez votre première liste m3u",
                            style = MaterialTheme.typography.titleLarge,
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = channel?.groupTitle ?: "Par adresse (URL) ou depuis un fichier",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    val palette = LocalAppColors.current
                    Button(
                        onClick = onAction,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (btnFocused) palette.focusBorder else BroadcastBlue,
                            contentColor = if (btnFocused) palette.onFocusPill else palette.onPrimaryAction
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .onFocusChanged { btnFocused = it.isFocused }
                            .testTag("hero_action_button")
                    ) {
                        Icon(
                            imageVector = if (channel != null) Icons.Rounded.PlayArrow else AppIcons.AddLink,
                            contentDescription = null
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (channel != null) stringResource(R.string.hero_play) else stringResource(R.string.action_add),
                            fontWeight = FontWeight.Bold
                        )
                    }
                    if (channel != null) {
                        FilledTonalButton(
                            onClick = onOpenGrid,
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = CinemaSurfaceElevated,
                                contentColor = TextPrimary
                            ),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("hero_grid_button")
                        ) {
                            Icon(AppIcons.Tv, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Grille", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(26.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ChannelThumbBox(
                    logoUrl = if (showLogos) channel?.logoUrl else null,
                    channelName = if (showLogos) channel?.name else null,
                    channelGroup = if (showLogos) channel?.groupTitle else null,
                    tvgId = if (showLogos) channel?.tvgId else null,
                    modifier = Modifier.size(144.dp, 82.dp)
                )
                Spacer(modifier = Modifier.width(22.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (channel != null) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .background(LiveEmerald, CircleShape)
                            )
                            Spacer(modifier = Modifier.width(7.dp))
                        }
                        Text(
                            text = kicker,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (channel != null) LiveEmerald else BroadcastBlue
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = channel?.name ?: "Ajoutez votre première liste m3u",
                        style = MaterialTheme.typography.headlineMedium,
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = channel?.groupTitle ?: "Par adresse (URL) ou depuis un fichier",
                        style = MaterialTheme.typography.bodyLarge,
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.width(16.dp))
                val palette = LocalAppColors.current
                if (channel != null) {
                    FilledTonalButton(
                        onClick = onOpenGrid,
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = CinemaSurfaceElevated,
                            contentColor = TextPrimary
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .height(50.dp)
                            .testTag("hero_grid_button")
                    ) {
                        Icon(AppIcons.Tv, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Grille TV", fontWeight = FontWeight.SemiBold)
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                }
                Button(
                    onClick = onAction,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (btnFocused) palette.focusBorder else BroadcastBlue,
                        contentColor = if (btnFocused) palette.onFocusPill else palette.onPrimaryAction
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .height(50.dp)
                        .onFocusChanged { btnFocused = it.isFocused }
                        .testTag("hero_action_button")
                ) {
                    Icon(
                        imageVector = if (channel != null) Icons.Rounded.PlayArrow else AppIcons.AddLink,
                        contentDescription = null
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (channel != null) stringResource(R.string.hero_play) else stringResource(R.string.action_add),
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun HomeChannelCard(
    channel: ChannelEntity,
    showLogos: Boolean,
    onClick: () -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }

    val palette = LocalAppColors.current
    val focusedBorder = remember(palette.focusBorder) { BorderStroke(3.dp, palette.focusBorder) }
    val unfocusedBorder = remember(palette.outlineSubtle) { BorderStroke(1.dp, palette.outlineSubtle) }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (isFocused) CinemaSurfaceVariant else CinemaSurface,
        border = if (isFocused) focusedBorder else unfocusedBorder,
        modifier = Modifier
            .width(196.dp)
            .onFocusChanged { isFocused = it.isFocused }
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .testTag("home_channel_card_${channel.id}")
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            ChannelThumbBox(
                logoUrl = if (showLogos) channel.logoUrl else null,
                channelName = if (showLogos) channel.name else null,
                channelGroup = if (showLogos) channel.groupTitle else null,
                tvgId = if (showLogos) channel.tvgId else null,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(98.dp)
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = channel.name,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = channel.groupTitle,
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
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
    var isFocused by remember { mutableStateOf(false) }

    val palette = LocalAppColors.current
    val focusedBorder = remember(palette.focusBorder) { BorderStroke(2.dp, palette.focusBorder) }
    val unfocusedBorder = remember(palette.outlineSubtle) { BorderStroke(1.dp, palette.outlineSubtle) }

    val channelUnit = if (totalChannels <= 1) "chaîne fusionnée" else "chaînes fusionnées"
    val sourceUnit = if (sourceCount <= 1) "source" else "sources"

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (isFocused) CinemaSurfaceVariant else CinemaSurface,
        border = if (isFocused) focusedBorder else unfocusedBorder,
        modifier = Modifier
            .fillMaxWidth()
            .onFocusChanged { isFocused = it.isFocused }
            .clip(RoundedCornerShape(16.dp))
            .combinedClickable(
                onClick = onClick,
                onLongClick = onManageSources
            )
            .testTag("unified_all_channels_card")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = if (isFocused) BroadcastBlue else CinemaSurfaceVariant,
                modifier = Modifier.size(48.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = AppIcons.LiveTv,
                        contentDescription = null,
                        tint = if (isFocused) LocalAppColors.current.onPrimaryAction else BroadcastBlue
                    )
                }
            }

            Spacer(modifier = Modifier.width(16.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Toutes les chaînes",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = "$totalChannels $channelUnit • $sourceCount $sourceUnit réunies",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Surface(
                shape = RoundedCornerShape(10.dp),
                color = CinemaSurfaceElevated
            ) {
                Text(
                    text = "$totalChannels",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = BroadcastBlue,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                )
            }

            Spacer(modifier = Modifier.width(6.dp))

            IconButton(
                onClick = onManageSources,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("unified_card_manage_sources")
            ) {
                Icon(
                    imageVector = Icons.Rounded.MoreVert,
                    contentDescription = "Gérer les sources",
                    tint = TextSecondary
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
    var isFocused by remember { mutableStateOf(false) }

    val palette = LocalAppColors.current
    val focusedBorder = remember(palette.focusBorder) { BorderStroke(2.dp, palette.focusBorder) }
    val unfocusedBorder = remember(palette.outlineSubtle) { BorderStroke(1.dp, palette.outlineSubtle) }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (isFocused) CinemaSurfaceVariant else CinemaSurface,
        border = if (isFocused) focusedBorder else unfocusedBorder,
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
                color = if (isFocused) BroadcastBlue else CinemaSurfaceVariant,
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
                        tint = if (isFocused) LocalAppColors.current.onPrimaryAction else BroadcastBlue
                    )
                }
            }

            Spacer(modifier = Modifier.width(14.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = playlist.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(3.dp))
                val kindLabel = if (playlist.isLocalFile) "Fichier M3U" else if (playlist.source.startsWith("liveiptv://")) "Liste intégrée" else playlist.source
                val countUnit = if (playlist.channelCount <= 1) "chaîne" else "chaînes"
                Text(
                    text = "${playlist.channelCount} $countUnit • $kindLabel",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Surface(
                shape = RoundedCornerShape(10.dp),
                color = CinemaSurfaceElevated
            ) {
                Text(
                    text = "${playlist.channelCount}",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = BroadcastBlue,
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
                    tint = TextSecondary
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
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        color = CinemaSurfaceVariant,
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
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = if (isFocused) CinemaSurfaceVariant else CinemaSurface,
        border = BorderStroke(
            if (isFocused) 2.dp else 1.dp,
            if (isFocused) palette.focusBorder else palette.outlineSubtle
        ),
        modifier = Modifier
            .width(156.dp)
            .onFocusChanged { isFocused = it.isFocused }
            .testTag("home_snrt_${channel.id}")
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SnrtChannelBadge(
                channel = channel,
                showLogos = showLogos,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(64.dp)
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = channel.name,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .background(LiveEmerald, CircleShape)
                )
            }
        }
    }
}
