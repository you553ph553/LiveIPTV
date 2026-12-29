package com.example

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.ChannelSortPriority
import com.example.data.IptvDatabase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RoomMigration4To5Test {

    @Test
    fun migration4To5_dropsRawContentCache_preservesData_andPopulatesSortPriority() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "migration_4_5_test.db"
        context.deleteDatabase(dbName)
        val dbFile = context.getDatabasePath(dbName)
        dbFile.parentFile?.mkdirs()

        // Create a real v4 SQLite schema with a huge rawContentCache blob
        SQLiteDatabase.openOrCreateDatabase(dbFile, null).use { raw ->
            raw.setForeignKeyConstraintsEnabled(true)
            raw.execSQL(
                "CREATE TABLE playlists (" +
                    "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "name TEXT NOT NULL, " +
                    "source TEXT NOT NULL, " +
                    "isLocalFile INTEGER NOT NULL, " +
                    "rawContentCache TEXT, " +
                    "channelCount INTEGER NOT NULL, " +
                    "updatedAt INTEGER NOT NULL" +
                    ")"
            )
            raw.execSQL(
                "CREATE TABLE channels (" +
                    "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "playlistId INTEGER NOT NULL, " +
                    "position INTEGER NOT NULL, " +
                    "name TEXT NOT NULL, " +
                    "groupTitle TEXT NOT NULL, " +
                    "streamUrl TEXT NOT NULL, " +
                    "logoUrl TEXT, " +
                    "tvgId TEXT, " +
                    "userAgent TEXT, " +
                    "referrer TEXT, " +
                    "isFavorite INTEGER NOT NULL, " +
                    "lastWatchedAt INTEGER NOT NULL, " +
                    "FOREIGN KEY(playlistId) REFERENCES playlists(id) ON DELETE CASCADE" +
                    ")"
            )
            raw.execSQL(
                "CREATE TABLE recordings (" +
                    "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "channelName TEXT NOT NULL, " +
                    "groupTitle TEXT NOT NULL, " +
                    "filePath TEXT NOT NULL, " +
                    "fileSizeBytes INTEGER NOT NULL, " +
                    "durationMillis INTEGER NOT NULL, " +
                    "createdAt INTEGER NOT NULL" +
                    ")"
            )
            raw.execSQL("CREATE INDEX index_channels_playlistId ON channels(playlistId)")
            raw.execSQL("CREATE INDEX index_channels_isFavorite ON channels(isFavorite)")
            raw.execSQL("CREATE INDEX index_channels_lastWatchedAt ON channels(lastWatchedAt)")
            raw.execSQL("CREATE INDEX index_channels_playlistId_position ON channels(playlistId, position)")
            raw.execSQL("CREATE INDEX index_channels_playlistId_groupTitle ON channels(playlistId, groupTitle)")

            val hugeBlob = "#EXTM3U\n" + "A".repeat(2_500_000)
            raw.execSQL(
                "INSERT INTO playlists (id, name, source, isLocalFile, rawContentCache, channelCount, updatedAt) " +
                    "VALUES (10, 'Films', 'liveiptv://default/films_fr_ar_en', 0, ?, 3, 1700000000000)",
                arrayOf(hugeBlob)
            )
            raw.execSQL(
                "INSERT INTO channels (id, playlistId, position, name, groupTitle, streamUrl, logoUrl, tvgId, userAgent, referrer, isFavorite, lastWatchedAt) " +
                    "VALUES (101, 10, 0, 'Cinema Action', 'Films', 'https://example.com/action.m3u8', NULL, NULL, NULL, NULL, 1, 1700000001111)"
            )
            raw.execSQL(
                "INSERT INTO channels (id, playlistId, position, name, groupTitle, streamUrl, logoUrl, tvgId, userAgent, referrer, isFavorite, lastWatchedAt) " +
                    "VALUES (102, 10, 1, 'Al Aoula', 'Maroc', 'https://cdn.example.com/73_aloula/index.m3u8', NULL, 'AlAoula.ma', NULL, NULL, 0, 0)"
            )
            raw.execSQL(
                "INSERT INTO channels (id, playlistId, position, name, groupTitle, streamUrl, logoUrl, tvgId, userAgent, referrer, isFavorite, lastWatchedAt) " +
                    "VALUES (103, 10, 2, '2M Monde (360p)', 'Maroc', 'https://cdn.example.com/2m.m3u8', NULL, '2MMonde.ma@SD', NULL, NULL, 1, 1700000002222)"
            )
            raw.version = 4
        }

        // Open with Room v5 (triggers MIGRATION_4_5 and strict TableInfo validation)
        val roomDb = Room.databaseBuilder(context, IptvDatabase::class.java, dbName)
            .addMigrations(IptvDatabase.MIGRATION_2_3, IptvDatabase.MIGRATION_3_4, IptvDatabase.MIGRATION_4_5)
            .build()

        try {
            val dao = roomDb.iptvDao()

            // Verify rawContentCache column no longer exists
            val cols = mutableSetOf<String>()
            roomDb.openHelper.writableDatabase.query("PRAGMA table_info(playlists)").use { c ->
                val nameIdx = c.getColumnIndexOrThrow("name")
                while (c.moveToNext()) cols.add(c.getString(nameIdx))
            }
            assertFalse("rawContentCache should be dropped", cols.contains("rawContentCache"))
            assertTrue(cols.contains("id"))
            assertTrue(cols.contains("name"))

            // Verify sortPriority index exists
            val indices = mutableSetOf<String>()
            roomDb.openHelper.writableDatabase.query("PRAGMA index_list(channels)").use { c ->
                val nameIdx = c.getColumnIndexOrThrow("name")
                while (c.moveToNext()) indices.add(c.getString(nameIdx))
            }
            assertTrue(indices.contains("index_channels_sortPriority"))
            assertTrue(indices.contains("index_channels_sortPriority_playlistId_position"))

            // Verify playlist, channels, favorites, history, and sortPriority survived
            val playlists = dao.observePlaylists().first()
            assertEquals(1, playlists.size)
            assertEquals("Films", playlists[0].name)
            assertEquals(10L, playlists[0].id)

            val allChannels = dao.getAllFilteredChannelsLimited(
                groupFilter = null,
                favoritesOnly = false,
                query = "",
                limit = 10
            )
            assertEquals(3, allChannels.size)
            assertEquals("Al Aoula", allChannels[0].name)
            assertEquals(0, allChannels[0].sortPriority)
            assertEquals("2M Monde (360p)", allChannels[1].name)
            assertEquals(2, allChannels[1].sortPriority)
            assertTrue(allChannels[1].isFavorite)
            assertEquals(1700000002222L, allChannels[1].lastWatchedAt)
            assertEquals("Cinema Action", allChannels[2].name)
            assertEquals(ChannelSortPriority.DEFAULT_PRIORITY, allChannels[2].sortPriority)
            assertTrue(allChannels[2].isFavorite)
            assertEquals(1700000001111L, allChannels[2].lastWatchedAt)
        } finally {
            roomDb.close()
            context.deleteDatabase(dbName)
        }
    }
}
