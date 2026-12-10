package com.example.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

class IptvRepository(
    private val context: Context,
    private val dao: IptvDao
) {
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    fun observePlaylists(): Flow<List<PlaylistEntity>> = dao.observePlaylists()

    fun observePlaylist(playlistId: Long): Flow<PlaylistEntity?> = dao.observePlaylist(playlistId)

    fun observeChannels(playlistId: Long): Flow<List<ChannelEntity>> = dao.observeChannels(playlistId)

    fun observeAllChannels(): Flow<List<ChannelEntity>> = dao.observeAllChannels()

    fun observeFavoriteChannels(): Flow<List<ChannelEntity>> = dao.observeFavoriteChannels()

    fun observeRecentChannels(): Flow<List<ChannelEntity>> = dao.observeRecentChannels()

    fun observeRecordings(): Flow<List<RecordingEntity>> = dao.observeRecordings()

    suspend fun getChannels(playlistId: Long): List<ChannelEntity> = dao.getChannels(playlistId)

    suspend fun toggleFavorite(channelId: Long): Boolean {
        val current = dao.getChannelById(channelId) ?: return false
        val next = !current.isFavorite
        dao.setChannelFavorite(channelId, next)
        return next
    }

    suspend fun getLastWatchedChannel(): ChannelEntity? = dao.getLastWatchedChannel()

    suspend fun clearRecents() {
        dao.clearRecents()
    }

    suspend fun markChannelWatched(channelId: Long) {
        dao.markChannelWatched(channelId, System.currentTimeMillis())
    }

    suspend fun saveRecording(recording: RecordingEntity): Long = dao.insertRecording(recording)

    suspend fun deleteRecording(recording: RecordingEntity) = withContext(Dispatchers.IO) {
        runCatching { File(recording.filePath).delete() }
        dao.deleteRecordingById(recording.id)
    }

    suspend fun addPlaylistFromUrl(rawUrl: String, customName: String?): Result<Long> = withContext(Dispatchers.IO) {
        runCatching {
            val normalizedUrl = normalizeUrl(rawUrl)
            val content = fetchUrlContent(normalizedUrl)
            val parsed = M3uParser.parse(content)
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
            dao.insertChannels(parsed.toEntities(playlistId))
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
            val content = readUriContent(uri)
            val parsed = M3uParser.parse(content)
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
                    rawContentCache = content.takeIf { it.length <= 1_500_000 },
                    channelCount = parsed.size,
                    updatedAt = System.currentTimeMillis()
                )
            )
            dao.insertChannels(parsed.toEntities(playlistId))
            playlistId
        }
    }

    suspend fun refreshPlaylist(playlistId: Long): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val playlist = dao.getPlaylistById(playlistId)
                ?: throw IllegalStateException("Liste introuvable.")

            val content = if (playlist.isLocalFile) {
                runCatching { readUriContent(Uri.parse(playlist.source)) }
                    .getOrElse { err ->
                        playlist.rawContentCache ?: throw err
                    }
            } else {
                fetchUrlContent(playlist.source)
            }

            val parsed = M3uParser.parse(content)
            if (parsed.isEmpty()) {
                throw IllegalArgumentException("Aucune chaîne trouvée lors de l'actualisation.")
            }

            val rawCache = if (playlist.isLocalFile) content.takeIf { it.length <= 1_500_000 } else null
            dao.replaceChannelsForPlaylist(
                playlistId = playlistId,
                channels = parsed.toEntities(playlistId),
                rawCache = rawCache
            )
            parsed.size
        }
    }

    suspend fun renamePlaylist(playlistId: Long, newName: String) {
        val trimmed = newName.trim()
        if (trimmed.isNotEmpty()) {
            dao.renamePlaylist(playlistId, trimmed)
        }
    }

    suspend fun deletePlaylist(playlistId: Long) {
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

    private fun fetchUrlContent(url: String): String {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "LiveIPTV/2.0 (Android)")
            .build()
        httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("Erreur réseau (${response.code})")
            }
            return response.body?.string() ?: throw IOException("Réponse vide du serveur")
        }
    }

    private fun readUriContent(uri: Uri): String {
        return context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            ?: throw IOException("Impossible de lire le fichier sélectionné")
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
