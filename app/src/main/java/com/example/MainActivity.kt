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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.data.ChannelEntity
import com.example.data.UpdateUiState
import com.example.player.PlayerHolder
import com.example.ui.ChannelsScreenState
import com.example.ui.IptvViewModel
import com.example.ui.StartupTarget
import com.example.ui.navigation.ChannelsRoute
import com.example.ui.navigation.FavoritesRoute
import com.example.ui.navigation.MultiViewRoute
import com.example.ui.navigation.PlayerRoute
import com.example.ui.navigation.PlaylistsRoute
import com.example.ui.navigation.RecordingPlayerRoute
import com.example.ui.navigation.RecordingsRoute
import com.example.ui.navigation.SettingsRoute
import com.example.ui.screens.ChannelsScreen
import com.example.ui.screens.MultiViewScreen
import com.example.ui.screens.PlayerScreen
import com.example.ui.screens.PlaylistsScreen
import com.example.ui.screens.RecordingPlayerScreen
import com.example.ui.screens.RecordingsScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.BroadcastBlue
import com.example.ui.theme.CinemaBackground
import com.example.ui.theme.CinemaSurfaceVariant
import com.example.ui.theme.LiveIptvTheme
import com.example.ui.theme.TextPrimary
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private var isInPipState by mutableStateOf(false)
    private var pipLeaveTrigger by mutableIntStateOf(0)
    private var activeKeyEventHandler: ((KeyEvent) -> Boolean)? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            LiveIptvTheme {
                LiveIptvNavHost(
                    isInPipMode = isInPipState,
                    pipLeaveTrigger = pipLeaveTrigger,
                    onRegisterKeyHandler = { handler -> activeKeyEventHandler = handler }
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
        SplashBannerScreen()
        return
    }

    val context = LocalContext.current
    val navController = rememberNavController()
    val scope = rememberCoroutineScope()

    val startDestination: Any = remember(startupTarget) {
        when (val target = startupTarget) {
            is StartupTarget.Player -> PlayerRoute(
                playlistId = target.channel.playlistId,
                channelId = target.channel.id
            )
            else -> PlaylistsRoute
        }
    }

    var multiLauncherInitialChannelId by remember { mutableStateOf<Long?>(null) }
    var openUpdateDialogPending by remember { mutableStateOf(false) }
    val globalUpdateState by viewModel.updateState.collectAsStateWithLifecycle()
    val availableUpdateTag = (globalUpdateState as? UpdateUiState.Available)?.release?.tagName
    var screenKeyHandler by remember { mutableStateOf<((KeyEvent) -> Boolean)?>(null) }
    val isModalOpen = multiLauncherInitialChannelId != null

    DisposableEffect(screenKeyHandler, isModalOpen) {
        onRegisterKeyHandler(if (isModalOpen) null else screenKeyHandler)
        onDispose { onRegisterKeyHandler(null) }
    }

    fun navigateTopTab(route: Any) {
        navController.navigate(route) {
            popUpTo<PlaylistsRoute> { inclusive = false }
            launchSingleTop = true
        }
    }

    fun navigateToChannelsGrid() {
        val activePlaylistId = viewModel.recentChannels.value.firstOrNull()?.playlistId
            ?: viewModel.firstChannel.value?.playlistId
            ?: viewModel.playlists.value.firstOrNull()?.id
            ?: 0L
        viewModel.resetChannelFilters()
        if (activePlaylistId > 0L) {
            navigateTopTab(ChannelsRoute(playlistId = activePlaylistId, showTopNav = true))
        } else {
            navigateTopTab(FavoritesRoute)
        }
    }

    fun requestMultiView(initialChannelId: Long = 0L) {
        scope.launch {
            val seed = viewModel.getMultiViewSeedChannels(initialChannelId, 1)
            if (seed.isEmpty()) {
                viewModel.showFeedback("Ajoutez d'abord une liste ou des favoris")
            } else {
                multiLauncherInitialChannelId = initialChannelId
            }
        }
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

            PlaylistsScreen(
                playlists = playlists,
                favoriteChannels = favoriteChannels,
                recentChannels = recentChannels,
                firstChannel = firstChannel,
                showLogos = settings.showLogos,
                isBusy = isBusy,
                feedbackMessage = feedbackMessage,
                onClearFeedback = viewModel::clearFeedback,
                onNavigateChannels = { navigateToChannelsGrid() },
                onNavigateFavorites = {
                    viewModel.resetChannelFilters()
                    navigateTopTab(FavoritesRoute)
                },
                onNavigateMultiView = { requestMultiView(0L) },
                onNavigateRecordings = { navigateTopTab(RecordingsRoute) },
                onNavigateSettings = { navigateTopTab(SettingsRoute) },
                onAddUrl = { url, name -> viewModel.addPlaylistFromUrl(url, name) },
                onAddFileUri = { uri -> viewModel.addPlaylistFromUri(uri) },
                onOpenPlaylist = { playlist ->
                    viewModel.resetChannelFilters()
                    navController.navigate(ChannelsRoute(playlistId = playlist.id))
                },
                onPlayChannel = { channel ->
                    navController.navigate(
                        PlayerRoute(
                            playlistId = channel.playlistId,
                            channelId = channel.id
                        )
                    )
                },
                onRefreshPlaylist = { playlist -> viewModel.refreshPlaylist(playlist.id) },
                onRenamePlaylist = { playlist, newName -> viewModel.renamePlaylist(playlist.id, newName) },
                onDeletePlaylist = { playlist -> viewModel.deletePlaylist(playlist.id) },
                updateBadgeTag = availableUpdateTag,
                onClickUpdateBadge = {
                    openUpdateDialogPending = true
                    navigateTopTab(SettingsRoute)
                }
            )
        }

        composable<FavoritesRoute> {
            val state by remember {
                viewModel.observeFavoritesState()
            }.collectAsStateWithLifecycle(initialValue = ChannelsScreenState(favoritesOnly = true))
            val settings by viewModel.settings.collectAsStateWithLifecycle()
            val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
            val feedbackMessage by viewModel.feedbackMessage.collectAsStateWithLifecycle()

            ChannelsScreen(
                state = state,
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
                onNavigateMultiView = { requestMultiView(0L) },
                onNavigateRecordings = { navigateTopTab(RecordingsRoute) },
                onNavigateSettings = { navigateTopTab(SettingsRoute) },
                onSearchChange = viewModel::setSearchQuery,
                onSelectGroup = viewModel::setSelectedGroup,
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
                onOpenMultiViewChannel = { channel -> requestMultiView(channel.id) },
                updateBadgeTag = availableUpdateTag,
                onClickUpdateBadge = {
                    openUpdateDialogPending = true
                    navigateTopTab(SettingsRoute)
                }
            )
        }

        composable<ChannelsRoute> { backStackEntry ->
            val route = backStackEntry.toRoute<ChannelsRoute>()
            val state by remember(route.playlistId) {
                viewModel.observeChannelsState(route.playlistId)
            }.collectAsStateWithLifecycle(initialValue = ChannelsScreenState())
            val settings by viewModel.settings.collectAsStateWithLifecycle()
            val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
            val feedbackMessage by viewModel.feedbackMessage.collectAsStateWithLifecycle()

            ChannelsScreen(
                state = state,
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
                onNavigateMultiView = { requestMultiView(0L) },
                onNavigateRecordings = { navigateTopTab(RecordingsRoute) },
                onNavigateSettings = { navigateTopTab(SettingsRoute) },
                onSearchChange = viewModel::setSearchQuery,
                onSelectGroup = viewModel::setSelectedGroup,
                onRefresh = { viewModel.refreshPlaylist(route.playlistId) },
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
                onOpenMultiViewChannel = { channel -> requestMultiView(channel.id) },
                updateBadgeTag = availableUpdateTag,
                onClickUpdateBadge = {
                    openUpdateDialogPending = true
                    navigateTopTab(SettingsRoute)
                }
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
                    onOpenMultiView = { chId -> requestMultiView(chId) },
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

        composable<MultiViewRoute> { backStackEntry ->
            val route = backStackEntry.toRoute<MultiViewRoute>()
            var seedChannels by remember(route.initialChannelId, route.count) {
                mutableStateOf<List<ChannelEntity>>(emptyList())
            }
            LaunchedEffect(route.initialChannelId, route.count) {
                seedChannels = viewModel.getMultiViewSeedChannels(route.initialChannelId, route.count)
            }
            val settings by viewModel.settings.collectAsStateWithLifecycle()

            MultiViewScreen(
                initialSeedChannels = seedChannels,
                initialChannelId = route.initialChannelId,
                windowCount = route.count,
                settings = settings,
                onSearchChannels = { q -> viewModel.searchChannelsForPicker(q) },
                onRegisterKeyHandler = { handler -> screenKeyHandler = handler },
                onOpenFullscreen = { ch ->
                    navController.navigate(
                        PlayerRoute(
                            playlistId = ch.playlistId,
                            channelId = ch.id
                        )
                    ) {
                        popUpTo<MultiViewRoute> { inclusive = true }
                    }
                },
                onBack = { navController.popBackStack() }
            )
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
                onNavigateMultiView = { requestMultiView(0L) },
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
            val settings by viewModel.settings.collectAsStateWithLifecycle()
            val updateState by viewModel.updateState.collectAsStateWithLifecycle()
            val feedbackMessage by viewModel.feedbackMessage.collectAsStateWithLifecycle()

            SettingsScreen(
                settings = settings,
                updateState = updateState,
                recordingsPath = viewModel.recordingsFolderPath(),
                feedbackMessage = feedbackMessage,
                onClearFeedback = viewModel::clearFeedback,
                onNavigateHome = { navigateTopTab(PlaylistsRoute) },
                onNavigateChannels = { navigateToChannelsGrid() },
                onNavigateFavorites = {
                    viewModel.resetChannelFilters()
                    navigateTopTab(FavoritesRoute)
                },
                onNavigateMultiView = { requestMultiView(0L) },
                onNavigateRecordings = { navigateTopTab(RecordingsRoute) },
                onResumeLastChange = viewModel::setResumeLast,
                onPipEnabledChange = viewModel::setPipEnabled,
                onBgAudioEnabledChange = viewModel::setBgAudioEnabled,
                onShowLogosChange = viewModel::setShowLogos,
                onBufferPresetChange = viewModel::setBufferPreset,
                onMultiViewCountChange = viewModel::setMultiViewCount,
                onRecLimitMinutesChange = viewModel::setRecLimitMinutes,
                onClearRecents = viewModel::clearRecents,
                onAspectModeChange = viewModel::setAspectMode,
                onKeepScreenOnChange = viewModel::setKeepScreenOn,
                onAutoPlayNextChange = viewModel::setAutoPlayNextOnError,
                onOverlayTimeoutChange = viewModel::setOverlayTimeoutSeconds,
                onUserAgentChange = viewModel::setCustomUserAgent,
                onGithubRepoChange = viewModel::setGithubRepo,
                onCheckUpdates = { viewModel.checkForUpdates(silent = false) },
                onDownloadAndInstallUpdate = viewModel::downloadAndInstallUpdate,
                onOpenInstallPermission = viewModel::openInstallPermissionSettings,
                onRetryInstallUpdate = viewModel::retryInstallDownloadedApk,
                onDismissUpdateDialog = viewModel::resetUpdateState,
                autoOpenUpdateDialog = openUpdateDialogPending,
                onConsumeAutoOpenUpdate = { openUpdateDialogPending = false }
            )
        }
    }

    multiLauncherInitialChannelId?.let { initialChId ->
        val options = listOf(
            2 to "2 fenêtres (côte à côte)",
            3 to "3 fenêtres",
            4 to "4 fenêtres (2 × 2)"
        )
        AlertDialog(
            onDismissRequest = { multiLauncherInitialChannelId = null },
            title = { Text(stringResource(R.string.multi_view_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    options.forEach { (count, label) ->
                        Surface(
                            onClick = {
                                multiLauncherInitialChannelId = null
                                PlayerHolder.release(context)
                                viewModel.setMultiViewCount(count)
                                navController.navigate(
                                    MultiViewRoute(
                                        initialChannelId = initialChId,
                                        count = count
                                    )
                                )
                            },
                            shape = RoundedCornerShape(10.dp),
                            color = CinemaSurfaceVariant,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("multi_option_$count")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.GridView,
                                    contentDescription = null,
                                    tint = BroadcastBlue
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = TextPrimary
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { multiLauncherInitialChannelId = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }
}

@Composable
private fun SplashBannerScreen() {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxSize()
            .background(Color.White)
            .testTag("splash_screen")
    ) {
        Image(
            painter = painterResource(R.drawable.img_splash_hd_1797618395277),
            contentDescription = stringResource(R.string.app_name),
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxSize()
                .testTag("splash_banner_image")
        )
    }
}
