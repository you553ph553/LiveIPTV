package com.example.ui.screens

import android.app.Activity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.example.R
import com.example.data.ChannelEntity
import com.example.data.ChannelLogoResolver
import com.example.data.GoogleProfileHelper
import com.example.data.GoogleProfileResult
import com.example.data.MarocBouquetBuilder
import com.example.data.MarocBouquetEntry
import com.example.data.PlaylistEntity
import com.example.data.SnrtChannels
import com.example.player.LivePreviewStore
import com.example.ui.components.AppIcons
import com.example.ui.components.LauncherAmbientHero
import com.example.ui.components.LauncherChannelCard
import com.example.ui.components.LauncherMarocTile
import com.example.ui.components.LauncherQuickPillsRow
import com.example.ui.components.LauncherSeeAllCard
import com.example.ui.components.QuickJumpPill
import com.example.ui.components.TopTab
import com.example.ui.components.TvSideNavScaffold
import com.example.ui.components.UserProfileDialog
import com.example.ui.theme.LocalAppColors
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val ThumbBoxShape = RoundedCornerShape(12.dp)

private sealed interface HeroFocusSelection {
    data class Entity(val channel: ChannelEntity) : HeroFocusSelection
    data class Maroc(val entry: MarocBouquetEntry) : HeroFocusSelection
}

@Composable
fun PlaylistsScreen(
    playlists: List<PlaylistEntity>,
    favoriteChannels: List<ChannelEntity>,
    recentChannels: List<ChannelEntity>,
    firstChannel: ChannelEntity?,
    homeChannelsPreview: List<ChannelEntity> = emptyList(),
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
    marocBouquet: List<MarocBouquetEntry> = emptyList(),
    onPlayMarocEntry: (MarocBouquetEntry) -> Unit = {},
    onPlaySnrtChannel: (SnrtChannels.SnrtChannel) -> Unit = {},
    onOpenSnrtScreen: () -> Unit = {},
    allChannelCount: Int = 0,
    onOpenAllChannels: () -> Unit = onNavigateChannels,
    onOpenChannelDetails: ((Long) -> Unit)? = null,
    profileFirstName: String = "",
    profilePhotoUri: String? = null,
    profileIsGoogleLinked: Boolean = false,
    onSaveUserProfile: (String, String?, Boolean) -> Unit = { _, _, _ -> },
    onClearUserProfile: () -> Unit = {}
) {
    val context = LocalContext.current
    val palette = LocalAppColors.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val previewVersion by LivePreviewStore.previewVersion.collectAsStateWithLifecycle()

    var showSourcesDialog by remember { mutableStateOf(false) }
    var showProfileDialog by remember { mutableStateOf(false) }
    var isGoogleConnecting by remember { mutableStateOf(false) }
    var profileStatusMessage by remember { mutableStateOf<String?>(null) }
    var optionsPlaylist by remember { mutableStateOf<PlaylistEntity?>(null) }
    var renamePlaylist by remember { mutableStateOf<PlaylistEntity?>(null) }
    var deletePlaylist by remember { mutableStateOf<PlaylistEntity?>(null) }
    var focusedHero by remember { mutableStateOf<HeroFocusSelection?>(null) }
    val heroPlayFocusRequester = remember { FocusRequester() }

    val playStoreAccountLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val mirroredName = GoogleProfileHelper.extractFirstNameFromAccountResult(result.data)
            if (!mirroredName.isNullOrBlank()) {
                onSaveUserProfile(mirroredName, profilePhotoUri, true)
                showProfileDialog = false
            }
        }
    }

    fun launchPlayStoreAccountMirror(openDialogOnFallback: Boolean = true) {
        val activity = GoogleProfileHelper.findActivity(context)
        if (activity == null) {
            profileStatusMessage = "Impossible d'ouvrir le sélecteur de compte Play Store."
            if (openDialogOnFallback) showProfileDialog = true
            return
        }
        if (GoogleProfileHelper.isGoogleSignInConfigured()) {
            isGoogleConnecting = true
            profileStatusMessage = null
            scope.launch {
                val result = GoogleProfileHelper.fetchGoogleProfile(
                    activity = activity,
                    filterByAuthorizedAccounts = false
                )
                isGoogleConnecting = false
                when (result) {
                    is GoogleProfileResult.Success -> {
                        onSaveUserProfile(result.firstName, result.photoUri, true)
                        showProfileDialog = false
                    }
                    GoogleProfileResult.Cancelled -> Unit
                    else -> {
                        runCatching {
                            playStoreAccountLauncher.launch(
                                GoogleProfileHelper.createSystemGoogleAccountPickerIntent()
                            )
                        }.onFailure {
                            profileStatusMessage = "Aucun compte Google disponible sur cet appareil."
                            if (openDialogOnFallback) showProfileDialog = true
                        }
                    }
                }
            }
        } else {
            runCatching {
                playStoreAccountLauncher.launch(
                    GoogleProfileHelper.createSystemGoogleAccountPickerIntent()
                )
            }.onFailure {
                profileStatusMessage = "Aucun compte Google trouvé sur cet appareil."
                if (openDialogOnFallback) showProfileDialog = true
            }
        }
    }

    // Keep initial/return focus on the main hero play button so the left rail stays collapsed.
    LaunchedEffect(Unit) {
        delay(60L)
        runCatching { heroPlayFocusRequester.requestFocus() }
    }

    // Silently restore an already-authorized Google profile when GOOGLE_WEB_CLIENT_ID is configured.
    LaunchedEffect(Unit) {
        if (profileFirstName.isBlank() && GoogleProfileHelper.isGoogleSignInConfigured()) {
            val activity = GoogleProfileHelper.findActivity(context) ?: return@LaunchedEffect
            val result = GoogleProfileHelper.fetchGoogleProfile(
                activity = activity,
                filterByAuthorizedAccounts = true
            )
            if (result is GoogleProfileResult.Success) {
                onSaveUserProfile(result.firstName, result.photoUri, true)
            }
        }
    }

    LaunchedEffect(feedbackMessage) {
        if (!feedbackMessage.isNullOrBlank()) {
            snackbarHostState.showSnackbar(feedbackMessage)
            onClearFeedback()
        }
    }

    val defaultEntity = recentChannels.firstOrNull()
        ?: favoriteChannels.firstOrNull()
        ?: firstChannel
        ?: homeChannelsPreview.firstOrNull()

    val resolvedMarocBouquet = remember(marocBouquet, snrtChannels) {
        if (marocBouquet.isNotEmpty()) marocBouquet
        else MarocBouquetBuilder.build(snrtChannels, emptyList())
    }
    val primaryMarocBouquet = remember(resolvedMarocBouquet) {
        resolvedMarocBouquet.filter { !it.optional }
    }

    val totalCount = if (allChannelCount > 0) allChannelCount else playlists.sumOf { it.channelCount }

    val heroTitle: String
    val heroSubtitle: String
    val heroKicker: String
    val heroQualityTag: String?
    val heroAccentHex: String
    val heroLogoUrl: String?
    val heroLogoName: String?
    val heroLogoGroup: String?
    val heroLogoTvgId: String?
    val heroHasChannel: Boolean
    val heroPreviewFile = when (val sel = focusedHero) {
        is HeroFocusSelection.Entity -> {
            LivePreviewStore.getPreviewFile(context, sel.channel.id, sel.channel.name)
                ?: if (sel.channel.id == defaultEntity?.id) LivePreviewStore.getLastPreviewFile(context) else null
        }
        is HeroFocusSelection.Maroc -> {
            LivePreviewStore.getPreviewFile(context, sel.entry.entityId, sel.entry.name)
        }
        null -> {
            if (defaultEntity != null) {
                LivePreviewStore.getPreviewFile(context, defaultEntity.id, defaultEntity.name)
                    ?: LivePreviewStore.getLastPreviewFile(context)
            } else {
                LivePreviewStore.getLastPreviewFile(context)
            }
        }
    }

    // Read previewVersion so Compose re-evaluates preview existence on fresh captures
    val resolvedPreviewFile = remember(heroPreviewFile?.absolutePath, heroPreviewFile?.lastModified(), previewVersion) {
        heroPreviewFile?.takeIf { it.exists() }
    }

    when (val sel = focusedHero) {
        is HeroFocusSelection.Entity -> {
            heroHasChannel = true
            heroTitle = sel.channel.name
            heroSubtitle = buildString {
                append(sel.channel.groupTitle)
                if (totalCount > 0) append("  •  $totalCount chaînes")
            }
            heroKicker = if (sel.channel.id == recentChannels.firstOrNull()?.id) "REPRENDRE LA LECTURE" else "EN DIRECT"
            heroQualityTag = MarocBouquetBuilder.qualityTagForName(sel.channel.name, defaultTag = "LIVE")
            heroAccentHex = MarocBouquetBuilder.accentForChannel(sel.channel.name, "#3B82F6")
            heroLogoUrl = sel.channel.logoUrl
            heroLogoName = sel.channel.name
            heroLogoGroup = sel.channel.groupTitle
            heroLogoTvgId = sel.channel.tvgId
        }
        is HeroFocusSelection.Maroc -> {
            heroHasChannel = true
            heroTitle = sel.entry.name
            heroSubtitle = "${sel.entry.groupTitle}  •  Bouquet national en direct"
            heroKicker = "BOUQUET MAROC"
            heroQualityTag = sel.entry.qualityTag
            heroAccentHex = sel.entry.accentColor
            heroLogoUrl = sel.entry.logoUrl
            heroLogoName = sel.entry.name
            heroLogoGroup = sel.entry.groupTitle
            heroLogoTvgId = sel.entry.tvgId
        }
        null -> {
            heroHasChannel = defaultEntity != null
            heroTitle = defaultEntity?.name ?: "Bienvenue sur Live IPTV"
            heroSubtitle = if (defaultEntity != null) {
                buildString {
                    append(defaultEntity.groupTitle)
                    if (totalCount > 0) append("  •  $totalCount chaînes disponibles")
                }
            } else {
                "Importez votre première liste M3U depuis les Réglages."
            }
            heroKicker = when {
                recentChannels.isNotEmpty() -> "DERNIÈRE CHAÎNE"
                favoriteChannels.isNotEmpty() -> "CHAÎNE FAVORITE"
                defaultEntity != null -> "EN DIRECT MAINTENANT"
                else -> "BIENVENUE"
            }
            heroQualityTag = defaultEntity?.let {
                MarocBouquetBuilder.qualityTagForName(it.name, defaultTag = "LIVE")
            }
            heroAccentHex = defaultEntity?.let {
                MarocBouquetBuilder.accentForChannel(it.name, "#3B82F6")
            } ?: "#3B82F6"
            heroLogoUrl = defaultEntity?.logoUrl
            heroLogoName = defaultEntity?.name
            heroLogoGroup = defaultEntity?.groupTitle
            heroLogoTvgId = defaultEntity?.tvgId
        }
    }

    val heroAccentColor = remember(heroAccentHex) {
        runCatching { Color(android.graphics.Color.parseColor(heroAccentHex)) }
            .getOrDefault(Color(0xFF3B82F6))
    }

    val quickPills = remember(
        primaryMarocBouquet.size,
        totalCount,
        favoriteChannels.size,
        playlists.size,
        palette.liveEmerald,
        palette.broadcastBlue,
        palette.favoriteGold,
        palette.accentIndigo
    ) {
        buildList {
            if (primaryMarocBouquet.isNotEmpty()) {
                add(
                    QuickJumpPill(
                        id = "pill_maroc",
                        label = "Maroc",
                        badge = "${primaryMarocBouquet.size}",
                        icon = AppIcons.LiveTv,
                        accent = palette.liveEmerald,
                        testTag = "home_pill_maroc",
                        onClick = onOpenSnrtScreen
                    )
                )
            }
            add(
                QuickJumpPill(
                    id = "pill_all",
                    label = "Toutes",
                    badge = if (totalCount > 0) "$totalCount" else null,
                    icon = AppIcons.Tv,
                    accent = palette.broadcastBlue,
                    testTag = "home_pill_all",
                    onClick = onOpenAllChannels
                )
            )
            add(
                QuickJumpPill(
                    id = "pill_favs",
                    label = "Favoris",
                    badge = if (favoriteChannels.isNotEmpty()) "${favoriteChannels.size}" else null,
                    icon = Icons.Rounded.Star,
                    accent = palette.favoriteGold,
                    testTag = "home_pill_favorites",
                    onClick = onNavigateFavorites
                )
            )
            add(
                QuickJumpPill(
                    id = "pill_rec",
                    label = "Enregistrements",
                    icon = AppIcons.VideoLibrary,
                    accent = palette.accentIndigo,
                    testTag = "home_pill_recordings",
                    onClick = onNavigateRecordings
                )
            )
            if (playlists.isNotEmpty()) {
                add(
                    QuickJumpPill(
                        id = "pill_sources",
                        label = "Sources",
                        badge = "${playlists.size}",
                        icon = AppIcons.PlaylistPlay,
                        accent = Color(0xFF0EA5E9),
                        testTag = "home_pill_sources",
                        onClick = { showSourcesDialog = true }
                    )
                )
            }
        }
    }

    val homeBgBrush = remember(palette.backgroundTop, palette.background) {
        Brush.verticalGradient(colors = listOf(palette.background, palette.backgroundTop, palette.background))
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
            Box(modifier = Modifier.fillMaxSize()) {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 1280.dp),
                    contentPadding = PaddingValues(bottom = 40.dp),
                    verticalArrangement = Arrangement.spacedBy(26.dp)
                ) {
                    // 1. Full-bleed Ambient Live Preview Hero (Google TV Launcher style)
                    item(key = "launcher_hero") {
                        Box(modifier = Modifier.fillMaxWidth()) {
                            LauncherAmbientHero(
                                kicker = heroKicker,
                                qualityTag = heroQualityTag,
                                title = heroTitle,
                                subtitle = heroSubtitle,
                                accentColor = heroAccentColor,
                                logoUrl = heroLogoUrl,
                                logoChannelName = heroLogoName,
                                logoGroup = heroLogoGroup,
                                logoTvgId = heroLogoTvgId,
                                previewFile = resolvedPreviewFile,
                                previewVersion = previewVersion,
                                hasChannel = heroHasChannel,
                                showLogos = showLogos,
                                hasRealSnapshot = resolvedPreviewFile != null,
                                onPrimaryAction = {
                                    when (val sel = focusedHero) {
                                        is HeroFocusSelection.Entity -> onPlayChannel(sel.channel)
                                        is HeroFocusSelection.Maroc -> {
                                            if (marocBouquet.isNotEmpty()) onPlayMarocEntry(sel.entry)
                                            else sel.entry.snrtChannel?.let(onPlaySnrtChannel)
                                        }
                                        null -> {
                                            if (defaultEntity != null) onPlayChannel(defaultEntity)
                                            else onNavigateSettings()
                                        }
                                    }
                                },
                                onOpenAllChannels = onOpenAllChannels,
                                onOpenDetails = run {
                                    val detailId = when (val sel = focusedHero) {
                                        is HeroFocusSelection.Entity -> sel.channel.id
                                        is HeroFocusSelection.Maroc -> sel.entry.entityId
                                        null -> defaultEntity?.id
                                    }
                                    if (detailId != null && onOpenChannelDetails != null) {
                                        { onOpenChannelDetails(detailId) }
                                    } else null
                                },
                                primaryFocusRequester = heroPlayFocusRequester,
                                profileFirstName = profileFirstName,
                                profilePhotoUri = profilePhotoUri,
                                onProfileClick = {
                                    if (profileFirstName.isBlank()) {
                                        launchPlayStoreAccountMirror(openDialogOnFallback = true)
                                    } else {
                                        profileStatusMessage = null
                                        showProfileDialog = true
                                    }
                                }
                            )

                            if (isBusy) {
                                LinearProgressIndicator(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .align(Alignment.TopCenter),
                                    color = palette.broadcastBlue
                                )
                            }
                        }
                    }

                    // 1b. Quick-Jump Category Pill Strip
                    item(key = "quick_pills") {
                        LauncherQuickPillsRow(
                            pills = quickPills,
                            modifier = Modifier
                                .offset(y = (-14).dp)
                                .padding(start = 18.dp, end = 24.dp)
                        )
                    }

                    // 2. Unified Maroc Bouquet Row (Al Aoula -> 2M -> 2M Monde -> Arryadia -> ...)
                    if (primaryMarocBouquet.isNotEmpty()) {
                        item(key = "snrt_section") {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .offset(y = (-10).dp)
                            ) {
                                HomeSectionHeader(
                                    title = "Maroc",
                                    subtitle = "Al Aoula, 2M, Arryadia et chaînes nationales en direct",
                                    accentDotColor = palette.liveEmerald,
                                    actionLabel = "Tout voir",
                                    actionTestTag = "open_snrt_screen_button",
                                    onAction = onOpenSnrtScreen,
                                    modifier = Modifier.padding(start = 18.dp, end = 24.dp)
                                )
                                LazyRow(
                                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                                    contentPadding = PaddingValues(start = 18.dp, end = 24.dp, top = 10.dp, bottom = 10.dp)
                                ) {
                                    items(primaryMarocBouquet, key = { it.id }) { entry ->
                                        LauncherMarocTile(
                                            entry = entry,
                                            showLogos = showLogos,
                                            onFocused = { focusedHero = HeroFocusSelection.Maroc(entry) },
                                            onClick = {
                                                if (marocBouquet.isNotEmpty()) {
                                                    onPlayMarocEntry(entry)
                                                } else {
                                                    entry.snrtChannel?.let(onPlaySnrtChannel)
                                                }
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // 3. Recently Watched (logo-only cards; live preview stays in the top hero)
                    if (recentChannels.isNotEmpty()) {
                        item(key = "recent_section") {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                HomeSectionHeader(
                                    title = stringResource(R.string.recent_section),
                                    subtitle = "Vos dernières chaînes regardées",
                                    accentDotColor = palette.broadcastBlue,
                                    modifier = Modifier.padding(start = 18.dp, end = 24.dp)
                                )
                                LazyRow(
                                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                                    contentPadding = PaddingValues(start = 18.dp, end = 24.dp, top = 10.dp, bottom = 10.dp)
                                ) {
                                    items(recentChannels, key = { "rec_${it.id}" }) { ch ->
                                        LauncherChannelCard(
                                            channel = ch,
                                            showLogos = showLogos,
                                            cardWidthDp = 224,
                                            onFocused = { focusedHero = HeroFocusSelection.Entity(ch) },
                                            onClick = { onPlayChannel(ch) }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // 4. Favorites Row
                    if (favoriteChannels.isNotEmpty()) {
                        item(key = "favorites_section") {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.padding(start = 18.dp, end = 24.dp)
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
                                    Text(
                                        text = stringResource(R.string.favorites_section),
                                        style = MaterialTheme.typography.titleLarge,
                                        color = palette.textPrimary
                                    )
                                }
                                LazyRow(
                                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                                    contentPadding = PaddingValues(start = 18.dp, end = 24.dp, top = 10.dp, bottom = 10.dp)
                                ) {
                                    items(favoriteChannels, key = { "fav_${it.id}" }) { ch ->
                                        LauncherChannelCard(
                                            channel = ch,
                                            showLogos = showLogos,
                                            cardWidthDp = 208,
                                            onFocused = { focusedHero = HeroFocusSelection.Entity(ch) },
                                            onClick = { onPlayChannel(ch) }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // 5. All Channels Unified Launcher Row
                    item(key = "unified_channels_section") {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            HomeSectionHeader(
                                title = "Toutes les chaînes",
                                subtitle = if (totalCount > 0) "$totalCount chaînes fusionnées • Zapping continu" else null,
                                accentDotColor = palette.accentIndigo,
                                actionLabel = if (playlists.isNotEmpty()) "Sources (${playlists.size})" else null,
                                actionTestTag = "manage_sources_button",
                                onAction = if (playlists.isNotEmpty()) ({ showSourcesDialog = true }) else null,
                                modifier = Modifier.padding(start = 18.dp, end = 24.dp)
                            )

                            if (playlists.isEmpty() && allChannelCount == 0 && homeChannelsPreview.isEmpty()) {
                                Surface(
                                    color = palette.surface,
                                    border = BorderStroke(1.dp, palette.outlineSubtle),
                                    shape = RoundedCornerShape(22.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 18.dp, end = 24.dp)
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
                                LazyRow(
                                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                                    contentPadding = PaddingValues(start = 18.dp, end = 24.dp, top = 10.dp, bottom = 10.dp)
                                ) {
                                    itemsIndexed(homeChannelsPreview, key = { _, ch -> "all_${ch.id}" }) { idx, ch ->
                                        LauncherChannelCard(
                                            channel = ch,
                                            showLogos = showLogos,
                                            channelNumber = idx + 1,
                                            cardWidthDp = 202,
                                            onFocused = { focusedHero = HeroFocusSelection.Entity(ch) },
                                            onClick = { onPlayChannel(ch) }
                                        )
                                    }
                                    item(key = "see_all_tile") {
                                        LauncherSeeAllCard(
                                            totalCount = totalCount,
                                            onClick = onOpenAllChannels
                                        )
                                    }
                                }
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

    if (showProfileDialog) {
        UserProfileDialog(
            initialFirstName = profileFirstName,
            initialPhotoUri = profilePhotoUri,
            isGoogleLinked = profileIsGoogleLinked,
            isGoogleConnecting = isGoogleConnecting,
            statusMessage = profileStatusMessage,
            onConnectGoogle = { launchPlayStoreAccountMirror(openDialogOnFallback = true) },
            onSaveProfile = onSaveUserProfile,
            onDisconnect = onClearUserProfile,
            onDismiss = { showProfileDialog = false }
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
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val palette = LocalAppColors.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = modifier.fillMaxWidth()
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
                            .size(8.dp)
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
                    modifier = Modifier.padding(start = if (accentDotColor != null) 17.dp else 0.dp)
                )
            }
        }

        if (actionLabel != null && onAction != null) {
            Spacer(modifier = Modifier.width(12.dp))
            var isFocused by remember { mutableStateOf(false) }
            val scale by animateFloatAsState(
                targetValue = if (isFocused) 1.05f else 1f,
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
                        .size(280, 168)
                        .memoryCachePolicy(CachePolicy.ENABLED)
                        .diskCachePolicy(CachePolicy.DISABLED)
                        .allowHardware(true)
                        .crossfade(140)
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
                        .padding(6.dp)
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
