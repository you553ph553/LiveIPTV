package com.example.ui.navigation

import kotlinx.serialization.Serializable

@Serializable
data object PlaylistsRoute

@Serializable
data object FavoritesRoute

@Serializable
data class ChannelsRoute(
    val playlistId: Long,
    val showTopNav: Boolean = false
)

@Serializable
data class PlayerRoute(
    val playlistId: Long,
    val channelId: Long,
    val selectedGroup: String? = null,
    val searchQuery: String = "",
    val favoritesOnly: Boolean = false
)

@Serializable
data class RecordingPlayerRoute(
    val title: String,
    val filePath: String
)

@Serializable
data class MultiViewRoute(
    val initialChannelId: Long = 0L,
    val count: Int = 4
)

@Serializable
data object RecordingsRoute

@Serializable
data object SettingsRoute
