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

    @Query("SELECT * FROM channels WHERE playlistId = :playlistId ORDER BY position ASC")
    fun observeChannels(playlistId: Long): Flow<List<ChannelEntity>>

    @Query("SELECT * FROM channels WHERE playlistId = :playlistId ORDER BY position ASC")
    suspend fun getChannels(playlistId: Long): List<ChannelEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPlaylist(playlist: PlaylistEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertChannels(channels: List<ChannelEntity>)

    @Query("DELETE FROM channels WHERE playlistId = :playlistId")
    suspend fun deleteChannelsForPlaylist(playlistId: Long)

    @Query("UPDATE playlists SET channelCount = :count, updatedAt = :updatedAt, rawContentCache = :rawCache WHERE id = :playlistId")
    suspend fun updatePlaylistMeta(playlistId: Long, count: Int, updatedAt: Long, rawCache: String?)

    @Query("UPDATE playlists SET name = :newName WHERE id = :playlistId")
    suspend fun renamePlaylist(playlistId: Long, newName: String)

    @Query("DELETE FROM playlists WHERE id = :playlistId")
    suspend fun deletePlaylistById(playlistId: Long)

    @Transaction
    suspend fun replaceChannelsForPlaylist(
        playlistId: Long,
        channels: List<ChannelEntity>,
        rawCache: String?
    ) {
        deleteChannelsForPlaylist(playlistId)
        if (channels.isNotEmpty()) {
            insertChannels(channels)
        }
        updatePlaylistMeta(
            playlistId = playlistId,
            count = channels.size,
            updatedAt = System.currentTimeMillis(),
            rawCache = rawCache
        )
    }
}
