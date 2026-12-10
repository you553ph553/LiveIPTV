package com.example.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AppSettings
import com.example.data.AspectMode
import com.example.data.BufferPreset
import com.example.data.ChannelEntity
import com.example.data.IptvDatabase
import com.example.data.IptvRepository
import com.example.data.PlaylistEntity
import com.example.data.RecordingEntity
import com.example.data.RecordingProgress
import com.example.data.SettingsStore
import com.example.data.StreamRecorder
import com.example.player.PlayerHolder
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class GroupSummary(
    val name: String,
    val count: Int,
    val isFavoritesCategory: Boolean = false
)

data class ChannelsScreenState(
    val playlist: PlaylistEntity? = null,
    val favoritesOnly: Boolean = false,
    val totalCount: Int = 0,
    val channels: List<ChannelEntity> = emptyList(),
    val groups: List<GroupSummary> = emptyList(),
    val selectedGroup: String? = null,
    val searchQuery: String = ""
)

class IptvViewModel(application: Application) : AndroidViewModel(application) {

    companion object {
        const val GROUP_FAVORITES = "__FAVORITES__"
    }

    private val repository = IptvRepository(
        context = application.applicationContext,
        dao = IptvDatabase.getInstance(application).iptvDao()
    )
    private val settingsStore = SettingsStore(application.applicationContext)
    private val streamRecorder = StreamRecorder(application.applicationContext, viewModelScope)

    val playlists: StateFlow<List<PlaylistEntity>> = repository.observePlaylists()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val favoriteChannels: StateFlow<List<ChannelEntity>> = repository.observeFavoriteChannels()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val recentChannels: StateFlow<List<ChannelEntity>> = repository.observeRecentChannels()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val allChannels: StateFlow<List<ChannelEntity>> = repository.observeAllChannels()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val recordings: StateFlow<List<RecordingEntity>> = repository.observeRecordings()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val settings: StateFlow<AppSettings> = settingsStore.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppSettings())

    val recordingProgress: StateFlow<RecordingProgress?> = streamRecorder.progress

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _feedbackMessage = MutableStateFlow<String?>(null)
    val feedbackMessage: StateFlow<String?> = _feedbackMessage.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    private val _selectedGroup = MutableStateFlow<String?>(null)

    fun recordingsFolderPath(): String = streamRecorder.getRecordingsDir().absolutePath

    fun showFeedback(message: String) {
        _feedbackMessage.value = message
    }

    fun clearFeedback() {
        _feedbackMessage.value = null
    }

    fun resetChannelFilters() {
        _searchQuery.value = ""
        _selectedGroup.value = null
    }

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun setSelectedGroup(group: String?) {
        _selectedGroup.value = group
    }

    fun observeChannelsState(playlistId: Long): Flow<ChannelsScreenState> {
        return combine(
            repository.observePlaylist(playlistId),
            repository.observeChannels(playlistId),
            _searchQuery,
            _selectedGroup
        ) { playlist, channelsInPlaylist, query, selectedGroup ->
            val groupCounts = linkedMapOf<String, Int>()
            var favCount = 0
            for (ch in channelsInPlaylist) {
                groupCounts[ch.groupTitle] = (groupCounts[ch.groupTitle] ?: 0) + 1
                if (ch.isFavorite) favCount++
            }
            val groups = buildList {
                add(GroupSummary(name = "Favoris", count = favCount, isFavoritesCategory = true))
                addAll(
                    groupCounts.entries
                        .map { GroupSummary(it.key, it.value, isFavoritesCategory = false) }
                        .sortedBy { it.name.lowercase() }
                )
            }

            val activeGroup = when {
                selectedGroup == GROUP_FAVORITES -> GROUP_FAVORITES
                selectedGroup != null && groupCounts.containsKey(selectedGroup) -> selectedGroup
                else -> null
            }

            val trimmedQuery = query.trim()
            val filtered = channelsInPlaylist.filter { ch ->
                val matchesGroup = when (activeGroup) {
                    null -> true
                    GROUP_FAVORITES -> ch.isFavorite
                    else -> ch.groupTitle == activeGroup
                }
                val matchesQuery = trimmedQuery.isEmpty() ||
                    ch.name.contains(trimmedQuery, ignoreCase = true) ||
                    ch.groupTitle.contains(trimmedQuery, ignoreCase = true)
                matchesGroup && matchesQuery
            }

            ChannelsScreenState(
                playlist = playlist,
                favoritesOnly = false,
                totalCount = channelsInPlaylist.size,
                channels = filtered,
                groups = groups,
                selectedGroup = activeGroup,
                searchQuery = query
            )
        }
    }

    fun observeFavoritesState(): Flow<ChannelsScreenState> {
        return combine(
            repository.observeFavoriteChannels(),
            _searchQuery
        ) { favs, query ->
            val trimmedQuery = query.trim()
            val filtered = favs.filter { ch ->
                trimmedQuery.isEmpty() ||
                    ch.name.contains(trimmedQuery, ignoreCase = true) ||
                    ch.groupTitle.contains(trimmedQuery, ignoreCase = true)
            }
            ChannelsScreenState(
                playlist = null,
                favoritesOnly = true,
                totalCount = favs.size,
                channels = filtered,
                groups = emptyList(),
                selectedGroup = null,
                searchQuery = query
            )
        }
    }

    suspend fun getFilteredChannelsForPlayer(
        playlistId: Long,
        selectedGroup: String?,
        searchQuery: String,
        favoritesOnly: Boolean
    ): List<ChannelEntity> {
        if (favoritesOnly) {
            val favs = favoriteChannels.value
            val trimmed = searchQuery.trim()
            val filtered = favs.filter { ch ->
                trimmed.isEmpty() ||
                    ch.name.contains(trimmed, ignoreCase = true) ||
                    ch.groupTitle.contains(trimmed, ignoreCase = true)
            }
            return filtered.ifEmpty { favs }
        }
        if (playlistId <= 0L) {
            return allChannels.value
        }
        val all = repository.getChannels(playlistId)
        val trimmed = searchQuery.trim()
        val filtered = all.filter { ch ->
            val matchesGroup = when (selectedGroup) {
                null -> true
                GROUP_FAVORITES -> ch.isFavorite
                else -> ch.groupTitle == selectedGroup
            }
            val matchesQuery = trimmed.isEmpty() ||
                ch.name.contains(trimmed, ignoreCase = true) ||
                ch.groupTitle.contains(trimmed, ignoreCase = true)
            matchesGroup && matchesQuery
        }
        return filtered.ifEmpty { all }
    }

    suspend fun getLastWatchedChannel(): ChannelEntity? = repository.getLastWatchedChannel()

    fun clearRecents() {
        viewModelScope.launch {
            repository.clearRecents()
            _feedbackMessage.value = "Historique effacé"
        }
    }

    fun toggleFavorite(channel: ChannelEntity) {
        viewModelScope.launch {
            val added = repository.toggleFavorite(channel.id)
            _feedbackMessage.value = if (added) {
                "${channel.name} ajoutée aux favoris"
            } else {
                "${channel.name} retirée des favoris"
            }
        }
    }

    fun markChannelWatched(channelId: Long) {
        viewModelScope.launch {
            repository.markChannelWatched(channelId)
        }
    }

    fun toggleRecording(channel: ChannelEntity) {
        if (recordingProgress.value != null) {
            streamRecorder.stopRecording()
            _feedbackMessage.value = "Enregistrement arrêté — fichier conservé"
        } else {
            _feedbackMessage.value = "Enregistrement démarré : ${channel.name}"
            streamRecorder.startRecording(
                channel = channel,
                defaultUserAgent = settings.value.customUserAgent,
                maxDurationMinutes = settings.value.recLimitMinutes
            ) { saved, err ->
                viewModelScope.launch {
                    if (saved != null) {
                        repository.saveRecording(saved)
                        _feedbackMessage.value = if (!err.isNullOrBlank()) {
                            "Enregistrement interrompu : $err"
                        } else {
                            "Enregistrement terminé : ${saved.channelName}"
                        }
                    } else if (!err.isNullOrBlank()) {
                        _feedbackMessage.value = err
                    }
                }
            }
        }
    }

    fun deleteRecording(recording: RecordingEntity) {
        viewModelScope.launch {
            repository.deleteRecording(recording)
            _feedbackMessage.value = "Enregistrement supprimé"
        }
    }

    fun addPlaylistFromUrl(url: String, customName: String?, onSuccess: (Long) -> Unit = {}) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.addPlaylistFromUrl(url, customName)
            _isBusy.value = false
            result.onSuccess { id ->
                _feedbackMessage.value = "Liste ajoutée avec succès"
                onSuccess(id)
            }.onFailure { err ->
                _feedbackMessage.value = err.message ?: "Impossible de charger cette adresse M3U"
            }
        }
    }

    fun addPlaylistFromUri(uri: Uri, customName: String? = null, onSuccess: (Long) -> Unit = {}) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.addPlaylistFromUri(uri, customName)
            _isBusy.value = false
            result.onSuccess { id ->
                _feedbackMessage.value = "Fichier M3U importé"
                onSuccess(id)
            }.onFailure { err ->
                _feedbackMessage.value = err.message ?: "Impossible de lire ce fichier M3U"
            }
        }
    }

    fun refreshPlaylist(playlistId: Long) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.refreshPlaylist(playlistId)
            _isBusy.value = false
            result.onSuccess { count ->
                _feedbackMessage.value = "$count chaînes chargées"
            }.onFailure { err ->
                _feedbackMessage.value = err.message ?: "Échec de l'actualisation"
            }
        }
    }

    fun renamePlaylist(playlistId: Long, newName: String) {
        viewModelScope.launch {
            repository.renamePlaylist(playlistId, newName)
            _feedbackMessage.value = "Liste renommée"
        }
    }

    fun deletePlaylist(playlistId: Long) {
        viewModelScope.launch {
            repository.deletePlaylist(playlistId)
            _feedbackMessage.value = "Liste supprimée"
        }
    }

    fun setAspectMode(mode: AspectMode) {
        viewModelScope.launch { settingsStore.setAspectMode(mode) }
    }

    fun setKeepScreenOn(enabled: Boolean) {
        viewModelScope.launch { settingsStore.setKeepScreenOn(enabled) }
    }

    fun setAutoPlayNextOnError(enabled: Boolean) {
        viewModelScope.launch { settingsStore.setAutoPlayNextOnError(enabled) }
    }

    fun setOverlayTimeoutSeconds(seconds: Int) {
        viewModelScope.launch { settingsStore.setOverlayTimeoutSeconds(seconds) }
    }

    fun setCustomUserAgent(ua: String) {
        viewModelScope.launch { settingsStore.setCustomUserAgent(ua) }
    }

    fun setResumeLast(enabled: Boolean) {
        viewModelScope.launch { settingsStore.setResumeLast(enabled) }
    }

    fun setPipEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsStore.setPipEnabled(enabled) }
    }

    fun setBgAudioEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsStore.setBgAudioEnabled(enabled) }
    }

    fun setShowLogos(enabled: Boolean) {
        viewModelScope.launch { settingsStore.setShowLogos(enabled) }
    }

    fun setBufferPreset(preset: BufferPreset) {
        PlayerHolder.release(getApplication())
        viewModelScope.launch { settingsStore.setBufferPreset(preset) }
    }

    fun setMultiViewCount(count: Int) {
        viewModelScope.launch { settingsStore.setMultiViewCount(count) }
    }

    fun setRecLimitMinutes(minutes: Int) {
        viewModelScope.launch { settingsStore.setRecLimitMinutes(minutes) }
    }

    override fun onCleared() {
        streamRecorder.stopRecording()
        PlayerHolder.release(getApplication())
        super.onCleared()
    }
}
