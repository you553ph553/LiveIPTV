package com.example.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.io.BufferedReader
import java.io.File
import java.io.IOException
import java.io.StringReader

class IptvRepository(
    private val context: Context,
    private val dao: IptvDao
) {
    companion object {
        private const val LEGACY_DEFAULT_PLAYLIST_SOURCE = "liveiptv://default/2m"
        const val ALL_PLAYLISTS_ID = 0L
        const val DEFAULT_PLAYLIST_SOURCE = "liveiptv://default/chaines_arabes"
        const val DEFAULT_PLAYLIST_NAME = "Chaînes Arabes"
        const val DEFAULT_FILMS_PLAYLIST_SOURCE = "liveiptv://default/films_fr_ar_en"
        const val DEFAULT_FILMS_PLAYLIST_NAME = "Films (FR / AR / EN)"
        private const val DEFAULT_FILMS_ASSET = "films_fr_ar_en.m3u"
        const val DEFAULT_SPORTS_PLAYLIST_SOURCE = "liveiptv://default/sports_iptv"
        const val DEFAULT_SPORTS_PLAYLIST_NAME = "Sports IPTV"
        private const val DEFAULT_SPORTS_ASSET = "sports_iptv.m3u"
        private const val IMPORT_BATCH_SIZE = 500

        val DEFAULT_PLAYLIST_M3U = """
            #EXTM3U

            #EXTINF:-1 tvg-id="2MMonde.ma@SD" tvg-name="2M Monde (360p)" tvg-logo="https://i.imgur.com/MvpntzA.png" http-referrer="http://www.radio2m.ma/" http-user-agent="Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:134.0) Gecko/20100101 Firefox/134.0" group-title="Maroc",2M Monde (360p)
            #EXTVLCOPT:http-referrer=http://www.radio2m.ma/
            #EXTVLCOPT:http-user-agent=Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:134.0) Gecko/20100101 Firefox/134.0
            https://cdn-globecast.akamaized.net/live/eds/2m_monde/hls_video_ts_tuhawxpiemz257adfc/2m_monde.m3u8

            #EXTINF:-1 tvg-id="2MMonde.ma@Plus1" tvg-name="2M Monde +1 (1080p)" tvg-logo="https://i.imgur.com/MvpntzA.png" group-title="Maroc",2M Monde +1 (1080p)
            https://d2qh3gh0k5vp3v.cloudfront.net/v1/master/3722c60a815c199d9c0ef36c5b73da68a62b09d1/cc-n6pess5lwbghr/2M_ES.m3u8

            #EXTINF:-1 tvg-id="Medi1TV.ma" tvg-name="Medi 1 TV Arabic" group-title="Maroc",Medi 1 TV Arabic
            https://cdn.live.easybroadcast.io/abr_corp/83_medi1tv-maghreb_jnbspmg/corp/83_medi1tv-maghreb_jnbspmg_1080p/chunks_dvr.m3u8

            #EXTINF:-1 tvg-id="MBC1.sa" tvg-name="MBC 1" group-title="MBC",MBC 1
            https://shd-gcp-live.edgenextcdn.net/live/bitmovin-mbc-1/15cf99af5de54063fdabfefe66adc075/index.m3u8

            #EXTINF:-1 tvg-id="MBC3.sa" tvg-name="MBC 3" group-title="MBC",MBC 3
            https://shd-gcp-live.edgenextcdn.net/live/bitmovin-mbc-3-usa/5d58265a862a476dc7f97694addb5ded/index.m3u8

            #EXTINF:-1 tvg-id="MBC4.sa" tvg-name="MBC 4" group-title="MBC",MBC 4
            https://shd-gcp-live.edgenextcdn.net/live/bitmovin-mbc-4/24f134f1cd63db9346439e96b86ca6ed/index.m3u8

            #EXTINF:-1 tvg-id="MBC5.sa" tvg-name="MBC 5" group-title="MBC",MBC 5
            https://shd-gcp-live.edgenextcdn.net/live/bitmovin-mbc-5/ee6b000cee0629411b666ab26cb13e9b/index.m3u8

            #EXTINF:-1 tvg-id="MBCIraq.sa" tvg-name="MBC Iraq" group-title="MBC",MBC Iraq
            https://shd-gcp-live.edgenextcdn.net/live/bitmovin-mbc-iraq/e38c44b1b43474e1c39cb5b90203691e/index.m3u8

            #EXTINF:-1 tvg-id="MBCDrama.sa" tvg-name="MBC Drama" group-title="MBC",MBC Drama
            https://shd-gcp-live.edgenextcdn.net/live/bitmovin-mbc-drama/2c28a458e2f3253e678b07ac7d13fe71/index.m3u8

            #EXTINF:-1 tvg-id="MBCDramaPlus.sa" tvg-name="MBC Drama+" group-title="MBC",MBC Drama+
            https://shd-gcp-live.edgenextcdn.net/live/bitmovin-mbc-plus-drama/e37251ec2aac8f6c98f75cd0fa37cd28/index.m3u8

            #EXTINF:-1 tvg-id="MBCMasr.eg" tvg-name="MBC Masr" group-title="MBC",MBC Masr
            https://shd-gcp-live.lg.mncdn.com/live/bitmovin-mbc-masr/956eac069c78a35d47245db6cdbb1575/index.m3u8

            #EXTINF:-1 tvg-id="MBCMasr2.eg" tvg-name="MBC Masr 2" group-title="MBC",MBC Masr 2
            https://shd-gcp-live.edgenextcdn.net/live/bitmovin-mbc-masr-2/754931856515075b0aabf0e583495c68/index.m3u8

            #EXTINF:-1 tvg-id="MBCMasrDrama.eg" tvg-name="MBC Masr Drama" group-title="MBC",MBC Masr Drama
            https://shd-gcp-live.edgenextcdn.net/live/bitmovin-mbc-drama-usa/ea2f5db904aff224b7066e59c7f585a2/index.m3u8

            #EXTINF:-1 tvg-id="AlJazeera.qa" tvg-name="Al Jazeera Arabic" group-title="Info",Al Jazeera Arabic
            https://live-hls-web-aja.getaj.net/AJA/04.m3u8

            #EXTINF:-1 tvg-id="AlJazeeraMubasher.qa" tvg-name="Al Jazeera Mubashir" group-title="Info",Al Jazeera Mubashir
            https://live-hls-web-ajm.getaj.net/AJM/04.m3u8

            #EXTINF:-1 tvg-id="Iqraa.sa" tvg-name="Iqraa" group-title="Religion",Iqraa
            https://playlist.fasttvcdn.com/pl/dlkqw1ftuvuuzkcb4pxdcg/Iqraafasttv3/playlist/1.m3u8

            #EXTINF:-1 tvg-id="Makkah.sa" tvg-name="Makkah TV" group-title="Religion",Makkah TV
            https://media2.streambrothers.com:1936/8122/8122/playlist.m3u8
        """.trimIndent()
    }

    private val httpClient get() = NetworkClient.okHttp

    fun observePlaylists(): Flow<List<PlaylistEntity>> = dao.observePlaylists()

    fun observePlaylist(playlistId: Long): Flow<PlaylistEntity?> = dao.observePlaylist(playlistId)

    fun observeGroupCounts(playlistId: Long): Flow<List<GroupCountRow>> =
        dao.observeGroupCounts(playlistId)

    fun observePlaylistChannelCount(playlistId: Long): Flow<Int> =
        dao.observePlaylistChannelCount(playlistId)

    fun observePlaylistFavoriteCount(playlistId: Long): Flow<Int> =
        dao.observePlaylistFavoriteCount(playlistId)

    fun observeFilteredChannels(
        playlistId: Long,
        groupFilter: String?,
        favoritesOnly: Boolean,
        query: String,
        limit: Int
    ): Flow<List<ChannelEntity>> = dao.observeFilteredChannels(
        playlistId = playlistId,
        groupFilter = groupFilter,
        favoritesOnly = favoritesOnly,
        query = query,
        limit = limit
    )

    fun observeFilteredChannelsCount(
        playlistId: Long,
        groupFilter: String?,
        favoritesOnly: Boolean,
        query: String
    ): Flow<Int> = dao.observeFilteredChannelsCount(
        playlistId = playlistId,
        groupFilter = groupFilter,
        favoritesOnly = favoritesOnly,
        query = query
    )

    fun observeFilteredFavoriteChannels(query: String, limit: Int): Flow<List<ChannelEntity>> =
        dao.observeFilteredFavoriteChannels(query = query, limit = limit)

    fun observeFilteredFavoriteChannelsCount(query: String): Flow<Int> =
        dao.observeFilteredFavoriteChannelsCount(query = query)

    fun observeFirstChannel(): Flow<ChannelEntity?> = dao.observeFirstChannel()

    fun observeHasChannels(): Flow<Boolean> = dao.observeHasChannels()

    fun observeFavoriteChannels(): Flow<List<ChannelEntity>> = dao.observeFavoriteChannels()

    fun observeRecentChannels(): Flow<List<ChannelEntity>> = dao.observeRecentChannels()

    fun observeRecordings(): Flow<List<RecordingEntity>> = dao.observeRecordings()

    fun observeAllGroupCounts(): Flow<List<GroupCountRow>> = dao.observeAllGroupCounts()

    fun observeAllChannelCount(): Flow<Int> = dao.observeAllChannelCount()

    fun observeAllFavoriteCount(): Flow<Int> = dao.observeAllFavoriteCount()

    fun observeAllFilteredChannels(
        groupFilter: String?,
        favoritesOnly: Boolean,
        query: String,
        limit: Int
    ): Flow<List<ChannelEntity>> = dao.observeAllFilteredChannels(
        groupFilter = groupFilter,
        favoritesOnly = favoritesOnly,
        query = query,
        limit = limit
    )

    fun observeAllFilteredChannelsCount(
        groupFilter: String?,
        favoritesOnly: Boolean,
        query: String
    ): Flow<Int> = dao.observeAllFilteredChannelsCount(
        groupFilter = groupFilter,
        favoritesOnly = favoritesOnly,
        query = query
    )

    suspend fun getAllFilteredChannelsLimited(
        groupFilter: String?,
        favoritesOnly: Boolean,
        query: String,
        limit: Int = 2_000
    ): List<ChannelEntity> = withContext(Dispatchers.IO) {
        dao.getAllFilteredChannelsLimited(
            groupFilter = groupFilter,
            favoritesOnly = favoritesOnly,
            query = query,
            limit = limit
        )
    }

    suspend fun getFilteredChannelsLimited(
        playlistId: Long,
        groupFilter: String?,
        favoritesOnly: Boolean,
        query: String,
        limit: Int = 500
    ): List<ChannelEntity> = withContext(Dispatchers.IO) {
        dao.getFilteredChannelsLimited(
            playlistId = playlistId,
            groupFilter = groupFilter,
            favoritesOnly = favoritesOnly,
            query = query,
            limit = limit
        )
    }

    suspend fun getChannelById(channelId: Long): ChannelEntity? = withContext(Dispatchers.IO) {
        dao.getChannelById(channelId)
    }

    suspend fun searchChannels(query: String, limit: Int = 120): List<ChannelEntity> =
        withContext(Dispatchers.IO) {
            dao.searchChannels(query.trim(), limit)
        }

    suspend fun toggleFavorite(channelId: Long): Boolean = withContext(Dispatchers.IO) {
        val current = dao.getChannelById(channelId) ?: return@withContext false
        val next = !current.isFavorite
        dao.setChannelFavorite(channelId, next)
        next
    }

    suspend fun getLastWatchedChannel(): ChannelEntity? = withContext(Dispatchers.IO) {
        dao.getLastWatchedChannel()
    }

    suspend fun getFirstChannel(): ChannelEntity? = withContext(Dispatchers.IO) {
        dao.getFirstChannel()
    }

    suspend fun ensureDefaultPlaylistSeeded(settingsStore: SettingsStore) = withContext(Dispatchers.IO) {
        dao.cleanupStaleTempPlaylists()
        if (!settingsStore.isDefaultPlaylistSeeded()) {
            val parsed = M3uParser.parse(DEFAULT_PLAYLIST_M3U)
            if (parsed.isNotEmpty()) {
                val existingNew = dao.getPlaylistBySource(DEFAULT_PLAYLIST_SOURCE)
                val existingLegacy = dao.getPlaylistBySource(LEGACY_DEFAULT_PLAYLIST_SOURCE)
                when {
                    existingNew != null -> {
                        dao.replaceChannelsForPlaylist(
                            playlistId = existingNew.id,
                            channels = parsed.toEntities(existingNew.id, startPosition = 0),
                            rawCache = DEFAULT_PLAYLIST_M3U
                        )
                    }
                    existingLegacy != null -> {
                        dao.renamePlaylist(existingLegacy.id, DEFAULT_PLAYLIST_NAME)
                        dao.updatePlaylistSource(existingLegacy.id, DEFAULT_PLAYLIST_SOURCE)
                        dao.replaceChannelsForPlaylist(
                            playlistId = existingLegacy.id,
                            channels = parsed.toEntities(existingLegacy.id, startPosition = 0),
                            rawCache = DEFAULT_PLAYLIST_M3U
                        )
                    }
                    else -> {
                        val playlistId = dao.insertPlaylist(
                            PlaylistEntity(
                                name = DEFAULT_PLAYLIST_NAME,
                                source = DEFAULT_PLAYLIST_SOURCE,
                                isLocalFile = false,
                                rawContentCache = DEFAULT_PLAYLIST_M3U,
                                channelCount = parsed.size,
                                updatedAt = System.currentTimeMillis()
                            )
                        )
                        dao.insertChannelsChunked(parsed.toEntities(playlistId, startPosition = 0))
                    }
                }
            }
            settingsStore.markDefaultPlaylistSeeded()
        }

        if (!settingsStore.isFilmsSportsPlaylistsSeeded()) {
            val filmsOk = seedBundledAssetPlaylist(
                source = DEFAULT_FILMS_PLAYLIST_SOURCE,
                name = DEFAULT_FILMS_PLAYLIST_NAME,
                assetName = DEFAULT_FILMS_ASSET
            )
            val sportsOk = seedBundledAssetPlaylist(
                source = DEFAULT_SPORTS_PLAYLIST_SOURCE,
                name = DEFAULT_SPORTS_PLAYLIST_NAME,
                assetName = DEFAULT_SPORTS_ASSET
            )
            if (filmsOk || sportsOk) {
                settingsStore.markFilmsSportsPlaylistsSeeded()
            }
        }
    }

    private fun readAssetM3u(assetName: String): String? {
        return runCatching {
            context.assets.open(assetName).bufferedReader(Charsets.UTF_8).use { it.readText() }
        }.getOrNull()
    }

    private suspend fun seedBundledAssetPlaylist(
        source: String,
        name: String,
        assetName: String
    ): Boolean {
        val raw = readAssetM3u(assetName) ?: return false
        val parsed = M3uParser.parse(raw)
        if (parsed.isEmpty()) return false
        val existing = dao.getPlaylistBySource(source)
        if (existing != null) {
            dao.replaceChannelsForPlaylist(
                playlistId = existing.id,
                channels = parsed.toEntities(existing.id, startPosition = 0),
                rawCache = raw
            )
        } else {
            val playlistId = dao.insertPlaylist(
                PlaylistEntity(
                    name = name,
                    source = source,
                    isLocalFile = false,
                    rawContentCache = raw,
                    channelCount = parsed.size,
                    updatedAt = System.currentTimeMillis()
                )
            )
            dao.insertChannelsChunked(parsed.toEntities(playlistId, startPosition = 0))
        }
        return true
    }

    suspend fun ensureSnrtPlaylistSeeded(): Long = withContext(Dispatchers.IO) {
        val (channels, _) = SnrtChannels.loadChannels(context)
        val m3u = SnrtChannels.toM3u(channels)
        val parsed = M3uParser.parse(m3u)
        val existing = dao.getPlaylistBySource(SnrtChannels.PLAYLIST_SOURCE)
        if (existing != null) {
            val cachedChannels = dao.getFilteredChannelsLimited(
                playlistId = existing.id,
                groupFilter = null,
                favoritesOnly = false,
                query = "",
                limit = 50
            )
            if (existing.name != SnrtChannels.PLAYLIST_NAME) {
                dao.renamePlaylist(existing.id, SnrtChannels.PLAYLIST_NAME)
            }
            val hasLegacyTsCorp = existing.rawContentCache?.contains("/ts_corp/", ignoreCase = true) == true ||
                cachedChannels.any { it.streamUrl.contains("/ts_corp/", ignoreCase = true) }
            val hasLegacyGroupName = existing.rawContentCache?.contains("group-title=\"SNRT Maroc\"", ignoreCase = true) == true ||
                cachedChannels.any { it.groupTitle.equals("SNRT Maroc", ignoreCase = true) }
            val hasMissingDefaultLogos = channels.any { def ->
                !def.logoUrl.isNullOrBlank() && cachedChannels.any { c ->
                    c.name.equals(def.name, ignoreCase = true) && c.logoUrl.isNullOrBlank()
                }
            }
            if ((hasLegacyTsCorp || hasLegacyGroupName || hasMissingDefaultLogos) && parsed.isNotEmpty()) {
                SnrtChannels.logI("[MIGRATION] Refreshing Maroc playlist (${parsed.size} channels, ts_corp=$hasLegacyTsCorp, legacyGroup=$hasLegacyGroupName, logos=$hasMissingDefaultLogos)")
                dao.replaceChannelsForPlaylist(
                    playlistId = existing.id,
                    channels = parsed.toEntities(existing.id, startPosition = 0),
                    rawCache = m3u
                )
            }
            return@withContext existing.id
        }
        val playlistId = dao.insertPlaylist(
            PlaylistEntity(
                name = SnrtChannels.PLAYLIST_NAME,
                source = SnrtChannels.PLAYLIST_SOURCE,
                isLocalFile = false,
                rawContentCache = m3u,
                channelCount = parsed.size,
                updatedAt = System.currentTimeMillis()
            )
        )
        if (parsed.isNotEmpty()) {
            dao.insertChannelsChunked(parsed.toEntities(playlistId, startPosition = 0))
        }
        playlistId
    }

    suspend fun syncSnrtPlaylistChannels(channels: List<SnrtChannels.SnrtChannel>): Long = withContext(Dispatchers.IO) {
        val m3u = SnrtChannels.toM3u(channels)
        val parsed = M3uParser.parse(m3u)
        val existing = dao.getPlaylistBySource(SnrtChannels.PLAYLIST_SOURCE)
        val playlistId = existing?.id ?: dao.insertPlaylist(
            PlaylistEntity(
                name = SnrtChannels.PLAYLIST_NAME,
                source = SnrtChannels.PLAYLIST_SOURCE,
                isLocalFile = false,
                rawContentCache = m3u,
                channelCount = parsed.size,
                updatedAt = System.currentTimeMillis()
            )
        )
        if (parsed.isNotEmpty()) {
            dao.replaceChannelsForPlaylist(
                playlistId = playlistId,
                channels = parsed.toEntities(playlistId, startPosition = 0),
                rawCache = m3u
            )
        }
        playlistId
    }

    suspend fun getSnrtPlaylistChannels(): List<ChannelEntity> = withContext(Dispatchers.IO) {
        val existing = dao.getPlaylistBySource(SnrtChannels.PLAYLIST_SOURCE) ?: return@withContext emptyList()
        dao.getFilteredChannelsLimited(
            playlistId = existing.id,
            groupFilter = null,
            favoritesOnly = false,
            query = "",
            limit = 50
        )
    }

    suspend fun clearRecents() = withContext(Dispatchers.IO) {
        dao.clearRecents()
    }

    suspend fun markChannelWatched(channelId: Long) = withContext(Dispatchers.IO) {
        dao.markChannelWatched(channelId, System.currentTimeMillis())
    }

    suspend fun saveRecording(recording: RecordingEntity): Long = withContext(Dispatchers.IO) {
        dao.insertRecording(recording)
    }

    suspend fun deleteRecording(recording: RecordingEntity) = withContext(Dispatchers.IO) {
        runCatching { File(recording.filePath).delete() }
        dao.deleteRecordingById(recording.id)
    }

    suspend fun addPlaylistFromUrl(rawUrl: String, customName: String?): Result<Long> = withContext(Dispatchers.IO) {
        runCatching {
            val normalizedUrl = normalizeUrl(rawUrl)
            val finalName = customName?.trim()?.takeIf { it.isNotEmpty() }
                ?: M3uParser.inferPlaylistNameFromUrl(normalizedUrl)

            val playlistId = dao.insertPlaylist(
                PlaylistEntity(
                    name = finalName,
                    source = normalizedUrl,
                    isLocalFile = false,
                    rawContentCache = null,
                    channelCount = 0,
                    updatedAt = System.currentTimeMillis()
                )
            )
            try {
                val count = streamUrlIntoPlaylist(normalizedUrl, playlistId)
                if (count == 0) {
                    throw IllegalArgumentException("Aucune chaîne trouvée dans cette liste M3U.")
                }
                dao.updatePlaylistMeta(playlistId, count, System.currentTimeMillis(), rawCache = null)
                playlistId
            } catch (t: Throwable) {
                dao.deletePlaylistById(playlistId)
                throw t
            }
        }
    }

    suspend fun addPlaylistFromUri(uri: Uri, customName: String?): Result<Long> = withContext(Dispatchers.IO) {
        runCatching {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            val detectedName = queryDisplayName(uri)
                ?.removeSuffix(".m3u8")
                ?.removeSuffix(".m3u")
                ?.trim()
                ?.takeIf { it.isNotEmpty() }

            val finalName = customName?.trim()?.takeIf { it.isNotEmpty() }
                ?: detectedName
                ?: "Fichier M3U"

            val playlistId = dao.insertPlaylist(
                PlaylistEntity(
                    name = finalName,
                    source = uri.toString(),
                    isLocalFile = true,
                    rawContentCache = null,
                    channelCount = 0,
                    updatedAt = System.currentTimeMillis()
                )
            )
            try {
                val count = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { reader ->
                    streamReaderIntoPlaylist(reader, playlistId)
                } ?: throw IOException("Impossible de lire le fichier sélectionné")

                if (count == 0) {
                    throw IllegalArgumentException("Aucune chaîne trouvée dans ce fichier M3U.")
                }
                dao.updatePlaylistMeta(playlistId, count, System.currentTimeMillis(), rawCache = null)
                playlistId
            } catch (t: Throwable) {
                dao.deletePlaylistById(playlistId)
                throw t
            }
        }
    }

    suspend fun refreshPlaylist(playlistId: Long): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val playlist = dao.getPlaylistById(playlistId)
                ?: throw IllegalStateException("Liste introuvable.")

            val tempId = dao.insertPlaylist(
                PlaylistEntity(
                    name = "__tmp__",
                    source = "__tmp__:$playlistId:${System.nanoTime()}",
                    isLocalFile = playlist.isLocalFile,
                    rawContentCache = null,
                    channelCount = 0
                )
            )
            try {
                val count = when {
                    playlist.source == DEFAULT_PLAYLIST_SOURCE || playlist.source == LEGACY_DEFAULT_PLAYLIST_SOURCE -> {
                        BufferedReader(StringReader(DEFAULT_PLAYLIST_M3U)).use { reader ->
                            streamReaderIntoPlaylist(reader, tempId)
                        }
                    }
                    playlist.source == DEFAULT_FILMS_PLAYLIST_SOURCE -> {
                        val raw = readAssetM3u(DEFAULT_FILMS_ASSET)
                            ?: playlist.rawContentCache
                            ?: throw IOException("Playlist Films introuvable.")
                        BufferedReader(StringReader(raw)).use { reader ->
                            streamReaderIntoPlaylist(reader, tempId)
                        }
                    }
                    playlist.source == DEFAULT_SPORTS_PLAYLIST_SOURCE -> {
                        val raw = readAssetM3u(DEFAULT_SPORTS_ASSET)
                            ?: playlist.rawContentCache
                            ?: throw IOException("Playlist Sports introuvable.")
                        BufferedReader(StringReader(raw)).use { reader ->
                            streamReaderIntoPlaylist(reader, tempId)
                        }
                    }
                    playlist.source == SnrtChannels.PLAYLIST_SOURCE -> {
                        val refreshed = SnrtChannels.refreshConfigFromRemote(context)
                        val snrtM3u = SnrtChannels.toM3u(refreshed.channels)
                        BufferedReader(StringReader(snrtM3u)).use { reader ->
                            streamReaderIntoPlaylist(reader, tempId)
                        }
                    }
                    playlist.isLocalFile -> {
                        runCatching {
                            context.contentResolver.openInputStream(Uri.parse(playlist.source))
                                ?.bufferedReader()?.use { reader ->
                                    streamReaderIntoPlaylist(reader, tempId)
                                } ?: throw IOException("Impossible de lire le fichier")
                        }.getOrElse { err ->
                            val fallback = playlist.rawContentCache ?: throw err
                            dao.deleteChannelsForPlaylist(tempId)
                            BufferedReader(StringReader(fallback)).use { reader ->
                                streamReaderIntoPlaylist(reader, tempId)
                            }
                        }
                    }
                    else -> streamUrlIntoPlaylist(playlist.source, tempId)
                }

                if (count == 0) {
                    throw IllegalArgumentException("Aucune chaîne trouvée lors de l'actualisation.")
                }

                dao.swapStagingPlaylistChannels(
                    targetPlaylistId = playlistId,
                    tempPlaylistId = tempId,
                    count = count,
                    rawCache = null
                )
                count
            } catch (t: Throwable) {
                dao.deletePlaylistById(tempId)
                throw t
            }
        }
    }

    suspend fun renamePlaylist(playlistId: Long, newName: String) = withContext(Dispatchers.IO) {
        val trimmed = newName.trim()
        if (trimmed.isNotEmpty()) {
            dao.renamePlaylist(playlistId, trimmed)
        }
    }

    suspend fun deletePlaylist(playlistId: Long) = withContext(Dispatchers.IO) {
        dao.deletePlaylistById(playlistId)
    }

    private fun normalizeUrl(rawUrl: String): String {
        val trimmed = rawUrl.trim()
        require(trimmed.isNotEmpty()) { "L'adresse M3U ne peut pas être vide." }
        return if (trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true)
        ) {
            trimmed
        } else {
            "http://$trimmed"
        }
    }

    private fun streamUrlIntoPlaylist(url: String, playlistId: Long): Int {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "LiveIPTV/3.3 (Android)")
            .build()
        httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("Erreur réseau (${response.code})")
            }
            val reader = response.body?.charStream()?.buffered()
                ?: throw IOException("Réponse vide du serveur")
            return reader.use { streamReaderIntoPlaylist(it, playlistId) }
        }
    }

    private fun streamReaderIntoPlaylist(reader: BufferedReader, playlistId: Long): Int {
        var position = 0
        return M3uParser.parseStreaming(reader, batchSize = IMPORT_BATCH_SIZE) { batch ->
            val entities = batch.toEntities(playlistId, startPosition = position)
            position += entities.size
            runBlocking {
                dao.insertChannels(entities)
            }
        }
    }

    private fun queryDisplayName(uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0) cursor.getString(idx) else null
                    } else null
                }
        }.getOrNull()
    }

    private fun List<ParsedChannel>.toEntities(playlistId: Long, startPosition: Int): List<ChannelEntity> {
        return mapIndexed { index, ch ->
            ChannelEntity(
                playlistId = playlistId,
                position = startPosition + index,
                name = ch.name,
                groupTitle = ch.groupTitle,
                streamUrl = ch.streamUrl,
                logoUrl = ch.logoUrl,
                tvgId = ch.tvgId,
                userAgent = ch.userAgent,
                referrer = ch.referrer
            )
        }
    }
}
