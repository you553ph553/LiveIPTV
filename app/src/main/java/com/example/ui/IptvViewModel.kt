package com.example.ui

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.BuildConfig
import com.example.data.AppSettings
import com.example.data.AspectMode
import com.example.data.BufferPreset
import com.example.data.ChannelEntity
import com.example.data.GitHubUpdateManager
import com.example.data.InstallLaunchStatus
import com.example.data.IptvDatabase
import com.example.data.IptvRepository
import com.example.data.PlaylistEntity
import com.example.data.RecordingEntity
import com.example.data.RecordingProgress
import com.example.data.SettingsStore
import com.example.data.StreamRecorder
import com.example.data.UpdateUiState
import com.example.player.PlayerHolder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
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

sealed interface StartupTarget {
    data object Loading : StartupTarget
    data object Home : StartupTarget
    data class Player(val channel: ChannelEntity) : StartupTarget
}

private data class ChannelGroupBucket(
    val channels: List<ChannelEntity>,
    val groups: List<GroupSummary>,
    val validGroupNames: Set<String>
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

    val firstChannel: StateFlow<ChannelEntity?> = repository.observeFirstChannel()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val hasChannels: StateFlow<Boolean> = repository.observeHasChannels()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    val recordings: StateFlow<List<RecordingEntity>> = repository.observeRecordings()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val settings: StateFlow<AppSettings> = settingsStore.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppSettings())

    val recordingProgress: StateFlow<RecordingProgress?> = streamRecorder.progress

    private val _startupTarget = MutableStateFlow<StartupTarget>(StartupTarget.Loading)
    val startupTarget: StateFlow<StartupTarget> = _startupTarget.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _feedbackMessage = MutableStateFlow<String?>(null)
    val feedbackMessage: StateFlow<String?> = _feedbackMessage.asStateFlow()

    private val _updateState = MutableStateFlow<UpdateUiState>(UpdateUiState.Idle)
    val updateState: StateFlow<UpdateUiState> = _updateState.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    private val _selectedGroup = MutableStateFlow<String?>(null)

    init {
        viewModelScope.launch(Dispatchers.IO) {
            repository.ensureDefaultPlaylistSeeded(settingsStore)
            val prefs = runCatching { settingsStore.settingsFlow.first() }.getOrDefault(AppSettings())
            val targetChannel = if (prefs.resumeLast) {
                repository.getLastWatchedChannel() ?: repository.getFirstChannel()
            } else {
                null
            }
            _startupTarget.value = if (targetChannel != null) {
                StartupTarget.Player(targetChannel)
            } else {
                StartupTarget.Home
            }
            if (prefs.githubRepo.isNotBlank()) {
                kotlinx.coroutines.delay(4_000L)
                checkForUpdates(silent = true, repoOverride = prefs.githubRepo)
            }
        }
    }

    fun checkForUpdates(silent: Boolean = false, repoOverride: String? = null) {
        val currentState = _updateState.value
        if (currentState is UpdateUiState.Checking || currentState is UpdateUiState.Downloading) {
            return
        }
        val repo = (repoOverride ?: settings.value.githubRepo)
            .trim()
            .ifBlank { GitHubUpdateManager.DEFAULT_GITHUB_REPO }
        viewModelScope.launch {
            if (!silent) {
                _updateState.value = UpdateUiState.Checking
            }
            val result = GitHubUpdateManager.fetchLatestRelease(repo)
            result.onSuccess { release ->
                val currentVer = BuildConfig.VERSION_NAME
                if (GitHubUpdateManager.isRemoteVersionNewer(release.versionName, currentVer)) {
                    _updateState.value = UpdateUiState.Available(release, currentVer)
                    if (silent) {
                        _feedbackMessage.value = "Nouvelle mise à jour ${release.tagName} disponible dans Réglages"
                    }
                } else if (!silent) {
                    _updateState.value = UpdateUiState.UpToDate(currentVer, release.tagName)
                }
            }.onFailure { err ->
                if (!silent) {
                    _updateState.value = UpdateUiState.Error(
                        err.message ?: "Impossible de vérifier les mises à jour GitHub"
                    )
                }
            }
        }
    }

    fun downloadAndInstallUpdate(hostContext: Context? = null) {
        val launcherCtx = hostContext ?: getApplication()
        val available = _updateState.value as? UpdateUiState.Available
            ?: (_updateState.value as? UpdateUiState.ReadyToInstall)?.let {
                viewModelScope.launch {
                    launchApkInstall(launcherCtx, it.release, it.apkFile)
                }
                return
            }
            ?: return

        val release = available.release
        viewModelScope.launch {
            _updateState.value = UpdateUiState.Downloading(release, 0f, 0f, release.apkSizeBytes / (1024f * 1024f))
            val result = GitHubUpdateManager.downloadReleaseApk(getApplication(), release) { progress, dlMb, totalMb ->
                _updateState.value = UpdateUiState.Downloading(release, progress, dlMb, totalMb)
            }
            result.onSuccess { file ->
                launchApkInstall(launcherCtx, release, file)
            }.onFailure { err ->
                _updateState.value = UpdateUiState.Error(
                    err.message ?: "Échec du téléchargement de la mise à jour"
                )
            }
        }
    }

    fun retryInstallDownloadedApk(hostContext: Context? = null) {
        val launcherCtx = hostContext ?: getApplication()
        when (val st = _updateState.value) {
            is UpdateUiState.NeedsInstallPermission -> viewModelScope.launch {
                launchApkInstall(launcherCtx, st.release, st.apkFile)
            }
            is UpdateUiState.ReadyToInstall -> viewModelScope.launch {
                launchApkInstall(launcherCtx, st.release, st.apkFile)
            }
            else -> Unit
        }
    }

    fun openInstallPermissionSettings(hostContext: Context? = null) {
        GitHubUpdateManager.openInstallPermissionSettings(hostContext ?: getApplication())
    }

    private suspend fun launchApkInstall(
        hostContext: Context,
        release: com.example.data.GitHubReleaseInfo,
        apkFile: java.io.File
    ) {
        val result = GitHubUpdateManager.launchApkInstaller(
            context = hostContext,
            apkFile = apkFile
        ) { postError ->
            if (!postError.isNullOrBlank()) {
                _updateState.value = UpdateUiState.Error(postError)
            }
        }
        when (result.status) {
            InstallLaunchStatus.LAUNCHED -> {
                _updateState.value = UpdateUiState.ReadyToInstall(release, apkFile)
            }
            InstallLaunchStatus.NEEDS_PERMISSION -> {
                _updateState.value = UpdateUiState.NeedsInstallPermission(release, apkFile)
            }
            InstallLaunchStatus.FAILED -> {
                _updateState.value = UpdateUiState.Error(
                    result.errorMessage ?: "Impossible d'ouvrir l'installateur Android."
                )
            }
        }
    }

    fun resetUpdateState() {
        if (_updateState.value !is UpdateUiState.Downloading) {
            _updateState.value = UpdateUiState.Idle
        }
    }

    fun setGithubRepo(repo: String) {
        viewModelScope.launch {
            settingsStore.setGithubRepo(repo)
            val normalized = GitHubUpdateManager.normalizeRepoSlug(repo)
            if (normalized.isNotEmpty()) {
                checkForUpdates(silent = false, repoOverride = normalized)
            } else {
                _feedbackMessage.value = "Format invalide : utilisez utilisateur/depot"
            }
        }
    }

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
        val groupedChannelsFlow = repository.observeChannels(playlistId)
            .distinctUntilChanged()
            .map { channelsInPlaylist ->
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
                ChannelGroupBucket(
                    channels = channelsInPlaylist,
                    groups = groups,
                    validGroupNames = groupCounts.keys
                )
            }

        return combine(
            repository.observePlaylist(playlistId),
            groupedChannelsFlow,
            _searchQuery,
            _selectedGroup
        ) { playlist, bucket, query, selectedGroup ->
            val activeGroup = when {
                selectedGroup == GROUP_FAVORITES -> GROUP_FAVORITES
                selectedGroup != null && bucket.validGroupNames.contains(selectedGroup) -> selectedGroup
                else -> null
            }

            val trimmedQuery = query.trim()
            val filtered = if (activeGroup == null && trimmedQuery.isEmpty()) {
                bucket.channels
            } else {
                bucket.channels.filter { ch ->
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
            }

            ChannelsScreenState(
                playlist = playlist,
                favoritesOnly = false,
                totalCount = bucket.channels.size,
                channels = filtered,
                groups = bucket.groups,
                selectedGroup = activeGroup,
                searchQuery = query
            )
        }.flowOn(Dispatchers.Default)
    }

    fun observeFavoritesState(): Flow<ChannelsScreenState> {
        return combine(
            repository.observeFavoriteChannels().distinctUntilChanged(),
            _searchQuery
        ) { favs, query ->
            val trimmedQuery = query.trim()
            val filtered = if (trimmedQuery.isEmpty()) {
                favs
            } else {
                favs.filter { ch ->
                    ch.name.contains(trimmedQuery, ignoreCase = true) ||
                        ch.groupTitle.contains(trimmedQuery, ignoreCase = true)
                }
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
        }.flowOn(Dispatchers.Default)
    }

    suspend fun getChannelById(channelId: Long): ChannelEntity? = repository.getChannelById(channelId)

    suspend fun getFilteredChannelsForPlayer(
        playlistId: Long,
        selectedGroup: String?,
        searchQuery: String,
        favoritesOnly: Boolean
    ): List<ChannelEntity> = kotlinx.coroutines.withContext(Dispatchers.Default) {
        if (favoritesOnly) {
            val favs = favoriteChannels.value
            val trimmed = searchQuery.trim()
            if (trimmed.isEmpty()) return@withContext favs
            val filtered = favs.filter { ch ->
                ch.name.contains(trimmed, ignoreCase = true) ||
                    ch.groupTitle.contains(trimmed, ignoreCase = true)
            }
            return@withContext filtered.ifEmpty { favs }
        }
        if (playlistId <= 0L) {
            return@withContext favoriteChannels.value
        }
        val all = repository.getChannels(playlistId)
        val trimmed = searchQuery.trim()
        if (selectedGroup == null && trimmed.isEmpty()) {
            return@withContext all
        }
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
        filtered.ifEmpty { all }
    }

    suspend fun getMultiViewSeedChannels(initialChannelId: Long, count: Int): List<ChannelEntity> =
        repository.getMultiViewSeedChannels(initialChannelId, count)

    suspend fun searchChannelsForPicker(query: String, limit: Int = 120): List<ChannelEntity> =
        repository.searchChannels(query, limit)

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
