package com.example.data

import androidx.paging.PagingSource
import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

data class GroupCountRow(
    val groupTitle: String,
    val count: Int
)

private const val DEFAULT_CHANNEL_PRIORITY_ORDER =
    "sortPriority ASC, playlistId ASC, position ASC"

@Dao
interface IptvDao {

    @Query(
        "SELECT id, name, source, isLocalFile, channelCount, updatedAt " +
            "FROM playlists WHERE source NOT LIKE '__tmp__:%' ORDER BY updatedAt DESC, id DESC"
    )
    fun observePlaylists(): Flow<List<PlaylistEntity>>

    @Query(
        "SELECT id, name, source, isLocalFile, channelCount, updatedAt " +
            "FROM playlists WHERE id = :playlistId"
    )
    fun observePlaylist(playlistId: Long): Flow<PlaylistEntity?>

    @Query(
        "SELECT id, name, source, isLocalFile, channelCount, updatedAt " +
            "FROM playlists WHERE id = :playlistId"
    )
    suspend fun getPlaylistById(playlistId: Long): PlaylistEntity?

    @Query(
        "SELECT id, name, source, isLocalFile, channelCount, updatedAt " +
            "FROM playlists WHERE source = :source LIMIT 1"
    )
    suspend fun getPlaylistBySource(source: String): PlaylistEntity?

    @Query("SELECT groupTitle, COUNT(*) AS count FROM channels WHERE playlistId = :playlistId GROUP BY groupTitle ORDER BY groupTitle COLLATE NOCASE ASC")
    fun observeGroupCounts(playlistId: Long): Flow<List<GroupCountRow>>

    @Query("SELECT COUNT(*) FROM channels WHERE playlistId = :playlistId")
    fun observePlaylistChannelCount(playlistId: Long): Flow<Int>

    @Query("SELECT COUNT(*) FROM channels WHERE playlistId = :playlistId AND isFavorite = 1")
    fun observePlaylistFavoriteCount(playlistId: Long): Flow<Int>

    @Query(
        "SELECT * FROM channels WHERE playlistId = :playlistId " +
            "AND (:favoritesOnly = 0 OR isFavorite = 1) " +
            "AND (:groupFilter IS NULL OR groupTitle = :groupFilter) " +
            "AND (:query = '' OR name LIKE '%' || :query || '%' OR groupTitle LIKE '%' || :query || '%') " +
            "ORDER BY position ASC"
    )
    fun pagingFilteredChannels(
        playlistId: Long,
        groupFilter: String?,
        favoritesOnly: Boolean,
        query: String
    ): PagingSource<Int, ChannelEntity>

    @Query(
        "SELECT * FROM channels WHERE playlistId = :playlistId " +
            "AND (:favoritesOnly = 0 OR isFavorite = 1) " +
            "AND (:groupFilter IS NULL OR groupTitle = :groupFilter) " +
            "AND (:query = '' OR name LIKE '%' || :query || '%' OR groupTitle LIKE '%' || :query || '%') " +
            "ORDER BY position ASC LIMIT :limit"
    )
    fun observeFilteredChannels(
        playlistId: Long,
        groupFilter: String?,
        favoritesOnly: Boolean,
        query: String,
        limit: Int
    ): Flow<List<ChannelEntity>>

    @Query(
        "SELECT COUNT(*) FROM channels WHERE playlistId = :playlistId " +
            "AND (:favoritesOnly = 0 OR isFavorite = 1) " +
            "AND (:groupFilter IS NULL OR groupTitle = :groupFilter) " +
            "AND (:query = '' OR name LIKE '%' || :query || '%' OR groupTitle LIKE '%' || :query || '%')"
    )
    fun observeFilteredChannelsCount(
        playlistId: Long,
        groupFilter: String?,
        favoritesOnly: Boolean,
        query: String
    ): Flow<Int>

    @Query(
        "SELECT * FROM channels WHERE playlistId = :playlistId " +
            "AND (:favoritesOnly = 0 OR isFavorite = 1) " +
            "AND (:groupFilter IS NULL OR groupTitle = :groupFilter) " +
            "AND (:query = '' OR name LIKE '%' || :query || '%' OR groupTitle LIKE '%' || :query || '%') " +
            "ORDER BY position ASC LIMIT :limit"
    )
    suspend fun getFilteredChannelsLimited(
        playlistId: Long,
        groupFilter: String?,
        favoritesOnly: Boolean,
        query: String,
        limit: Int
    ): List<ChannelEntity>

    @Query(
        "SELECT groupTitle, COUNT(*) AS count FROM channels " +
            "GROUP BY groupTitle " +
            "ORDER BY MIN(sortPriority) ASC, groupTitle COLLATE NOCASE ASC"
    )
    fun observeAllGroupCounts(): Flow<List<GroupCountRow>>

    @Query("SELECT COUNT(*) FROM channels")
    fun observeAllChannelCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM channels WHERE isFavorite = 1")
    fun observeAllFavoriteCount(): Flow<Int>

    @Query(
        "SELECT * FROM channels " +
            "WHERE (:favoritesOnly = 0 OR isFavorite = 1) " +
            "AND (:groupFilter IS NULL OR groupTitle = :groupFilter) " +
            "AND (:query = '' OR name LIKE '%' || :query || '%' OR groupTitle LIKE '%' || :query || '%') " +
            "ORDER BY $DEFAULT_CHANNEL_PRIORITY_ORDER"
    )
    fun pagingAllFilteredChannels(
        groupFilter: String?,
        favoritesOnly: Boolean,
        query: String
    ): PagingSource<Int, ChannelEntity>

    @Query(
        "SELECT * FROM channels " +
            "WHERE (:favoritesOnly = 0 OR isFavorite = 1) " +
            "AND (:groupFilter IS NULL OR groupTitle = :groupFilter) " +
            "AND (:query = '' OR name LIKE '%' || :query || '%' OR groupTitle LIKE '%' || :query || '%') " +
            "ORDER BY $DEFAULT_CHANNEL_PRIORITY_ORDER LIMIT :limit"
    )
    fun observeAllFilteredChannels(
        groupFilter: String?,
        favoritesOnly: Boolean,
        query: String,
        limit: Int
    ): Flow<List<ChannelEntity>>

    @Query(
        "SELECT COUNT(*) FROM channels " +
            "WHERE (:favoritesOnly = 0 OR isFavorite = 1) " +
            "AND (:groupFilter IS NULL OR groupTitle = :groupFilter) " +
            "AND (:query = '' OR name LIKE '%' || :query || '%' OR groupTitle LIKE '%' || :query || '%')"
    )
    fun observeAllFilteredChannelsCount(
        groupFilter: String?,
        favoritesOnly: Boolean,
        query: String
    ): Flow<Int>

    @Query(
        "SELECT * FROM channels " +
            "WHERE (:favoritesOnly = 0 OR isFavorite = 1) " +
            "AND (:groupFilter IS NULL OR groupTitle = :groupFilter) " +
            "AND (:query = '' OR name LIKE '%' || :query || '%' OR groupTitle LIKE '%' || :query || '%') " +
            "ORDER BY $DEFAULT_CHANNEL_PRIORITY_ORDER LIMIT :limit"
    )
    suspend fun getAllFilteredChannelsLimited(
        groupFilter: String?,
        favoritesOnly: Boolean,
        query: String,
        limit: Int
    ): List<ChannelEntity>

    @Query(
        "SELECT * FROM channels WHERE isFavorite = 1 " +
            "AND (:query = '' OR name LIKE '%' || :query || '%' OR groupTitle LIKE '%' || :query || '%') " +
            "ORDER BY name COLLATE NOCASE ASC"
    )
    fun pagingFilteredFavoriteChannels(query: String): PagingSource<Int, ChannelEntity>

    @Query(
        "SELECT * FROM channels WHERE isFavorite = 1 " +
            "AND (:query = '' OR name LIKE '%' || :query || '%' OR groupTitle LIKE '%' || :query || '%') " +
            "ORDER BY name COLLATE NOCASE ASC LIMIT :limit"
    )
    fun observeFilteredFavoriteChannels(query: String, limit: Int): Flow<List<ChannelEntity>>

    @Query(
        "SELECT COUNT(*) FROM channels WHERE isFavorite = 1 " +
            "AND (:query = '' OR name LIKE '%' || :query || '%' OR groupTitle LIKE '%' || :query || '%')"
    )
    fun observeFilteredFavoriteChannelsCount(query: String): Flow<Int>

    @Query("SELECT * FROM channels ORDER BY $DEFAULT_CHANNEL_PRIORITY_ORDER LIMIT 1")
    fun observeFirstChannel(): Flow<ChannelEntity?>

    @Query("SELECT * FROM channels ORDER BY $DEFAULT_CHANNEL_PRIORITY_ORDER LIMIT 1")
    suspend fun getFirstChannel(): ChannelEntity?

    @Query("SELECT EXISTS(SELECT 1 FROM channels)")
    fun observeHasChannels(): Flow<Boolean>

    @Query("SELECT * FROM channels WHERE isFavorite = 1 ORDER BY name COLLATE NOCASE ASC LIMIT 200")
    fun observeFavoriteChannels(): Flow<List<ChannelEntity>>

    @Query("SELECT * FROM channels WHERE lastWatchedAt > 0 ORDER BY lastWatchedAt DESC LIMIT 20")
    fun observeRecentChannels(): Flow<List<ChannelEntity>>

    @Query("SELECT * FROM channels WHERE lastWatchedAt > 0 ORDER BY lastWatchedAt DESC LIMIT 1")
    suspend fun getLastWatchedChannel(): ChannelEntity?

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
        channels.chunked(500).forEach { batch ->
            insertChannels(batch)
        }
    }

    @Query("DELETE FROM channels WHERE playlistId = :playlistId")
    suspend fun deleteChannelsForPlaylist(playlistId: Long)

    @Query("UPDATE playlists SET channelCount = :count, updatedAt = :updatedAt WHERE id = :playlistId")
    suspend fun updatePlaylistMeta(playlistId: Long, count: Int, updatedAt: Long)

    @Query("UPDATE playlists SET name = :newName WHERE id = :playlistId")
    suspend fun renamePlaylist(playlistId: Long, newName: String)

    @Query("UPDATE playlists SET source = :newSource WHERE id = :playlistId")
    suspend fun updatePlaylistSource(playlistId: Long, newSource: String)

    @Query("DELETE FROM playlists WHERE id = :playlistId")
    suspend fun deletePlaylistById(playlistId: Long)

    @Query("DELETE FROM playlists WHERE source LIKE '__tmp__:%'")
    suspend fun cleanupStaleTempPlaylists()

    @Query(
        "UPDATE channels SET isFavorite = 1 " +
            "WHERE playlistId = :tempPlaylistId " +
            "AND streamUrl IN (SELECT streamUrl FROM channels WHERE playlistId = :targetPlaylistId AND isFavorite = 1)"
    )
    suspend fun copyFavoritesToStaging(targetPlaylistId: Long, tempPlaylistId: Long)

    @Query(
        "UPDATE channels SET lastWatchedAt = (" +
            "SELECT c2.lastWatchedAt FROM channels c2 " +
            "WHERE c2.playlistId = :targetPlaylistId AND c2.streamUrl = channels.streamUrl AND c2.lastWatchedAt > 0 " +
            "LIMIT 1" +
            ") WHERE playlistId = :tempPlaylistId " +
            "AND streamUrl IN (SELECT streamUrl FROM channels WHERE playlistId = :targetPlaylistId AND lastWatchedAt > 0)"
    )
    suspend fun copyLastWatchedToStaging(targetPlaylistId: Long, tempPlaylistId: Long)

    @Query("UPDATE channels SET playlistId = :targetPlaylistId WHERE playlistId = :tempPlaylistId")
    suspend fun moveChannelsToPlaylist(tempPlaylistId: Long, targetPlaylistId: Long)

    /**
     * Atomically swaps channels streamed into a temporary staging playlist while preserving
     * favorites and last-watched timestamps strictly inside SQLite (zero full-list RAM).
     */
    @Transaction
    suspend fun swapStagingPlaylistChannels(
        targetPlaylistId: Long,
        tempPlaylistId: Long,
        count: Int
    ) {
        copyFavoritesToStaging(targetPlaylistId, tempPlaylistId)
        copyLastWatchedToStaging(targetPlaylistId, tempPlaylistId)
        deleteChannelsForPlaylist(targetPlaylistId)
        moveChannelsToPlaylist(tempPlaylistId, targetPlaylistId)
        updatePlaylistMeta(
            playlistId = targetPlaylistId,
            count = count,
            updatedAt = System.currentTimeMillis()
        )
        deletePlaylistById(tempPlaylistId)
    }

    @Transaction
    suspend fun replaceChannelsForPlaylist(
        playlistId: Long,
        channels: List<ChannelEntity>
    ) {
        val tempId = insertPlaylist(
            PlaylistEntity(
                name = "__tmp__",
                source = "__tmp__:$playlistId:${System.nanoTime()}",
                isLocalFile = true,
                channelCount = 0
            )
        )
        try {
            val staged = channels.map { it.copy(playlistId = tempId) }
            insertChannelsChunked(staged)
            swapStagingPlaylistChannels(
                targetPlaylistId = playlistId,
                tempPlaylistId = tempId,
                count = staged.size
            )
        } catch (t: Throwable) {
            deletePlaylistById(tempId)
            throw t
        }
    }

    @Query("SELECT * FROM recordings ORDER BY createdAt DESC")
    fun observeRecordings(): Flow<List<RecordingEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRecording(recording: RecordingEntity): Long

    @Query("DELETE FROM recordings WHERE id = :id")
    suspend fun deleteRecordingById(id: Long)
}
