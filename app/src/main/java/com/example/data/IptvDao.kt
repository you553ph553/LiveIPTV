package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface IptvDao {

    @Query("SELECT * FROM playlists ORDER BY updatedAt DESC, id DESC")
    fun observePlaylists(): Flow<List<PlaylistEntity>>

    @Query("SELECT * FROM playlists WHERE id = :playlistId")
    fun observePlaylist(playlistId: Long): Flow<PlaylistEntity?>

    @Query("SELECT * FROM playlists WHERE id = :playlistId")
    suspend fun getPlaylistById(playlistId: Long): PlaylistEntity?

    @Query("SELECT * FROM playlists WHERE source = :source LIMIT 1")
    suspend fun getPlaylistBySource(source: String): PlaylistEntity?

    @Query("SELECT * FROM channels WHERE playlistId = :playlistId ORDER BY position ASC")
    fun observeChannels(playlistId: Long): Flow<List<ChannelEntity>>

    @Query("SELECT * FROM channels WHERE playlistId = :playlistId ORDER BY position ASC")
    suspend fun getChannels(playlistId: Long): List<ChannelEntity>

    @Query("SELECT * FROM channels ORDER BY playlistId ASC, position ASC LIMIT 1")
    fun observeFirstChannel(): Flow<ChannelEntity?>

    @Query("SELECT * FROM channels ORDER BY playlistId ASC, position ASC LIMIT 1")
    suspend fun getFirstChannel(): ChannelEntity?

    @Query("SELECT COUNT(*) FROM channels WHERE streamUrl = :streamUrl")
    suspend fun countChannelsByUrl(streamUrl: String): Int

    @Query("SELECT EXISTS(SELECT 1 FROM channels)")
    fun observeHasChannels(): Flow<Boolean>

    @Query("SELECT * FROM channels WHERE isFavorite = 1 ORDER BY name COLLATE NOCASE ASC")
    fun observeFavoriteChannels(): Flow<List<ChannelEntity>>

    @Query("SELECT * FROM channels WHERE lastWatchedAt > 0 ORDER BY lastWatchedAt DESC LIMIT 20")
    fun observeRecentChannels(): Flow<List<ChannelEntity>>

    @Query("SELECT * FROM channels WHERE lastWatchedAt > 0 ORDER BY lastWatchedAt DESC LIMIT 1")
    suspend fun getLastWatchedChannel(): ChannelEntity?

    @Query(
        "SELECT * FROM channels ORDER BY CASE WHEN id = :preferredId THEN 0 ELSE 1 END, " +
            "lastWatchedAt DESC, playlistId ASC, position ASC LIMIT :limit"
    )
    suspend fun getMultiViewSeedChannels(preferredId: Long, limit: Int): List<ChannelEntity>

    @Query(
        "SELECT * FROM channels " +
            "WHERE (:query = '' OR name LIKE '%' || :query || '%' OR groupTitle LIKE '%' || :query || '%') " +
            "ORDER BY isFavorite DESC, name COLLATE NOCASE ASC LIMIT :limit"
    )
    suspend fun searchChannels(query: String, limit: Int): List<ChannelEntity>

    @Query("UPDATE channels SET lastWatchedAt = 0 WHERE lastWatchedAt > 0")
    suspend fun clearRecents()

    @Query("SELECT * FROM channels WHERE id = :channelId")
    suspend fun getChannelById(channelId: Long): ChannelEntity?

    @Query("UPDATE channels SET isFavorite = :isFavorite WHERE id = :channelId")
    suspend fun setChannelFavorite(channelId: Long, isFavorite: Boolean)

    @Query("UPDATE channels SET lastWatchedAt = :watchedAt WHERE id = :channelId")
    suspend fun markChannelWatched(channelId: Long, watchedAt: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPlaylist(playlist: PlaylistEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertChannels(channels: List<ChannelEntity>)

    @Transaction
    suspend fun insertChannelsChunked(channels: List<ChannelEntity>) {
        if (channels.isEmpty()) return
        channels.chunked(800).forEach { batch ->
            insertChannels(batch)
        }
    }

    @Query("DELETE FROM channels WHERE playlistId = :playlistId")
    suspend fun deleteChannelsForPlaylist(playlistId: Long)

    @Query("UPDATE playlists SET channelCount = :count, updatedAt = :updatedAt, rawContentCache = :rawCache WHERE id = :playlistId")
    suspend fun updatePlaylistMeta(playlistId: Long, count: Int, updatedAt: Long, rawCache: String?)

    @Query("UPDATE playlists SET name = :newName WHERE id = :playlistId")
    suspend fun renamePlaylist(playlistId: Long, newName: String)

    @Query("UPDATE playlists SET source = :newSource WHERE id = :playlistId")
    suspend fun updatePlaylistSource(playlistId: Long, newSource: String)

    @Query("DELETE FROM playlists WHERE id = :playlistId")
    suspend fun deletePlaylistById(playlistId: Long)

    @Transaction
    suspend fun replaceChannelsForPlaylist(
        playlistId: Long,
        channels: List<ChannelEntity>,
        rawCache: String?
    ) {
        val existing = getChannels(playlistId)
        val favUrls = existing.filter { it.isFavorite }.map { it.streamUrl }.toSet()
        val watchedByUrl = existing.filter { it.lastWatchedAt > 0L }
            .associate { it.streamUrl to it.lastWatchedAt }

        val merged = channels.map { ch ->
            ch.copy(
                isFavorite = ch.streamUrl in favUrls,
                lastWatchedAt = watchedByUrl[ch.streamUrl] ?: 0L
            )
        }

        deleteChannelsForPlaylist(playlistId)
        insertChannelsChunked(merged)
        updatePlaylistMeta(
            playlistId = playlistId,
            count = merged.size,
            updatedAt = System.currentTimeMillis(),
            rawCache = rawCache
        )
    }

    @Query("SELECT * FROM recordings ORDER BY createdAt DESC")
    fun observeRecordings(): Flow<List<RecordingEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRecording(recording: RecordingEntity): Long

    @Query("DELETE FROM recordings WHERE id = :id")
    suspend fun deleteRecordingById(id: Long)
}
