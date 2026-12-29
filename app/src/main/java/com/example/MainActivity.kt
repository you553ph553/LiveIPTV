package com.example

import android.content.res.Configuration
import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import androidx.paging.compose.collectAsLazyPagingItems
import com.example.data.GitHubUpdateManager
import com.example.data.IptvRepository
import com.example.data.UpdateUiState
import com.example.ui.ChannelsScreenState
import com.example.ui.IptvViewModel
import com.example.ui.StartupTarget
import com.example.player.LivePreviewStore
import com.example.ui.components.OtaUpdateDialog
import com.example.ui.navigation.ChannelDetailRoute
import com.example.ui.navigation.ChannelsRoute
import com.example.ui.navigation.FavoritesRoute
import com.example.ui.navigation.PlayerRoute
import com.example.ui.navigation.PlaylistsRoute
import com.example.ui.navigation.RecordingPlayerRoute
import com.example.ui.navigation.RecordingsRoute
import com.example.ui.navigation.SettingsRoute
import com.example.ui.navigation.SnrtRoute
import com.example.ui.navigation.VenolieRoute
import com.example.ui.screens.ChannelDetailScreen
import com.example.ui.screens.ChannelsScreen
import com.example.ui.screens.DiagnosticScreen
import com.example.ui.screens.PlayerScreen
import com.example.ui.screens.PlaylistsScreen
import com.example.ui.screens.RecordingPlayerScreen
import com.example.ui.screens.RecordingsScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SnrtScreen
import com.example.ui.screens.VenoliePlayerScreen
import com.example.data.ThemeMode
import com.example.ui.theme.LiveIptvTheme
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {

    private var isInPipState by mutableStateOf(false)
    private var pipLeaveTrigger by mutableIntStateOf(0)
    private var activeKeyEventHandler: ((KeyEvent) -> Boolean)? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val initialDiagnostic = remember { CrashDiagnostics.loadPendingFailureReport(applicationContext) }
            var pendingDiagnostic by remember { mutableStateOf(initialDiagnostic) }
            val activeDiagnostic = pendingDiagnostic
            if (activeDiagnostic != null) {
                LiveIptvTheme(themeMode = ThemeMode.DARK) {
                    DiagnosticScreen(
                        report = activeDiagnostic,
                        onContinue = { pendingDiagnostic = null },
                        onClearAndContinue = {
                            CrashDiagnostics.clearReports(applicationContext)
                            pendingDiagnostic = null
                        }
                    )
                }
                return@setContent
            }

            val sharedViewModel: IptvViewModel = viewModel()
            val rootSettings by sharedViewModel.settings.collectAsStateWithLifecycle()
            val isDarkMode = when (rootSettings.themeMode) {
                ThemeMode.DARK -> true
                ThemeMode.LIGHT -> false
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
            }
            LiveIptvTheme(themeMode = rootSettings.themeMode) {
                LiveIptvNavHost(
                    isDarkMode = isDarkMode,
                    isInPipMode = isInPipState,
                    pipLeaveTrigger = pipLeaveTrigger,
                    onRegisterKeyHandler = { handler -> activeKeyEventHandler = handler },
                    viewModel = sharedViewModel
                )
            }
        }
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val handler = activeKeyEventHandler
        if (handler != null && handler(event)) {
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        pipLeaveTrigger++
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        isInPipState = isInPictureInPictureMode
    }
}

@Composable
private fun LiveIptvNavHost(
    isDarkMode: Boolean,
    isInPipMode: Boolean,
    pipLeaveTrigger: Int,
    onRegisterKeyHandler: (((KeyEvent) -> Boolean)?) -> Unit,
    viewModel: IptvViewModel = viewModel()
) {
    val startupTarget by viewModel.startupTarget.collectAsStateWithLifecycle()
    var minSplashElapsed by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        delay(1000L)
        minSplashElapsed = true
    }

    if (!minSplashElapsed || startupTarget is StartupTarget.Loading) {
        SplashBannerScreen(isDarkMode = isDarkMode)
        return
    }

    val navController = rememberNavController()

    val startDestination: Any = remember(startupTarget) {
        when (val target = startupTarget) {
            is StartupTarget.Player -> PlayerRoute(
                playlistId = IptvRepository.ALL_PLAYLISTS_ID,
                channelId = target.channel.id
            )
            else -> PlaylistsRoute
        }
    }

    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val globalUpdateState by viewModel.updateState.collectAsStateWithLifecycle()
    val showGlobalUpdateDialog by viewModel.showUpdateDialog.collectAsStateWithLifecycle()
    val globalSettings by viewModel.settings.collectAsStateWithLifecycle()
    val availableUpdateTag = (globalUpdateState as? UpdateUiState.Available)?.release?.tagName
    val latestUpdateState = androidx.compose.runtime.rememberUpdatedState(globalUpdateState)
    var screenKeyHandler by remember { mutableStateOf<((KeyEvent) -> Boolean)?>(null) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME &&
                latestUpdateState.value is UpdateUiState.NeedsInstallPermission &&
                GitHubUpdateManager.canInstallPackages(context)
            ) {
                viewModel.retryInstallDownloadedApk(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    DisposableEffect(screenKeyHandler) {
        onRegisterKeyHandler(screenKeyHandler)
        onDispose { onRegisterKeyHandler(null) }
    }

    fun navigateTopTab(route: Any) {
        navController.navigate(route) {
            popUpTo<PlaylistsRoute> { inclusive = false }
            launchSingleTop = true
        }
    }

    fun navigateToChannelsGrid() {
        CrashDiagnostics.startChannelsTrace(
            context = context,
            playlistId = IptvRepository.ALL_PLAYLISTS_ID,
            favoritesOnly = false,
            source = "nav_channels_grid"
        )
        viewModel.resetChannelFilters()
        viewModel.setChannelsPlaylistId(IptvRepository.ALL_PLAYLISTS_ID)
        navigateTopTab(ChannelsRoute(playlistId = IptvRepository.ALL_PLAYLISTS_ID, showTopNav = true))
    }

    NavHost(
        navController = navController,
        startDestination = startDestination,
        enterTransition = { EnterTransition.None },
        exitTransition = { ExitTransition.None },
        popEnterTransition = { EnterTransition.None },
        popExitTransition = { ExitTransition.None }
    ) {
        composable<PlaylistsRoute> {
            val playlists by viewModel.playlists.collectAsStateWithLifecycle()
            val favoriteChannels by viewModel.favoriteChannels.collectAsStateWithLifecycle()
            val recentChannels by viewModel.recentChannels.collectAsStateWithLifecycle()
            val firstChannel by viewModel.firstChannel.collectAsStateWithLifecycle()
            val settings by viewModel.settings.collectAsStateWithLifecycle()
            val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
            val feedbackMessage by viewModel.feedbackMessage.collectAsStateWithLifecycle()

            val snrtChannels by viewModel.snrtChannels.collectAsStateWithLifecycle()
            val marocBouquet by viewModel.marocBouquet.collectAsStateWithLifecycle()
            val allChannelCount by viewModel.allChannelCount.collectAsStateWithLifecycle()
            val homeChannelsPreview by viewModel.homeChannelsPreview.collectAsStateWithLifecycle()

            PlaylistsScreen(
                playlists = playlists,
                favoriteChannels = favoriteChannels,
                recentChannels = recentChannels,
                firstChannel = firstChannel,
                homeChannelsPreview = homeChannelsPreview,
                showLogos = settings.showLogos,
                isBusy = isBusy,
                feedbackMessage = feedbackMessage,
                onClearFeedback = viewModel::clearFeedback,
                onNavigateChannels = { navigateToChannelsGrid() },
                onNavigateFavorites = {
                    viewModel.resetChannelFilters()
                    navigateTopTab(FavoritesRoute)
                },
                onNavigateRecordings = { navigateTopTab(RecordingsRoute) },
                onNavigateSettings = { navigateTopTab(SettingsRoute) },
                onOpenPlaylist = { playlist ->
                    CrashDiagnostics.startChannelsTrace(
                        context = context,
                        playlistId = playlist.id,
                        favoritesOnly = false,
                        source = "nav_open_playlist"
                    )
                    viewModel.resetChannelFilters()
                    viewModel.setChannelsPlaylistId(playlist.id)
                    navController.navigate(ChannelsRoute(playlistId = playlist.id))
                },
                onPlayChannel = { channel ->
                    navController.navigate(
                        PlayerRoute(
                            playlistId = IptvRepository.ALL_PLAYLISTS_ID,
                            channelId = channel.id
                        )
                    )
                },
                onRefreshPlaylist = { playlist -> viewModel.refreshPlaylist(playlist.id) },
                onRenamePlaylist = { playlist, newName -> viewModel.renamePlaylist(playlist.id, newName) },
                onDeletePlaylist = { playlist -> viewModel.deletePlaylist(playlist.id) },
                updateBadgeTag = availableUpdateTag,
                onClickUpdateBadge = { viewModel.openUpdateDialog(forceCheck = false) },
                snrtChannels = snrtChannels,
                marocBouquet = marocBouquet,
                onPlayMarocEntry = { entry ->
                    if (entry.entityId != null) {
                        navController.navigate(
                            PlayerRoute(
                                playlistId = IptvRepository.ALL_PLAYLISTS_ID,
                                channelId = entry.entityId
                            )
                        )
                    } else if (entry.snrtChannel != null) {
                        viewModel.openSnrtChannel(entry.snrtChannel) { _, channelId ->
                            navController.navigate(
                                PlayerRoute(
                                    playlistId = IptvRepository.ALL_PLAYLISTS_ID,
                                    channelId = channelId
                                )
                            )
                        }
                    }
                },
                onPlaySnrtChannel = { snrtChannel ->
                    viewModel.openSnrtChannel(snrtChannel) { _, channelId ->
                        navController.navigate(
                            PlayerRoute(
                                playlistId = IptvRepository.ALL_PLAYLISTS_ID,
                                channelId = channelId
                            )
                        )
                    }
                },
                onOpenSnrtScreen = {
                    navController.navigate(SnrtRoute)
                },
                allChannelCount = allChannelCount,
                onOpenAllChannels = { navigateToChannelsGrid() },
                onOpenChannelDetails = { channelId ->
                    navController.navigate(ChannelDetailRoute(channelId = channelId))
                }
            )
        }

        composable<ChannelDetailRoute> { backStackEntry ->
            val route = backStackEntry.toRoute<ChannelDetailRoute>()
            val settings by viewModel.settings.collectAsStateWithLifecycle()
            val previewVersion by LivePreviewStore.previewVersion.collectAsStateWithLifecycle()
            val favoriteChannels by viewModel.favoriteChannels.collectAsStateWithLifecycle()
            val homePreview by viewModel.homeChannelsPreview.collectAsStateWithLifecycle()
            var targetChannel by remember(route.channelId) { mutableStateOf<com.example.data.ChannelEntity?>(null) }
            var relatedChannels by remember(route.channelId) { mutableStateOf<List<com.example.data.ChannelEntity>>(emptyList()) }

            LaunchedEffect(route.channelId) {
                val loaded = viewModel.getChannelById(route.channelId)
                targetChannel = loaded
                if (loaded != null) {
                    val sameGroup = viewModel.getFilteredChannelsForPlayer(
                        playlistId = IptvRepository.ALL_PLAYLISTS_ID,
                        selectedGroup = loaded.groupTitle.takeIf { it.isNotBlank() },
                        searchQuery = "",
                        favoritesOnly = false
                    ).filter { it.id != loaded.id }
                    relatedChannels = if (sameGroup.isNotEmpty()) {
                        sameGroup.take(18)
                    } else {
                        homePreview.filter { it.id != loaded.id }.take(18)
                    }
                }
            }

            val currentChannel = targetChannel?.let { loaded ->
                val isFav = favoriteChannels.any { it.id == loaded.id }
                loaded.copy(isFavorite = isFav)
            }

            if (currentChannel != null) {
                ChannelDetailScreen(
                    channel = currentChannel,
                    relatedChannels = relatedChannels,
                    showLogos = settings.showLogos,
                    previewVersion = previewVersion,
                    onPlay = { ch ->
                        navController.navigate(
                            PlayerRoute(
                                playlistId = IptvRepository.ALL_PLAYLISTS_ID,
                                channelId = ch.id
                            )
                        )
                    },
                    onToggleFavorite = viewModel::toggleFavorite,
                    onStartRecording = viewModel::toggleRecording,
                    onOpenRelatedChannel = { rel ->
                        navController.navigate(ChannelDetailRoute(channelId = rel.id))
                    },
                    onOpenAllChannels = { navigateToChannelsGrid() },
                    onBack = { navController.popBackStack() }
                )
            }
        }

        composable<SnrtRoute> {
            val snrtChannels by viewModel.snrtChannels.collectAsStateWithLifecycle()
            val marocBouquet by viewModel.marocBouquet.collectAsStateWithLifecycle()
            val configSource by viewModel.snrtConfigSource.collectAsStateWithLifecycle()
            val isRefreshing by viewModel.snrtRefreshing.collectAsStateWithLifecycle()
            val statusMessage by viewModel.snrtStatusMessage.collectAsStateWithLifecycle()
            val settings by viewModel.settings.collectAsStateWithLifecycle()
            val feedbackMessage by viewModel.feedbackMessage.collectAsStateWithLifecycle()

            SnrtScreen(
                channels = snrtChannels,
                bouquetEntries = marocBouquet,
                configSource = configSource,
                isRefreshing = isRefreshing,
                showLogos = settings.showLogos,
                statusMessage = statusMessage,
                feedbackMessage = feedbackMessage,
                onClearFeedback = viewModel::clearFeedback,
                onRefreshConfig = viewModel::refreshSnrtConfig,
                onPlayMarocEntry = { entry ->
                    if (entry.entityId != null) {
                        navController.navigate(
                            PlayerRoute(
                                playlistId = IptvRepository.ALL_PLAYLISTS_ID,
                                channelId = entry.entityId
                            )
                        )
                    } else if (entry.snrtChannel != null) {
                        viewModel.openSnrtChannel(entry.snrtChannel) { _, channelId ->
                            navController.navigate(
                                PlayerRoute(
                                    playlistId = IptvRepository.ALL_PLAYLISTS_ID,
                                    channelId = channelId
                                )
                            )
                        }
                    }
                },
                onPlayChannel = { snrtChannel ->
                    viewModel.openSnrtChannel(snrtChannel) { _, channelId ->
                        navController.navigate(
                            PlayerRoute(
                                playlistId = IptvRepository.ALL_PLAYLISTS_ID,
                                channelId = channelId
                            )
                        )
                    }
                },
                onOpenVenolieAlAoula = {
                    navController.navigate(VenolieRoute)
                },
                onBack = { navController.popBackStack() }
            )
        }

        composable<VenolieRoute> {
            VenoliePlayerScreen(
                onBack = { navController.popBackStack() },
                onRegisterKeyHandler = { handler -> screenKeyHandler = handler }
            )
        }

        composable<FavoritesRoute> {
            LaunchedEffect(Unit) {
                CrashDiagnostics.ensureChannelsTraceStarted(
                    context = context,
                    playlistId = IptvRepository.ALL_PLAYLISTS_ID,
                    favoritesOnly = true,
                    source = "route_favorites"
                )
            }
            val state by remember {
                viewModel.observeFavoritesState()
            }.collectAsStateWithLifecycle(initialValue = ChannelsScreenState(favoritesOnly = true))
            val pagedFavorites = viewModel.pagedFavoriteChannels.collectAsLazyPagingItems()
            val settings by viewModel.settings.collectAsStateWithLifecycle()
            val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
            val feedbackMessage by viewModel.feedbackMessage.collectAsStateWithLifecycle()

            ChannelsScreen(
                state = state,
                pagedChannels = pagedFavorites,
                showLogos = settings.showLogos,
                isBusy = isBusy,
                feedbackMessage = feedbackMessage,
                onClearFeedback = viewModel::clearFeedback,
                onBack = {
                    if (!navController.popBackStack()) {
                        navController.navigate(PlaylistsRoute) {
                            popUpTo(0) { inclusive = true }
                        }
                    }
                },
                showTopNav = true,
                onNavigateHome = { navigateTopTab(PlaylistsRoute) },
                onNavigateChannels = { navigateToChannelsGrid() },
                onNavigateRecordings = { navigateTopTab(RecordingsRoute) },
                onNavigateSettings = { navigateTopTab(SettingsRoute) },
                onSearchChange = viewModel::setSearchQuery,
                onSelectGroup = viewModel::setSelectedGroup,
                onRetry = {
                    viewModel.retryChannelsLoad()
                    pagedFavorites.retry()
                },
                onRefresh = {},
                onOpenChannel = { channel ->
                    navController.navigate(
                        PlayerRoute(
                            playlistId = channel.playlistId,
                            channelId = channel.id,
                            searchQuery = state.searchQuery,
                            favoritesOnly = true
                        )
                    )
                },
                onToggleFavorite = viewModel::toggleFavorite,
                onStartRecording = viewModel::toggleRecording,
                updateBadgeTag = availableUpdateTag,
                onClickUpdateBadge = { viewModel.openUpdateDialog(forceCheck = false) }
            )
        }

        composable<ChannelsRoute> { backStackEntry ->
            val route = backStackEntry.toRoute<ChannelsRoute>()
            LaunchedEffect(route.playlistId) {
                CrashDiagnostics.ensureChannelsTraceStarted(
                    context = context,
                    playlistId = route.playlistId,
                    favoritesOnly = false,
                    source = "route_channels"
                )
                CrashDiagnostics.logChannelsStep(
                    context = context,
                    step = "route_channels_enter playlistId=${route.playlistId} showTopNav=${route.showTopNav}"
                )
                viewModel.setChannelsPlaylistId(route.playlistId)
            }
            val state by remember(route.playlistId) {
                viewModel.observeChannelsState(route.playlistId)
            }.collectAsStateWithLifecycle(initialValue = ChannelsScreenState())
            val pagedChannels = viewModel.pagedChannels.collectAsLazyPagingItems()
            val settings by viewModel.settings.collectAsStateWithLifecycle()
            val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
            val feedbackMessage by viewModel.feedbackMessage.collectAsStateWithLifecycle()

            ChannelsScreen(
                state = state,
                pagedChannels = pagedChannels,
                showLogos = settings.showLogos,
                isBusy = isBusy,
                feedbackMessage = feedbackMessage,
                onClearFeedback = viewModel::clearFeedback,
                onBack = { navController.popBackStack() },
                showTopNav = route.showTopNav,
                onNavigateHome = { navigateTopTab(PlaylistsRoute) },
                onNavigateFavorites = {
                    viewModel.resetChannelFilters()
                    navigateTopTab(FavoritesRoute)
                },
                onNavigateRecordings = { navigateTopTab(RecordingsRoute) },
                onNavigateSettings = { navigateTopTab(SettingsRoute) },
                onSearchChange = viewModel::setSearchQuery,
                onSelectGroup = viewModel::setSelectedGroup,
                onRetry = {
                    viewModel.retryChannelsLoad()
                    pagedChannels.retry()
                },
                onRefresh = {
                    if (route.playlistId <= 0L) {
                        viewModel.refreshAllPlaylists()
                    } else {
                        viewModel.refreshPlaylist(route.playlistId)
                    }
                },
                onOpenChannel = { channel ->
                    navController.navigate(
                        PlayerRoute(
                            playlistId = route.playlistId,
                            channelId = channel.id,
                            selectedGroup = state.selectedGroup,
                            searchQuery = state.searchQuery,
                            favoritesOnly = false
                        )
                    )
                },
                onToggleFavorite = viewModel::toggleFavorite,
                onStartRecording = viewModel::toggleRecording,
                updateBadgeTag = availableUpdateTag,
                onClickUpdateBadge = { viewModel.openUpdateDialog(forceCheck = false) }
            )
        }

        composable<PlayerRoute> { backStackEntry ->
            val route = backStackEntry.toRoute<PlayerRoute>()
            val seedChannel = remember(route.channelId, startupTarget) {
                (startupTarget as? StartupTarget.Player)?.channel?.takeIf { it.id == route.channelId }
            }

            var playerChannels by remember(
                route.playlistId,
                route.channelId,
                route.selectedGroup,
                route.searchQuery,
                route.favoritesOnly
            ) {
                mutableStateOf(if (seedChannel != null) listOf(seedChannel) else emptyList())
            }

            LaunchedEffect(
                route.playlistId,
                route.channelId,
                route.selectedGroup,
                route.searchQuery,
                route.favoritesOnly
            ) {
                if (playerChannels.isEmpty()) {
                    viewModel.getChannelById(route.channelId)?.let { single ->
                        playerChannels = listOf(single)
                    }
                }
                val fullList = viewModel.getFilteredChannelsForPlayer(
                    playlistId = route.playlistId,
                    selectedGroup = route.selectedGroup,
                    searchQuery = route.searchQuery,
                    favoritesOnly = route.favoritesOnly
                )
                if (fullList.isNotEmpty()) {
                    playerChannels = fullList
                }
            }

            val favoriteChannels by viewModel.favoriteChannels.collectAsStateWithLifecycle()
            val favoriteChannelIds = remember(favoriteChannels) {
                favoriteChannels.mapTo(HashSet(favoriteChannels.size)) { it.id }
            }
            val settings by viewModel.settings.collectAsStateWithLifecycle()
            val recordingProgress by viewModel.recordingProgress.collectAsStateWithLifecycle()
            val feedbackMessage by viewModel.feedbackMessage.collectAsStateWithLifecycle()

            if (playerChannels.isNotEmpty()) {
                PlayerScreen(
                    channels = playerChannels,
                    initialChannelId = route.channelId,
                    favoriteChannelIds = favoriteChannelIds,
                    settings = settings,
                    recordingProgress = recordingProgress,
                    feedbackMessage = feedbackMessage,
                    onClearFeedback = viewModel::clearFeedback,
                    isInPipMode = isInPipMode,
                    pipLeaveTrigger = pipLeaveTrigger,
                    onRegisterKeyHandler = { handler -> screenKeyHandler = handler },
                    onMarkWatched = viewModel::markChannelWatched,
                    onToggleFavorite = viewModel::toggleFavorite,
                    onToggleRecording = viewModel::toggleRecording,
                    onBack = {
                        if (!navController.popBackStack()) {
                            navController.navigate(PlaylistsRoute) {
                                popUpTo(0) { inclusive = true }
                            }
                        }
                    }
                )
            }
        }

        composable<RecordingsRoute> {
            val recordings by viewModel.recordings.collectAsStateWithLifecycle()
            val feedbackMessage by viewModel.feedbackMessage.collectAsStateWithLifecycle()

            RecordingsScreen(
                recordings = recordings,
                recordingsPath = viewModel.recordingsFolderPath(),
                feedbackMessage = feedbackMessage,
                onClearFeedback = viewModel::clearFeedback,
                onNavigateHome = { navigateTopTab(PlaylistsRoute) },
                onNavigateChannels = { navigateToChannelsGrid() },
                onNavigateFavorites = {
                    viewModel.resetChannelFilters()
                    navigateTopTab(FavoritesRoute)
                },
                onNavigateSettings = { navigateTopTab(SettingsRoute) },
                onPlayRecording = { rec ->
                    navController.navigate(
                        RecordingPlayerRoute(
                            title = rec.channelName,
                            filePath = rec.filePath
                        )
                    )
                },
                onDeleteRecording = viewModel::deleteRecording
            )
        }

        composable<RecordingPlayerRoute> { backStackEntry ->
            val route = backStackEntry.toRoute<RecordingPlayerRoute>()
            val settings by viewModel.settings.collectAsStateWithLifecycle()

            RecordingPlayerScreen(
                title = route.title,
                filePath = route.filePath,
                settings = settings,
                onBack = { navController.popBackStack() }
            )
        }

        composable<SettingsRoute> {
            val playlists by viewModel.playlists.collectAsStateWithLifecycle()
            val settings by viewModel.settings.collectAsStateWithLifecycle()
            val updateState by viewModel.updateState.collectAsStateWithLifecycle()
            val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
            val feedbackMessage by viewModel.feedbackMessage.collectAsStateWithLifecycle()

            SettingsScreen(
                settings = settings,
                updateState = updateState,
                recordingsPath = viewModel.recordingsFolderPath(),
                isBusy = isBusy,
                playlists = playlists,
                onDeletePlaylist = { playlist -> viewModel.deletePlaylist(playlist.id) },
                onAddUrl = { url, name -> viewModel.addPlaylistFromUrl(url, name) },
                onAddFileUri = { uri -> viewModel.addPlaylistFromUri(uri) },
                feedbackMessage = feedbackMessage,
                onClearFeedback = viewModel::clearFeedback,
                onNavigateHome = { navigateTopTab(PlaylistsRoute) },
                onNavigateChannels = { navigateToChannelsGrid() },
                onNavigateFavorites = {
                    viewModel.resetChannelFilters()
                    navigateTopTab(FavoritesRoute)
                },
                onNavigateRecordings = { navigateTopTab(RecordingsRoute) },
                onResumeLastChange = viewModel::setResumeLast,
                onPipEnabledChange = viewModel::setPipEnabled,
                onBgAudioEnabledChange = viewModel::setBgAudioEnabled,
                onShowLogosChange = viewModel::setShowLogos,
                onBufferPresetChange = viewModel::setBufferPreset,
                onRecLimitMinutesChange = viewModel::setRecLimitMinutes,
                onClearRecents = viewModel::clearRecents,
                onAspectModeChange = viewModel::setAspectMode,
                onThemeModeChange = viewModel::setThemeMode,
                onKeepScreenOnChange = viewModel::setKeepScreenOn,
                onAutoPlayNextChange = viewModel::setAutoPlayNextOnError,
                onOverlayTimeoutChange = viewModel::setOverlayTimeoutSeconds,
                onUserAgentChange = viewModel::setCustomUserAgent,
                onCheckUpdates = { viewModel.openUpdateDialog(forceCheck = true) },
                onOpenUpdateDialog = { viewModel.openUpdateDialog(forceCheck = false) }
            )
        }
    }

    if (showGlobalUpdateDialog && !isInPipMode) {
        val repoSlug = GitHubUpdateManager.DEFAULT_GITHUB_REPO
        OtaUpdateDialog(
            updateState = globalUpdateState,
            githubRepo = repoSlug,
            onUpdateNow = { viewModel.downloadAndInstallUpdate(context) },
            onCheckAgain = { viewModel.checkForUpdates(silent = false) },
            onOpenInstallPermission = { viewModel.openInstallPermissionSettings(context) },
            onRetryInstall = { viewModel.retryInstallDownloadedApk(context) },
            onOpenGithub = {
                GitHubUpdateManager.openUrlInBrowser(
                    context,
                    "https://github.com/$repoSlug/releases"
                )
            },
            onDismiss = viewModel::dismissUpdateDialog
        )
    }
}

@Composable
private fun SplashBannerScreen(isDarkMode: Boolean) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxSize()
            .background(if (isDarkMode) Color.Black else Color.White)
            .testTag("splash_screen")
    ) {
        Image(
            painter = painterResource(
                if (isDarkMode) R.drawable.ic_splash_logo_dark
                else R.drawable.ic_splash_logo_light
            ),
            contentDescription = stringResource(R.string.app_name),
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxSize()
                .testTag("splash_banner_image")
        )
    }
}
