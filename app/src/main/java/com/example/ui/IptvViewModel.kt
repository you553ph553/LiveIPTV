package com.example.ui

import android.app.Application
import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.compose.runtime.Immutable
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.paging.PagingData
import androidx.paging.cachedIn
import com.example.BuildConfig
import com.example.CrashDiagnostics
import com.example.data.AppSettings
import com.example.data.AspectMode
import com.example.data.BufferPreset
import com.example.data.ChannelEntity
import com.example.data.GitHubUpdateManager
import com.example.data.GoogleProfileHelper
import com.example.data.InstallLaunchStatus
import com.example.data.IptvDatabase
import com.example.data.IptvRepository
import com.example.data.MarocBouquetBuilder
import com.example.data.MarocBouquetEntry
import com.example.data.PlaylistEntity
import com.example.data.RecordingEntity
import com.example.data.RecordingProgress
import com.example.data.SettingsStore
import com.example.data.SnrtChannels
import com.example.data.StreamRecorder
import com.example.data.ThemeMode
import com.example.data.UpdateUiState
import com.example.player.PlayerHolder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Immutable
data class GroupSummary(
    val name: String,
    val count: Int,
    val isFavoritesCategory: Boolean = false
)

@Immutable
data class ChannelsScreenState(
    val playlist: PlaylistEntity? = null,
    val favoritesOnly: Boolean = false,
    val totalCount: Int = 0,
    val filteredCount: Int = 0,
    val groups: List<GroupSummary> = emptyList(),
    val selectedGroup: String? = null,
    val searchQuery: String = "",
    val errorMessage: String? = null
)

sealed interface StartupTarget {
    data object Loading : StartupTarget
    data object Home : StartupTarget
    data class Player(val channel: ChannelEntity) : StartupTarget
}

private data class ChannelFilterParams(
    val query: String,
    val selectedGroup: String?,
    val retryTick: Int
)

private data class PagedChannelsKey(
    val playlistId: Long,
    val query: String,
    val selectedGroup: String?,
    val retryTick: Int
)

private data class ChannelMetaPayload(
    val filteredCount: Int,
    val totalCount: Int,
    val groups: List<GroupSummary>,
    val validGroupNames: Set<String>
)

@OptIn(ExperimentalCoroutinesApi::class)
class IptvViewModel(application: Application) : AndroidViewModel(application) {

    companion object {
        private const val TAG = "LiveIPTV"
        const val GROUP_FAVORITES = "__FAVORITES__"
        private const val MAX_PLAYER_CHANNELS = 2_000
    }

    private val repository = IptvRepository(
        context = application.applicationContext,
        dao = IptvDatabase.getInstance(application).iptvDao()
    )
    private val settingsStore = SettingsStore(application.applicationContext)
    private val streamRecorder = StreamRecorder(application.applicationContext, viewModelScope)

    val playlists: StateFlow<List<PlaylistEntity>> = repository.observePlaylists()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val allChannelCount: StateFlow<Int> = repository.observeAllChannelCount()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    val favoriteChannels: StateFlow<List<ChannelEntity>> = repository.observeFavoriteChannels()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val recentChannels: StateFlow<List<ChannelEntity>> = repository.observeRecentChannels()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val firstChannel: StateFlow<ChannelEntity?> = repository.observeFirstChannel()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val homeChannelsPreview: StateFlow<List<ChannelEntity>> = repository.observeAllFilteredChannels(
        groupFilter = null,
        favoritesOnly = false,
        query = "",
        limit = 24
    ).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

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

    private val _showUpdateDialog = MutableStateFlow(false)
    val showUpdateDialog: StateFlow<Boolean> = _showUpdateDialog.asStateFlow()

    private var dismissedUpdateTag: String? = null

    private val _snrtChannels = MutableStateFlow<List<SnrtChannels.SnrtChannel>>(SnrtChannels.DEFAULT_CHANNELS)
    val snrtChannels: StateFlow<List<SnrtChannels.SnrtChannel>> = _snrtChannels.asStateFlow()

    private val marocDbChannels: Flow<List<ChannelEntity>> = repository.observeAllFilteredChannels(
        groupFilter = SnrtChannels.GROUP_NAME,
        favoritesOnly = false,
        query = "",
        limit = 80
    )

    val marocBouquet: StateFlow<List<MarocBouquetEntry>> = combine(
        _snrtChannels,
        marocDbChannels
    ) { snrtList, dbList ->
        MarocBouquetBuilder.build(snrtList, dbList)
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        MarocBouquetBuilder.build(SnrtChannels.DEFAULT_CHANNELS, emptyList())
    )

    private val _snrtConfigSource = MutableStateFlow("local")
    val snrtConfigSource: StateFlow<String> = _snrtConfigSource.asStateFlow()

    private val _snrtRefreshing = MutableStateFlow(false)
    val snrtRefreshing: StateFlow<Boolean> = _snrtRefreshing.asStateFlow()

    private val _snrtStatusMessage = MutableStateFlow<String?>(null)
    val snrtStatusMessage: StateFlow<String?> = _snrtStatusMessage.asStateFlow()

    private val _snrtPlaylistId = MutableStateFlow(0L)
    val snrtPlaylistId: StateFlow<Long> = _snrtPlaylistId.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    private val _selectedGroup = MutableStateFlow<String?>(null)
    private val _activeChannelsPlaylistId = MutableStateFlow(IptvRepository.ALL_PLAYLISTS_ID)
    private val _channelsRetryTick = MutableStateFlow(0)

    val pagedChannels: Flow<PagingData<ChannelEntity>> = combine(
        _activeChannelsPlaylistId,
        _searchQuery,
        _selectedGroup,
        _channelsRetryTick
    ) { playlistId, query, group, retryTick ->
        PagedChannelsKey(
            playlistId = playlistId,
            query = query.trim(),
            selectedGroup = group,
            retryTick = retryTick
        )
    }.distinctUntilChanged()
        .flatMapLatest { key ->
            val favoritesOnly = key.selectedGroup == GROUP_FAVORITES
            val sqlGroup = if (favoritesOnly) null else key.selectedGroup
            CrashDiagnostics.logChannelsStep(
                context = getApplication(),
                step = "vm_pagedChannels_query playlistId=${key.playlistId} favOnly=$favoritesOnly " +
                    "hasGroup=${sqlGroup != null} hasQuery=${key.query.isNotEmpty()} retryTick=${key.retryTick}"
            )
            if (key.playlistId <= 0L) {
                repository.pagedAllFilteredChannels(
                    groupFilter = sqlGroup,
                    favoritesOnly = favoritesOnly,
                    query = key.query
                )
            } else {
                repository.pagedFilteredChannels(
                    playlistId = key.playlistId,
                    groupFilter = sqlGroup,
                    favoritesOnly = favoritesOnly,
                    query = key.query
                )
            }
        }
        .flowOn(Dispatchers.IO)
        .cachedIn(viewModelScope)

    val pagedFavoriteChannels: Flow<PagingData<ChannelEntity>> = combine(
        _searchQuery,
        _channelsRetryTick
    ) { query, retryTick ->
        query.trim() to retryTick
    }.distinctUntilChanged()
        .flatMapLatest { (query, _) ->
            repository.pagedFilteredFavoriteChannels(query)
        }
        .flowOn(Dispatchers.IO)
        .cachedIn(viewModelScope)

    init {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                repository.ensureDefaultPlaylistSeeded(settingsStore)
                val (loadedSnrt, source) = SnrtChannels.loadChannels(getApplication())
                _snrtChannels.value = loadedSnrt
                _snrtConfigSource.value = source
                _snrtPlaylistId.value = repository.ensureSnrtPlaylistSeeded()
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
                GitHubUpdateManager.cleanupOldUpdates(getApplication())
                kotlinx.coroutines.delay(2_500L)
                checkForUpdates(silent = true)
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                Log.e(TAG, "Error during startup initialization", t)
                _startupTarget.value = StartupTarget.Home
            }
        }
    }

    fun refreshSnrtConfig() {
        if (_snrtRefreshing.value) return
        viewModelScope.launch {
            _snrtRefreshing.value = true
            val result = SnrtChannels.refreshConfigFromRemote(getApplication())
            _snrtChannels.value = result.channels
            _snrtConfigSource.value = result.source
            _snrtStatusMessage.value = result.message
            _snrtPlaylistId.value = repository.syncSnrtPlaylistChannels(result.channels)
            _snrtRefreshing.value = false
            _feedbackMessage.value = result.message
        }
    }

    fun refreshAllPlaylists() {
        if (_isBusy.value) return
        viewModelScope.launch {
            _isBusy.value = true
            var refreshed = 0
            val currentPlaylists = playlists.value
            for (p in currentPlaylists) {
                if (p.source == SnrtChannels.PLAYLIST_SOURCE) {
                    val result = SnrtChannels.refreshConfigFromRemote(getApplication())
                    _snrtChannels.value = result.channels
                    _snrtConfigSource.value = result.source
                    _snrtPlaylistId.value = repository.syncSnrtPlaylistChannels(result.channels)
                    refreshed++
                } else if (!p.isLocalFile && p.source.startsWith("http", ignoreCase = true)) {
                    val res = repository.refreshPlaylist(p.id)
                    if (res.isSuccess) refreshed++
                }
            }
            _isBusy.value = false
            _feedbackMessage.value = if (refreshed > 0) {
                "Listes actualisées ($refreshed source${if (refreshed > 1) "s" else ""})"
            } else {
                "Toutes les chaînes sont à jour"
            }
        }
    }

    fun openSnrtChannel(
        channel: SnrtChannels.SnrtChannel,
        onReady: (playlistId: Long, channelId: Long) -> Unit
    ) {
        viewModelScope.launch {
            val pid = if (_snrtPlaylistId.value > 0L) {
                _snrtPlaylistId.value
            } else {
                repository.ensureSnrtPlaylistSeeded().also { _snrtPlaylistId.value = it }
            }
            var entities = repository.getSnrtPlaylistChannels()
            if (entities.isEmpty()) {
                val syncedPid = repository.syncSnrtPlaylistChannels(_snrtChannels.value)
                _snrtPlaylistId.value = syncedPid
                entities = repository.getSnrtPlaylistChannels()
            }
            val matched = entities.firstOrNull {
                it.streamUrl.equals(channel.baseUrl, ignoreCase = true) ||
                    it.name.equals(channel.name, ignoreCase = true) ||
                    it.streamUrl.contains(channel.streamId, ignoreCase = true)
            } ?: entities.firstOrNull()

            if (matched != null) {
                onReady(matched.playlistId, matched.id)
            } else {
                _feedbackMessage.value = "Impossible d'ouvrir ${channel.name}"
            }
        }
    }

    fun openUpdateDialog(forceCheck: Boolean = false) {
        _showUpdateDialog.value = true
        val st = _updateState.value
        val hasActionableUpdate = st is UpdateUiState.Available ||
            st is UpdateUiState.Downloading ||
            st is UpdateUiState.ReadyToInstall ||
            st is UpdateUiState.NeedsInstallPermission
        if (forceCheck || !hasActionableUpdate) {
            if (!hasActionableUpdate) {
                checkForUpdates(silent = false)
            }
        }
    }

    fun dismissUpdateDialog() {
        val st = _updateState.value
        if (st is UpdateUiState.Downloading) return
        if (st is UpdateUiState.Available) {
            dismissedUpdateTag = st.release.tagName
        } else if (st is UpdateUiState.ReadyToInstall) {
            dismissedUpdateTag = st.release.tagName
        }
        _showUpdateDialog.value = false
        if (st !is UpdateUiState.Available && st !is UpdateUiState.ReadyToInstall && st !is UpdateUiState.NeedsInstallPermission) {
            _updateState.value = UpdateUiState.Idle
        }
    }

    fun checkForUpdates(silent: Boolean = false) {
        val currentState = _updateState.value
        if (currentState is UpdateUiState.Checking || currentState is UpdateUiState.Downloading) {
            return
        }
        val repo = GitHubUpdateManager.DEFAULT_GITHUB_REPO
        viewModelScope.launch {
            if (!silent) {
                _updateState.value = UpdateUiState.Checking
            }
            val result = GitHubUpdateManager.fetchLatestRelease(repo)
            result.onSuccess { release ->
                val currentVer = BuildConfig.VERSION_NAME
                val currentCode = BuildConfig.VERSION_CODE
                if (GitHubUpdateManager.isRemoteUpdateAvailable(release, currentVer, currentCode)) {
                    _updateState.value = UpdateUiState.Available(release, currentVer)
                    if (!silent || dismissedUpdateTag != release.tagName) {
                        _showUpdateDialog.value = true
                    }
                } else if (!silent) {
                    _updateState.value = UpdateUiState.UpToDate(currentVer, release.tagName)
                }
            }.onFailure { err ->
                if (!silent) {
                    val info = GitHubUpdateManager.toFriendlyError(err, "Vérification impossible")
                    _updateState.value = UpdateUiState.Error(
                        message = info.message,
                        title = info.title,
                        hint = info.hint,
                        technicalDetail = info.technicalDetail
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
                val info = GitHubUpdateManager.toFriendlyError(err, "Téléchargement interrompu")
                _updateState.value = UpdateUiState.Error(
                    message = info.message,
                    title = info.title,
                    hint = info.hint,
                    technicalDetail = info.technicalDetail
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
                val hint = if (postError.contains("Signature", ignoreCase = true)) {
                    "Désinstallez l'ancienne version une seule fois pour passer à la série officielle (vos futures mises à jour fonctionneront ensuite sans désinstallation)."
                } else {
                    "Vérifiez l'espace libre et les autorisations d'installation, puis réessayez."
                }
                _updateState.value = UpdateUiState.Error(
                    message = postError,
                    title = "Installation interrompue",
                    hint = hint
                )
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
                    message = result.errorMessage ?: "Impossible d'ouvrir l'installateur Android.",
                    title = "Installation impossible",
                    hint = "Autorisez les sources inconnues dans les paramètres Android ou installez l'APK depuis la page GitHub."
                )
            }
        }
    }

    fun resetUpdateState() {
        dismissUpdateDialog()
    }

    fun recordingsFolderPath(): String = streamRecorder.getRecordingsDir().absolutePath

    fun showFeedback(message: String) {
        _feedbackMessage.value = message
    }

    fun clearFeedback() {
        _feedbackMessage.value = null
    }

    fun setChannelsPlaylistId(playlistId: Long) {
        CrashDiagnostics.logChannelsStep(
            context = getApplication(),
            step = "vm_setChannelsPlaylistId playlistId=$playlistId changed=${_activeChannelsPlaylistId.value != playlistId}"
        )
        if (_activeChannelsPlaylistId.value != playlistId) {
            _activeChannelsPlaylistId.value = playlistId
        }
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

    fun retryChannelsLoad() {
        _channelsRetryTick.value += 1
    }

    fun observeChannelsState(playlistId: Long): Flow<ChannelsScreenState> {
        val isMergedAll = playlistId <= 0L
        val filterParamsFlow = combine(
            _searchQuery,
            _selectedGroup,
            _channelsRetryTick
        ) { query, group, retryTick ->
            ChannelFilterParams(query = query, selectedGroup = group, retryTick = retryTick)
        }.distinctUntilChanged()

        return _channelsRetryTick.flatMapLatest {
            val groupsFlow = combine(
                (if (isMergedAll) repository.observeAllGroupCounts() else repository.observeGroupCounts(playlistId)).distinctUntilChanged(),
                (if (isMergedAll) repository.observeAllChannelCount() else repository.observePlaylistChannelCount(playlistId)).distinctUntilChanged(),
                (if (isMergedAll) repository.observeAllFavoriteCount() else repository.observePlaylistFavoriteCount(playlistId)).distinctUntilChanged()
            ) { rows, totalCount, favCount ->
                CrashDiagnostics.logChannelsStep(
                    context = getApplication(),
                    step = "vm_groups_loaded playlistId=$playlistId favCount=$favCount",
                    channelCount = totalCount,
                    groupCount = rows.size
                )
                val groups = buildList {
                    add(GroupSummary(name = "Favoris", count = favCount, isFavoritesCategory = true))
                    rows.forEach { row ->
                        add(GroupSummary(name = row.groupTitle, count = row.count, isFavoritesCategory = false))
                    }
                }
                Triple(totalCount, groups, rows.mapTo(HashSet(rows.size)) { it.groupTitle })
            }

            val metaPayloadFlow = combine(groupsFlow, filterParamsFlow) { groupInfo, params ->
                groupInfo to params
            }.flatMapLatest { (groupInfo, params) ->
                val (totalCount, groups, validNames) = groupInfo
                val activeGroup = when {
                    params.selectedGroup == GROUP_FAVORITES -> GROUP_FAVORITES
                    params.selectedGroup != null && validNames.contains(params.selectedGroup) -> params.selectedGroup
                    else -> null
                }
                val favoritesOnly = activeGroup == GROUP_FAVORITES
                val sqlGroup = if (favoritesOnly) null else activeGroup
                val trimmed = params.query.trim()

                val countFlow = if (isMergedAll) {
                    repository.observeAllFilteredChannelsCount(
                        groupFilter = sqlGroup,
                        favoritesOnly = favoritesOnly,
                        query = trimmed
                    )
                } else {
                    repository.observeFilteredChannelsCount(
                        playlistId = playlistId,
                        groupFilter = sqlGroup,
                        favoritesOnly = favoritesOnly,
                        query = trimmed
                    )
                }

                countFlow.distinctUntilChanged().let { cf ->
                    combine(cf, flowOf(Unit)) { filteredCount, _ ->
                        ChannelMetaPayload(
                            filteredCount = filteredCount,
                            totalCount = totalCount,
                            groups = groups,
                            validGroupNames = validNames
                        )
                    }
                }
            }

            val playlistFlow: Flow<PlaylistEntity?> = if (isMergedAll) {
                flowOf(null)
            } else {
                repository.observePlaylist(playlistId).distinctUntilChanged()
            }

            combine(
                playlistFlow,
                metaPayloadFlow,
                filterParamsFlow
            ) { playlist, payload, params ->
                val activeGroup = when {
                    params.selectedGroup == GROUP_FAVORITES -> GROUP_FAVORITES
                    params.selectedGroup != null && payload.validGroupNames.contains(params.selectedGroup) -> params.selectedGroup
                    else -> null
                }
                CrashDiagnostics.logChannelsStep(
                    context = getApplication(),
                    step = "vm_state_emit playlistId=$playlistId total=${payload.totalCount}",
                    channelCount = payload.filteredCount,
                    groupCount = payload.groups.size
                )
                ChannelsScreenState(
                    playlist = playlist,
                    favoritesOnly = false,
                    totalCount = payload.totalCount,
                    filteredCount = payload.filteredCount,
                    groups = payload.groups,
                    selectedGroup = activeGroup,
                    searchQuery = params.query,
                    errorMessage = null
                )
            }.catch { t ->
                if (t is CancellationException) throw t
                Log.e(TAG, "Failed loading channels metadata for playlistId=$playlistId", t)
                CrashDiagnostics.logChannelsStep(
                    context = getApplication(),
                    step = "vm_state_error playlistId=$playlistId",
                    error = t,
                    isFailure = true
                )
                emit(
                    ChannelsScreenState(
                        playlist = null,
                        favoritesOnly = false,
                        searchQuery = _searchQuery.value,
                        selectedGroup = _selectedGroup.value,
                        errorMessage = t.message ?: t::class.java.simpleName
                    )
                )
            }
        }.flowOn(Dispatchers.Default)
    }

    fun observeFavoritesState(): Flow<ChannelsScreenState> {
        val filterFlow = combine(_searchQuery, _channelsRetryTick) { query, retryTick ->
            query to retryTick
        }.distinctUntilChanged()

        return filterFlow.flatMapLatest { (query, _) ->
            val trimmed = query.trim()
            combine(
                repository.observeFilteredFavoriteChannelsCount(trimmed).distinctUntilChanged(),
                repository.observeFilteredFavoriteChannelsCount("").distinctUntilChanged()
            ) { filteredCount, totalFavs ->
                CrashDiagnostics.logChannelsStep(
                    context = getApplication(),
                    step = "vm_favorites_state_emit totalFavs=$totalFavs",
                    channelCount = filteredCount,
                    groupCount = 0
                )
                ChannelsScreenState(
                    playlist = null,
                    favoritesOnly = true,
                    totalCount = totalFavs,
                    filteredCount = filteredCount,
                    groups = emptyList(),
                    selectedGroup = null,
                    searchQuery = query,
                    errorMessage = null
                )
            }.catch { t ->
                if (t is CancellationException) throw t
                Log.e(TAG, "Failed loading favorites metadata", t)
                CrashDiagnostics.logChannelsStep(
                    context = getApplication(),
                    step = "vm_favorites_state_error",
                    error = t,
                    isFailure = true
                )
                emit(
                    ChannelsScreenState(
                        playlist = null,
                        favoritesOnly = true,
                        searchQuery = query,
                        errorMessage = t.message ?: t::class.java.simpleName
                    )
                )
            }
        }.flowOn(Dispatchers.Default)
    }

    suspend fun getChannelById(channelId: Long): ChannelEntity? = repository.getChannelById(channelId)

    suspend fun getFilteredChannelsForPlayer(
        playlistId: Long,
        selectedGroup: String?,
        searchQuery: String,
        favoritesOnly: Boolean
    ): List<ChannelEntity> = withContext(Dispatchers.IO) {
        try {
            if (favoritesOnly) {
                val trimmed = searchQuery.trim()
                val favs = repository.observeFilteredFavoriteChannels(trimmed, MAX_PLAYER_CHANNELS).first()
                return@withContext favs.ifEmpty { favoriteChannels.value }
            }
            val groupFavs = selectedGroup == GROUP_FAVORITES
            val sqlGroup = if (groupFavs) null else selectedGroup
            val trimmed = searchQuery.trim()
            if (playlistId <= 0L) {
                val merged = repository.getAllFilteredChannelsLimited(
                    groupFilter = sqlGroup,
                    favoritesOnly = groupFavs,
                    query = trimmed,
                    limit = MAX_PLAYER_CHANNELS
                )
                return@withContext if (merged.isNotEmpty()) {
                    merged
                } else {
                    repository.getAllFilteredChannelsLimited(
                        groupFilter = null,
                        favoritesOnly = false,
                        query = "",
                        limit = MAX_PLAYER_CHANNELS
                    )
                }
            }
            val filtered = repository.getFilteredChannelsLimited(
                playlistId = playlistId,
                groupFilter = sqlGroup,
                favoritesOnly = groupFavs,
                query = trimmed,
                limit = MAX_PLAYER_CHANNELS
            )
            if (filtered.isNotEmpty()) {
                filtered
            } else {
                repository.getAllFilteredChannelsLimited(
                    groupFilter = null,
                    favoritesOnly = false,
                    query = "",
                    limit = MAX_PLAYER_CHANNELS
                )
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Log.e(TAG, "Failed loading channels for player (playlistId=$playlistId)", t)
            emptyList()
        }
    }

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

    fun setRecLimitMinutes(minutes: Int) {
        viewModelScope.launch { settingsStore.setRecLimitMinutes(minutes) }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { settingsStore.setThemeMode(mode) }
    }

    fun setUserProfile(firstName: String, photoUri: String?, isGoogleLinked: Boolean) {
        viewModelScope.launch {
            settingsStore.setUserProfile(firstName, photoUri, isGoogleLinked)
        }
    }

    fun clearUserProfile() {
        GoogleProfileHelper.deleteLocalAvatar(getApplication())
        viewModelScope.launch {
            GoogleProfileHelper.clearGoogleCredentialState(getApplication())
            settingsStore.clearUserProfile()
        }
    }

    override fun onCleared() {
        streamRecorder.stopRecording()
        PlayerHolder.release(getApplication())
        super.onCleared()
    }
}
