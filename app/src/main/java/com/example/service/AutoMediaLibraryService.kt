package com.example.service

import android.app.PendingIntent
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.drm.DrmSessionManagerProvider
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.upstream.DefaultAllocator
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaConstants
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaSession
import androidx.media3.session.SessionError
import com.example.BuildConfig
import com.example.MainActivity
import com.example.data.ChannelEntity
import com.example.data.ChannelLogoResolver
import com.example.data.IptvDatabase
import com.example.data.MarocBouquetBuilder
import com.example.data.SnrtChannels
import com.example.player.PlayerHolder
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.SettableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Android Auto compliant MediaLibraryService for audio-only live IPTV channel streaming.
 *
 * - Disables the video track automatically for safe, low-data driving playback.
 * - Exposes Maroc bouquet, Favorites, Recent, All channels, and hands-free search.
 * - Maps steering wheel and car radio Next/Previous buttons directly to channel switching.
 */
@OptIn(UnstableApi::class)
class AutoMediaLibraryService : MediaLibraryService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var exoPlayer: ExoPlayer
    private lateinit var autoPlayer: AutoChannelPlayer
    private var mediaLibrarySession: MediaLibrarySession? = null

    @Volatile
    private var activeQueue: List<PlayableEntry> = emptyList()

    @Volatile
    private var activeIndex: Int = -1

    @Volatile
    private var activeCategoryId: String = NODE_MAROC

    private var zapJob: Job? = null

    override fun onCreate() {
        super.onCreate()

        val loadControl = DefaultLoadControl.Builder()
            .setAllocator(DefaultAllocator(true, C.DEFAULT_BUFFER_SEGMENT_SIZE))
            .setBufferDurationsMs(1500, 6000, 700, 1400)
            .setTargetBufferBytes(4 * 1024 * 1024)
            .setPrioritizeTimeOverSizeThresholds(false)
            .setBackBuffer(0, false)
            .build()

        val baseFactory = AutoMediaSourceFactory()
        exoPlayer = ExoPlayer.Builder(this)
            .setMediaSourceFactory(baseFactory)
            .setLoadControl(loadControl)
            .setRenderersFactory(PlayerHolder.createRenderersFactory(this))
            .setAudioAttributes(PlayerHolder.MEDIA_AUDIO_ATTRIBUTES, /* handleAudioFocus = */ true)
            .setHandleAudioBecomingNoisy(true)
            .build()
            .apply {
                setWakeMode(C.WAKE_MODE_NETWORK)
                // Android Auto compliant: audio-only live playback (no video rendered in motion).
                trackSelectionParameters = trackSelectionParameters.buildUpon()
                    .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, true)
                    .build()
            }

        autoPlayer = AutoChannelPlayer(exoPlayer)

        val launchIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val sessionActivity = PendingIntent.getActivity(
            this,
            101,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        mediaLibrarySession = MediaLibrarySession.Builder(this, autoPlayer, AutoSessionCallback())
            .setSessionActivity(sessionActivity)
            .build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibrarySession? {
        return mediaLibrarySession
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = mediaLibrarySession?.player
        if (player == null || !player.playWhenReady || player.mediaItemCount == 0) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        zapJob?.cancel()
        mediaLibrarySession?.run {
            release()
            mediaLibrarySession = null
        }
        if (::exoPlayer.isInitialized) {
            exoPlayer.release()
        }
        serviceScope.cancel()
        super.onDestroy()
    }

    private inner class AutoSessionCallback : MediaLibrarySession.Callback {

        override fun onConnect(
            session: MediaSession,
            controller: MediaSession.ControllerInfo
        ): MediaSession.ConnectionResult {
            val baseResult = super.onConnect(session, controller)
            val playerCommands = baseResult.availablePlayerCommands.buildUpon()
                .add(Player.COMMAND_SEEK_TO_NEXT)
                .add(Player.COMMAND_SEEK_TO_PREVIOUS)
                .add(Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM)
                .add(Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM)
                .add(Player.COMMAND_PLAY_PAUSE)
                .add(Player.COMMAND_STOP)
                .build()
            return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                .setAvailablePlayerCommands(playerCommands)
                .setAvailableSessionCommands(baseResult.availableSessionCommands)
                .build()
        }

        override fun onGetLibraryRoot(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            params: LibraryParams?
        ): ListenableFuture<LibraryResult<MediaItem>> {
            val extras = Bundle().apply {
                putBoolean(CONTENT_STYLE_SUPPORTED_KEY, true)
                putInt(
                    CONTENT_STYLE_BROWSABLE_HINT_KEY,
                    MediaConstants.EXTRAS_VALUE_CONTENT_STYLE_GRID_ITEM
                )
                putInt(
                    CONTENT_STYLE_PLAYABLE_HINT_KEY,
                    MediaConstants.EXTRAS_VALUE_CONTENT_STYLE_LIST_ITEM
                )
            }
            val root = MediaItem.Builder()
                .setMediaId(NODE_ROOT)
                .setMediaMetadata(
                    MediaMetadata.Builder()
                        .setTitle("Live IPTV")
                        .setIsBrowsable(true)
                        .setIsPlayable(false)
                        .setExtras(extras)
                        .build()
                )
                .build()
            val libParams = LibraryParams.Builder().setExtras(extras).build()
            return Futures.immediateFuture(LibraryResult.ofItem(root, libParams))
        }

        override fun onGetChildren(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            parentId: String,
            page: Int,
            pageSize: Int,
            params: LibraryParams?
        ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> {
            if (parentId == NODE_ROOT) {
                val folders = ImmutableList.of(
                    buildFolderItem(NODE_MAROC, "Maroc", "Al Aoula, 2M, Arryadia"),
                    buildFolderItem(NODE_FAVORITES, "Favoris", "Vos chaînes favorites"),
                    buildFolderItem(NODE_RECENT, "Récemment écoutées", "Dernières chaînes"),
                    buildFolderItem(NODE_ALL, "Toutes les chaînes", "Liste complète")
                )
                return Futures.immediateFuture(LibraryResult.ofItemList(folders, params))
            }

            return futureOf {
                val entries = loadCategoryEntries(parentId)
                val safeSize = if (pageSize <= 0) entries.size.coerceAtLeast(1) else pageSize
                val start = (page * safeSize).coerceAtMost(entries.size)
                val end = (start + safeSize).coerceAtMost(entries.size)
                val slice = entries.subList(start, end).map { it.toBrowsablePlayableItem(parentId) }
                LibraryResult.ofItemList(ImmutableList.copyOf(slice), params)
            }
        }

        override fun onGetItem(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            mediaId: String
        ): ListenableFuture<LibraryResult<MediaItem>> {
            return futureOf {
                val parsed = parseMediaId(mediaId)
                    ?: return@futureOf LibraryResult.ofError(SessionError.ERROR_BAD_VALUE)
                val entry = findEntryById(parsed.categoryId, parsed.itemKey)
                    ?: return@futureOf LibraryResult.ofError(SessionError.ERROR_BAD_VALUE)
                LibraryResult.ofItem(entry.toBrowsablePlayableItem(parsed.categoryId), null)
            }
        }

        override fun onSearch(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            query: String,
            params: LibraryParams?
        ): ListenableFuture<LibraryResult<Void>> {
            return futureOf {
                val count = searchEntries(query).size
                session.notifySearchResultChanged(browser, query, count, params)
                LibraryResult.ofVoid()
            }
        }

        override fun onGetSearchResult(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            query: String,
            page: Int,
            pageSize: Int,
            params: LibraryParams?
        ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> {
            return futureOf {
                val results = searchEntries(query)
                val safeSize = if (pageSize <= 0) results.size.coerceAtLeast(1) else pageSize
                val start = (page * safeSize).coerceAtMost(results.size)
                val end = (start + safeSize).coerceAtMost(results.size)
                val slice = results.subList(start, end).map { it.toBrowsablePlayableItem(NODE_ALL) }
                LibraryResult.ofItemList(ImmutableList.copyOf(slice), params)
            }
        }

        override fun onSetMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: MutableList<MediaItem>,
            startIndex: Int,
            startPositionMs: Long
        ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> {
            val requested = mediaItems.getOrNull(startIndex) ?: mediaItems.firstOrNull()
                ?: return Futures.immediateFailedFuture(IllegalArgumentException("Aucune chaîne sélectionnée"))

            return futureOf {
                val parsed = parseMediaId(requested.mediaId)
                val categoryId = parsed?.categoryId ?: activeCategoryId
                val queue = loadCategoryEntries(categoryId)
                    .ifEmpty { loadCategoryEntries(NODE_MAROC) }
                    .ifEmpty { loadCategoryEntries(NODE_ALL) }

                val targetIndex = when {
                    parsed != null -> queue.indexOfFirst { it.key == parsed.itemKey }
                    !requested.mediaMetadata.title.isNullOrBlank() -> {
                        val needle = requested.mediaMetadata.title.toString().trim()
                        queue.indexOfFirst { it.name.equals(needle, ignoreCase = true) }
                            .takeIf { it >= 0 }
                            ?: queue.indexOfFirst { it.name.contains(needle, ignoreCase = true) }
                    }
                    else -> 0
                }.let { if (it >= 0) it else 0 }

                val entry = queue.getOrNull(targetIndex)
                    ?: throw IllegalStateException("Aucune chaîne disponible.")

                activeCategoryId = categoryId
                activeQueue = queue
                activeIndex = targetIndex

                // Stop any active phone/TV player so only Android Auto audio plays.
                withContext(Dispatchers.Main.immediate) {
                    PlayerHolder.release(this@AutoMediaLibraryService)
                }

                val resolvedItem = resolvePlayableMediaItem(entry, categoryId)
                MediaSession.MediaItemsWithStartPosition(
                    listOf(resolvedItem),
                    0,
                    C.TIME_UNSET
                )
            }
        }
    }

    private inner class AutoChannelPlayer(player: Player) : ForwardingPlayer(player) {

        override fun getAvailableCommands(): Player.Commands {
            return super.getAvailableCommands().buildUpon()
                .add(COMMAND_SEEK_TO_NEXT)
                .add(COMMAND_SEEK_TO_PREVIOUS)
                .add(COMMAND_SEEK_TO_NEXT_MEDIA_ITEM)
                .add(COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM)
                .build()
        }

        override fun isCommandAvailable(command: Int): Boolean {
            return when (command) {
                COMMAND_SEEK_TO_NEXT,
                COMMAND_SEEK_TO_PREVIOUS,
                COMMAND_SEEK_TO_NEXT_MEDIA_ITEM,
                COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM -> activeQueue.size > 1
                else -> super.isCommandAvailable(command)
            }
        }

        override fun hasNextMediaItem(): Boolean = activeQueue.size > 1 || super.hasNextMediaItem()

        override fun hasPreviousMediaItem(): Boolean = activeQueue.size > 1 || super.hasPreviousMediaItem()

        override fun seekToNext() {
            zapBy(1)
        }

        override fun seekToNextMediaItem() {
            zapBy(1)
        }

        override fun seekToPrevious() {
            zapBy(-1)
        }

        override fun seekToPreviousMediaItem() {
            zapBy(-1)
        }
    }

    private fun zapBy(delta: Int) {
        val queue = activeQueue
        if (queue.isEmpty()) return
        val size = queue.size
        val nextIndex = ((if (activeIndex < 0) 0 else activeIndex) + delta % size + size) % size
        activeIndex = nextIndex
        val entry = queue[nextIndex]
        val cat = activeCategoryId

        zapJob?.cancel()
        zapJob = serviceScope.launch {
            runCatching {
                val resolvedItem = resolvePlayableMediaItem(entry, cat)
                exoPlayer.setMediaItem(resolvedItem)
                exoPlayer.prepare()
                exoPlayer.playWhenReady = true
            }
        }
    }

    private suspend fun resolvePlayableMediaItem(
        entry: PlayableEntry,
        categoryId: String
    ): MediaItem = withContext(Dispatchers.IO) {
        val db = IptvDatabase.getInstance(applicationContext)
        val dao = db.iptvDao()

        if (entry.entityId != null) {
            runCatching { dao.markChannelWatched(entry.entityId, System.currentTimeMillis()) }
        }

        val streamUrl = entry.streamUrl
        val isSnrt = entry.snrtChannel != null || SnrtChannels.isSnrtStreamUrl(streamUrl)

        val snrtChannel = if (isSnrt) {
            entry.snrtChannel
                ?: SnrtChannels.DEFAULT_CHANNELS.firstOrNull { streamUrl.contains(it.streamId, ignoreCase = true) }
        } else {
            null
        }

        val resolvedConfig = if (snrtChannel != null) {
            val result = SnrtChannels.resolveStreamUrl(snrtChannel, forceRefresh = false)
            val resolved = result.getOrElse {
                throw IllegalStateException(it.message ?: "Flux SNRT indisponible.")
            }
            ChannelStreamConfig(
                isSnrt = true,
                tokenQueryString = SnrtChannels.extractTokenQueryString(resolved.url),
                userAgent = SnrtChannels.HEADER_USER_AGENT,
                referrer = SnrtChannels.HEADER_REFERER,
                finalUrl = resolved.url
            )
        } else {
            val defaultUa = "LiveIPTV/${BuildConfig.VERSION_NAME} (Android)"
            ChannelStreamConfig(
                isSnrt = false,
                tokenQueryString = null,
                userAgent = entry.userAgent?.takeIf { it.isNotBlank() } ?: defaultUa,
                referrer = entry.referrer,
                finalUrl = streamUrl
            )
        }

        MediaItem.Builder()
            .setMediaId(makeMediaId(categoryId, entry.key))
            .setUri(resolvedConfig.finalUrl)
            .setTag(resolvedConfig)
            .setMediaMetadata(entry.toMediaMetadata())
            .build()
    }

    private suspend fun loadCategoryEntries(categoryId: String): List<PlayableEntry> =
        withContext(Dispatchers.IO) {
            val dao = IptvDatabase.getInstance(applicationContext).iptvDao()
            when (categoryId) {
                NODE_MAROC -> {
                    val dbMaroc = dao.getAllFilteredChannelsLimited(
                        groupFilter = SnrtChannels.GROUP_NAME,
                        favoritesOnly = false,
                        query = "",
                        limit = 200
                    )
                    val marocEntries = MarocBouquetBuilder.build(
                        snrtChannels = SnrtChannels.DEFAULT_CHANNELS,
                        dbMarocChannels = dbMaroc
                    )
                    val byId = dbMaroc.associateBy { it.id }
                    marocEntries.mapNotNull { entry ->
                        val entity = entry.entityId?.let { byId[it] }
                        val url = entity?.streamUrl ?: entry.snrtChannel?.baseUrl ?: return@mapNotNull null
                        PlayableEntry(
                            key = entry.id,
                            name = entry.name,
                            groupTitle = entry.groupTitle,
                            logoUrl = entry.logoUrl,
                            streamUrl = url,
                            userAgent = entity?.userAgent,
                            referrer = entity?.referrer,
                            entityId = entity?.id,
                            snrtChannel = entry.snrtChannel
                        )
                    }
                }
                NODE_FAVORITES -> {
                    dao.observeFavoriteChannels().first().map { it.toPlayableEntry() }
                }
                NODE_RECENT -> {
                    dao.observeRecentChannels().first().map { it.toPlayableEntry() }
                }
                NODE_ALL -> {
                    dao.getAllFilteredChannelsLimited(
                        groupFilter = null,
                        favoritesOnly = false,
                        query = "",
                        limit = 500
                    ).map { it.toPlayableEntry() }
                }
                else -> emptyList()
            }
        }

    private suspend fun searchEntries(query: String): List<PlayableEntry> =
        withContext(Dispatchers.IO) {
            val trimmed = query.trim()
            if (trimmed.isEmpty()) return@withContext emptyList()
            val dao = IptvDatabase.getInstance(applicationContext).iptvDao()
            dao.searchChannels(trimmed, limit = 40).map { it.toPlayableEntry() }
        }

    private suspend fun findEntryById(categoryId: String, key: String): PlayableEntry? {
        val fromCategory = loadCategoryEntries(categoryId).firstOrNull { it.key == key }
        if (fromCategory != null) return fromCategory
        val entityId = key.removePrefix("ch_").toLongOrNull() ?: return null
        return withContext(Dispatchers.IO) {
            IptvDatabase.getInstance(applicationContext).iptvDao().getChannelById(entityId)?.toPlayableEntry()
        }
    }

    private inner class AutoMediaSourceFactory : MediaSource.Factory {
        private val fallback = DefaultMediaSourceFactory(
            androidx.media3.datasource.okhttp.OkHttpDataSource.Factory(com.example.data.NetworkClient.okHttp)
        )

        override fun setDrmSessionManagerProvider(
            drmSessionManagerProvider: DrmSessionManagerProvider
        ): MediaSource.Factory = this

        override fun setLoadErrorHandlingPolicy(
            loadErrorHandlingPolicy: LoadErrorHandlingPolicy
        ): MediaSource.Factory = this

        override fun getSupportedTypes(): IntArray = fallback.supportedTypes

        override fun createMediaSource(mediaItem: MediaItem): MediaSource {
            val cfg = mediaItem.localConfiguration?.tag as? ChannelStreamConfig
                ?: return fallback.createMediaSource(mediaItem)
            return if (cfg.isSnrt) {
                PlayerHolder.createSnrtMediaSourceFactory(
                    tokenQueryString = cfg.tokenQueryString
                ).createMediaSource(mediaItem)
            } else {
                PlayerHolder.createMediaSourceFactory(
                    userAgent = cfg.userAgent,
                    referrer = cfg.referrer
                ).createMediaSource(mediaItem)
            }
        }
    }

    private fun <T> futureOf(block: suspend () -> T): ListenableFuture<T> {
        val future = SettableFuture.create<T>()
        serviceScope.launch {
            try {
                future.set(block())
            } catch (t: Throwable) {
                future.setException(t)
            }
        }
        return future
    }

    private fun buildFolderItem(id: String, title: String, subtitle: String): MediaItem {
        return MediaItem.Builder()
            .setMediaId(id)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(title)
                    .setSubtitle(subtitle)
                    .setIsBrowsable(true)
                    .setIsPlayable(false)
                    .setMediaType(MediaMetadata.MEDIA_TYPE_FOLDER_MIXED)
                    .build()
            )
            .build()
    }

    private data class ChannelStreamConfig(
        val isSnrt: Boolean,
        val tokenQueryString: String?,
        val userAgent: String,
        val referrer: String?,
        val finalUrl: String
    )

    private data class PlayableEntry(
        val key: String,
        val name: String,
        val groupTitle: String,
        val logoUrl: String?,
        val streamUrl: String,
        val userAgent: String?,
        val referrer: String?,
        val entityId: Long?,
        val snrtChannel: SnrtChannels.SnrtChannel?
    ) {
        fun toMediaMetadata(): MediaMetadata {
            val normalizedArt = ChannelLogoResolver.normalizeLogoUrl(logoUrl)?.let { Uri.parse(it) }
            return MediaMetadata.Builder()
                .setTitle(name)
                .setArtist("Live IPTV • $groupTitle")
                .setSubtitle(groupTitle)
                .setArtworkUri(normalizedArt)
                .setIsBrowsable(false)
                .setIsPlayable(true)
                .setMediaType(MediaMetadata.MEDIA_TYPE_RADIO_STATION)
                .build()
        }

        fun toBrowsablePlayableItem(categoryId: String): MediaItem {
            return MediaItem.Builder()
                .setMediaId(makeMediaId(categoryId, key))
                .setMediaMetadata(toMediaMetadata())
                .build()
        }
    }

    private fun ChannelEntity.toPlayableEntry(): PlayableEntry = PlayableEntry(
        key = "ch_$id",
        name = name,
        groupTitle = groupTitle,
        logoUrl = logoUrl,
        streamUrl = streamUrl,
        userAgent = userAgent,
        referrer = referrer,
        entityId = id,
        snrtChannel = null
    )

    private data class ParsedMediaId(val categoryId: String, val itemKey: String)

    companion object {
        const val NODE_ROOT = "auto_root"
        const val NODE_MAROC = "auto_maroc"
        const val NODE_FAVORITES = "auto_favorites"
        const val NODE_RECENT = "auto_recent"
        const val NODE_ALL = "auto_all"

        private const val CONTENT_STYLE_SUPPORTED_KEY = "android.media.browse.CONTENT_STYLE_SUPPORTED"
        private const val CONTENT_STYLE_BROWSABLE_HINT_KEY = "android.media.browse.CONTENT_STYLE_BROWSABLE_HINT"
        private const val CONTENT_STYLE_PLAYABLE_HINT_KEY = "android.media.browse.CONTENT_STYLE_PLAYABLE_HINT"

        private fun makeMediaId(categoryId: String, itemKey: String): String = "$categoryId::$itemKey"

        private fun parseMediaId(raw: String): ParsedMediaId? {
            val parts = raw.split("::", limit = 2)
            if (parts.size != 2 || parts[0].isBlank() || parts[1].isBlank()) return null
            return ParsedMediaId(parts[0], parts[1])
        }
    }
}
