package com.example.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.io.File
import java.io.IOException

class IptvRepository(
    private val context: Context,
    private val dao: IptvDao
) {
    companion object {
        private const val DEFAULT_PLAYLIST_SOURCE = "liveiptv://default/2m"
        private const val DEFAULT_PLAYLIST_NAME = "Maroc"
        private const val DEFAULT_CHANNEL_URL =
            "https://d2qh3gh0k5vp3v.cloudfront.net/v1/master/3722c60a815c199d9c0ef36c5b73da68a62b09d1/cc-n6pess5lwbghr/2M_ES.m3u8"
        private val DEFAULT_PLAYLIST_M3U = """
            #EXTM3U
            #EXTINF:-1 tvg-logo="http://venolie.com/navo/images/2m.webp" group-title="Maroc",2M
            $DEFAULT_CHANNEL_URL
        """.trimIndent()
    }

    private val httpClient get() = NetworkClient.okHttp

    fun observePlaylists(): Flow<List<PlaylistEntity>> = dao.observePlaylists()

    fun observePlaylist(playlistId: Long): Flow<PlaylistEntity?> = dao.observePlaylist(playlistId)

    fun observeChannels(playlistId: Long): Flow<List<ChannelEntity>> = dao.observeChannels(playlistId)

    fun observeFirstChannel(): Flow<ChannelEntity?> = dao.observeFirstChannel()

    fun observeHasChannels(): Flow<Boolean> = dao.observeHasChannels()

    fun observeFavoriteChannels(): Flow<List<ChannelEntity>> = dao.observeFavoriteChannels()

    fun observeRecentChannels(): Flow<List<ChannelEntity>> = dao.observeRecentChannels()

    fun observeRecordings(): Flow<List<RecordingEntity>> = dao.observeRecordings()

    suspend fun getChannels(playlistId: Long): List<ChannelEntity> = withContext(Dispatchers.IO) {
        dao.getChannels(playlistId)
    }

    suspend fun getChannelById(channelId: Long): ChannelEntity? = withContext(Dispatchers.IO) {
        dao.getChannelById(channelId)
    }

    suspend fun getMultiViewSeedChannels(preferredId: Long, limit: Int): List<ChannelEntity> =
        withContext(Dispatchers.IO) {
            dao.getMultiViewSeedChannels(preferredId, limit)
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
        if (settingsStore.isDefaultPlaylistSeeded()) return@withContext
        if (dao.countChannelsByUrl(DEFAULT_CHANNEL_URL) == 0) {
            val parsed = M3uParser.parse(DEFAULT_PLAYLIST_M3U)
            if (parsed.isNotEmpty()) {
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
                dao.insertChannelsChunked(parsed.toEntities(playlistId))
            }
        }
        settingsStore.markDefaultPlaylistSeeded()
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
            val parsed = parseUrlStream(normalizedUrl)
            if (parsed.isEmpty()) {
                throw IllegalArgumentException("Aucune chaîne trouvée dans cette liste M3U.")
            }

            val finalName = customName?.trim()?.takeIf { it.isNotEmpty() }
                ?: M3uParser.inferPlaylistNameFromUrl(normalizedUrl)

            val playlistId = dao.insertPlaylist(
                PlaylistEntity(
                    name = finalName,
                    source = normalizedUrl,
                    isLocalFile = false,
                    rawContentCache = null,
                    channelCount = parsed.size,
                    updatedAt = System.currentTimeMillis()
                )
            )
            dao.insertChannelsChunked(parsed.toEntities(playlistId))
            playlistId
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
            val parsed = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use {
                M3uParser.parse(it)
            } ?: throw IOException("Impossible de lire le fichier sélectionné")

            if (parsed.isEmpty()) {
                throw IllegalArgumentException("Aucune chaîne trouvée dans ce fichier M3U.")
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
                    channelCount = parsed.size,
                    updatedAt = System.currentTimeMillis()
                )
            )
            dao.insertChannelsChunked(parsed.toEntities(playlistId))
            playlistId
        }
    }

    suspend fun refreshPlaylist(playlistId: Long): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val playlist = dao.getPlaylistById(playlistId)
                ?: throw IllegalStateException("Liste introuvable.")

            val parsed = when {
                playlist.source == DEFAULT_PLAYLIST_SOURCE -> M3uParser.parse(DEFAULT_PLAYLIST_M3U)
                playlist.isLocalFile -> {
                    runCatching {
                        context.contentResolver.openInputStream(Uri.parse(playlist.source))
                            ?.bufferedReader()?.use { M3uParser.parse(it) }
                            ?: throw IOException("Impossible de lire le fichier")
                    }.getOrElse { err ->
                        val fallback = playlist.rawContentCache ?: throw err
                        M3uParser.parse(fallback)
                    }
                }
                else -> parseUrlStream(playlist.source)
            }

            if (parsed.isEmpty()) {
                throw IllegalArgumentException("Aucune chaîne trouvée lors de l'actualisation.")
            }

            dao.replaceChannelsForPlaylist(
                playlistId = playlistId,
                channels = parsed.toEntities(playlistId),
                rawCache = null
            )
            parsed.size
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

    private fun parseUrlStream(url: String): List<ParsedChannel> {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "LiveIPTV/3.0 (Android)")
            .build()
        httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("Erreur réseau (${response.code})")
            }
            val reader = response.body?.charStream()?.buffered()
                ?: throw IOException("Réponse vide du serveur")
            return reader.use { M3uParser.parse(it) }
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

    private fun List<ParsedChannel>.toEntities(playlistId: Long): List<ChannelEntity> {
        return mapIndexed { index, ch ->
            ChannelEntity(
                playlistId = playlistId,
                position = index,
                name = ch.name,
                groupTitle = ch.groupTitle,
                streamUrl = ch.streamUrl,
                logoUrl = ch.logoUrl,
                userAgent = ch.userAgent,
                referrer = ch.referrer
            )
        }
    }
}
