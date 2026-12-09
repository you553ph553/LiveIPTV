package com.example.ui.navigation

import kotlinx.serialization.Serializable

@Serializable
data object PlaylistsRoute

@Serializable
data class ChannelsRoute(
    val playlistId: Long
)

@Serializable
data class PlayerRoute(
    val playlistId: Long,
    val channelId: Long,
    val selectedGroup: String? = null,
    val searchQuery: String = ""
)

@Serializable
data class RecordingPlayerRoute(
    val title: String,
    val filePath: String
)

@Serializable
data class MultiViewRoute(
    val initialChannelId: Long = 0L
)

@Serializable
data object RecordingsRoute

@Serializable
data object SettingsRoute
