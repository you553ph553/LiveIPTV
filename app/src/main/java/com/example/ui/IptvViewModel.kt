package com.example.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ChannelEntity
import com.example.data.IptvDatabase
import com.example.data.IptvRepository
import com.example.data.PlaylistEntity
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
    val count: Int
)

data class ChannelsScreenState(
    val playlist: PlaylistEntity? = null,
    val totalCount: Int = 0,
    val channels: List<ChannelEntity> = emptyList(),
    val groups: List<GroupSummary> = emptyList(),
    val selectedGroup: String? = null,
    val searchQuery: String = ""
)

class IptvViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = IptvRepository(
        context = application.applicationContext,
        dao = IptvDatabase.getInstance(application).iptvDao()
    )

    val playlists: StateFlow<List<PlaylistEntity>> = repository.observePlaylists()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList()
        )

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _feedbackMessage = MutableStateFlow<String?>(null)
    val feedbackMessage: StateFlow<String?> = _feedbackMessage.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    private val _selectedGroup = MutableStateFlow<String?>(null)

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
        ) { playlist, allChannels, query, selectedGroup ->
            val groupCounts = linkedMapOf<String, Int>()
            for (ch in allChannels) {
                groupCounts[ch.groupTitle] = (groupCounts[ch.groupTitle] ?: 0) + 1
            }
            val groups = groupCounts.entries.map { GroupSummary(it.key, it.value) }
                .sortedBy { it.name.lowercase() }

            val activeGroup = if (selectedGroup != null && groupCounts.containsKey(selectedGroup)) {
                selectedGroup
            } else {
                null
            }

            val trimmedQuery = query.trim()
            val filtered = allChannels.filter { ch ->
                val matchesGroup = activeGroup == null || ch.groupTitle == activeGroup
                val matchesQuery = trimmedQuery.isEmpty() ||
                    ch.name.contains(trimmedQuery, ignoreCase = true) ||
                    ch.groupTitle.contains(trimmedQuery, ignoreCase = true)
                matchesGroup && matchesQuery
            }

            ChannelsScreenState(
                playlist = playlist,
                totalCount = allChannels.size,
                channels = filtered,
                groups = groups,
                selectedGroup = activeGroup,
                searchQuery = query
            )
        }
    }

    suspend fun getFilteredChannelsForPlayer(
        playlistId: Long,
        selectedGroup: String?,
        searchQuery: String
    ): List<ChannelEntity> {
        val all = repository.getChannels(playlistId)
        val trimmed = searchQuery.trim()
        val filtered = all.filter { ch ->
            val matchesGroup = selectedGroup == null || ch.groupTitle == selectedGroup
            val matchesQuery = trimmed.isEmpty() ||
                ch.name.contains(trimmed, ignoreCase = true) ||
                ch.groupTitle.contains(trimmed, ignoreCase = true)
            matchesGroup && matchesQuery
        }
        return filtered.ifEmpty { all }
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
                _feedbackMessage.value = "Liste actualisée ($count chaînes)"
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
}
