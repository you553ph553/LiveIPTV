package com.example

import android.content.res.Configuration
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.data.ChannelEntity
import com.example.ui.ChannelsScreenState
import com.example.ui.IptvViewModel
import com.example.ui.navigation.ChannelsRoute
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
import com.example.ui.theme.LiveIptvTheme

class MainActivity : ComponentActivity() {

    private var isInPipState by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            LiveIptvTheme {
                LiveIptvNavHost(isInPipMode = isInPipState)
            }
        }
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
    viewModel: IptvViewModel = viewModel()
) {
    val navController = rememberNavController()
    val playlists by viewModel.playlists.collectAsStateWithLifecycle()
    val favoriteChannels by viewModel.favoriteChannels.collectAsStateWithLifecycle()
    val recentChannels by viewModel.recentChannels.collectAsStateWithLifecycle()
    val allChannels by viewModel.allChannels.collectAsStateWithLifecycle()
    val recordings by viewModel.recordings.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val recordingProgress by viewModel.recordingProgress.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
    val feedbackMessage by viewModel.feedbackMessage.collectAsStateWithLifecycle()

    fun navigateTopTab(route: Any) {
        navController.navigate(route) {
            popUpTo(PlaylistsRoute) { inclusive = false }
            launchSingleTop = true
        }
    }

    NavHost(
        navController = navController,
        startDestination = PlaylistsRoute
    ) {
        composable<PlaylistsRoute> {
            PlaylistsScreen(
                playlists = playlists,
                favoriteChannels = favoriteChannels,
                recentChannels = recentChannels,
                allChannels = allChannels,
                isBusy = isBusy,
                feedbackMessage = feedbackMessage,
                onClearFeedback = viewModel::clearFeedback,
                onNavigateRecordings = { navigateTopTab(RecordingsRoute) },
                onNavigateMultiView = { navController.navigate(MultiViewRoute()) },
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
                onDeletePlaylist = { playlist -> viewModel.deletePlaylist(playlist.id) }
            )
        }

        composable<ChannelsRoute> { backStackEntry ->
            val route = backStackEntry.toRoute<ChannelsRoute>()
            val state by remember(route.playlistId) {
                viewModel.observeChannelsState(route.playlistId)
            }.collectAsStateWithLifecycle(initialValue = ChannelsScreenState())

            ChannelsScreen(
                state = state,
                isBusy = isBusy,
                feedbackMessage = feedbackMessage,
                onClearFeedback = viewModel::clearFeedback,
                onBack = { navController.popBackStack() },
                onSearchChange = viewModel::setSearchQuery,
                onSelectGroup = viewModel::setSelectedGroup,
                onRefresh = { viewModel.refreshPlaylist(route.playlistId) },
                onOpenChannel = { channel ->
                    navController.navigate(
                        PlayerRoute(
                            playlistId = route.playlistId,
                            channelId = channel.id,
                            selectedGroup = state.selectedGroup,
                            searchQuery = state.searchQuery
                        )
                    )
                },
                onToggleFavorite = viewModel::toggleFavorite,
                onStartRecording = viewModel::toggleRecording
            )
        }

        composable<PlayerRoute> { backStackEntry ->
            val route = backStackEntry.toRoute<PlayerRoute>()
            var playerChannels by remember(route.playlistId, route.selectedGroup, route.searchQuery) {
                mutableStateOf<List<ChannelEntity>>(emptyList())
            }

            LaunchedEffect(route.playlistId, route.selectedGroup, route.searchQuery, favoriteChannels) {
                playerChannels = viewModel.getFilteredChannelsForPlayer(
                    playlistId = route.playlistId,
                    selectedGroup = route.selectedGroup,
                    searchQuery = route.searchQuery
                )
            }

            if (playerChannels.isNotEmpty()) {
                PlayerScreen(
                    channels = playerChannels,
                    initialChannelId = route.channelId,
                    settings = settings,
                    recordingProgress = recordingProgress,
                    isInPipMode = isInPipMode,
                    onMarkWatched = viewModel::markChannelWatched,
                    onToggleFavorite = viewModel::toggleFavorite,
                    onToggleRecording = viewModel::toggleRecording,
                    onOpenMultiView = { chId ->
                        navController.navigate(MultiViewRoute(initialChannelId = chId))
                    },
                    onBack = { navController.popBackStack() }
                )
            }
        }

        composable<MultiViewRoute> { backStackEntry ->
            val route = backStackEntry.toRoute<MultiViewRoute>()
            MultiViewScreen(
                allChannels = allChannels,
                initialChannelId = route.initialChannelId,
                settings = settings,
                onBack = { navController.popBackStack() }
            )
        }

        composable<RecordingsRoute> {
            RecordingsScreen(
                recordings = recordings,
                recordingsPath = viewModel.recordingsFolderPath(),
                feedbackMessage = feedbackMessage,
                onClearFeedback = viewModel::clearFeedback,
                onNavigateHome = { navigateTopTab(PlaylistsRoute) },
                onNavigateMultiView = { navController.navigate(MultiViewRoute()) },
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
            RecordingPlayerScreen(
                title = route.title,
                filePath = route.filePath,
                settings = settings,
                onBack = { navController.popBackStack() }
            )
        }

        composable<SettingsRoute> {
            SettingsScreen(
                settings = settings,
                onNavigateHome = { navigateTopTab(PlaylistsRoute) },
                onNavigateRecordings = { navigateTopTab(RecordingsRoute) },
                onNavigateMultiView = { navController.navigate(MultiViewRoute()) },
                onAspectModeChange = viewModel::setAspectMode,
                onKeepScreenOnChange = viewModel::setKeepScreenOn,
                onAutoPlayNextChange = viewModel::setAutoPlayNextOnError,
                onOverlayTimeoutChange = viewModel::setOverlayTimeoutSeconds,
                onUserAgentChange = viewModel::setCustomUserAgent
            )
        }
    }
}
