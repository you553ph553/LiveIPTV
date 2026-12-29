package com.example.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [PlaylistEntity::class, ChannelEntity::class, RecordingEntity::class],
    version = 5,
    exportSchema = false
)
abstract class IptvDatabase : RoomDatabase() {
    abstract fun iptvDao(): IptvDao

    companion object {
        @Volatile
        private var instance: IptvDatabase? = null

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE channels ADD COLUMN tvgId TEXT")
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE INDEX IF NOT EXISTS index_channels_playlistId_position ON channels(playlistId, position)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_channels_playlistId_groupTitle ON channels(playlistId, groupTitle)")
            }
        }

        /**
         * Drops `playlists.rawContentCache` purely in SQL (never read into Kotlin) and adds
         * indexed `channels.sortPriority` populated from existing rows, while preserving every
         * playlist, channel, favorite, and watch history entry.
         *
         * Channels are staged in a non-FK backup table before dropping `playlists` so
         * `ON DELETE CASCADE` never fires even when foreign keys are enabled inside Room's transaction.
         */
        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("DROP TABLE IF EXISTS playlists_new")
                db.execSQL(
                    "CREATE TABLE playlists_new (" +
                        "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "name TEXT NOT NULL, " +
                        "source TEXT NOT NULL, " +
                        "isLocalFile INTEGER NOT NULL, " +
                        "channelCount INTEGER NOT NULL, " +
                        "updatedAt INTEGER NOT NULL" +
                        ")"
                )
                db.execSQL(
                    "INSERT INTO playlists_new (id, name, source, isLocalFile, channelCount, updatedAt) " +
                        "SELECT id, name, source, isLocalFile, channelCount, updatedAt FROM playlists"
                )

                db.execSQL("DROP TABLE IF EXISTS channels_backup")
                db.execSQL(
                    "CREATE TABLE channels_backup (" +
                        "id INTEGER NOT NULL, " +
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
                        "sortPriority INTEGER NOT NULL DEFAULT 100" +
                        ")"
                )
                db.execSQL(
                    "INSERT INTO channels_backup (" +
                        "id, playlistId, position, name, groupTitle, streamUrl, " +
                        "logoUrl, tvgId, userAgent, referrer, isFavorite, lastWatchedAt, sortPriority" +
                        ") SELECT " +
                        "id, playlistId, position, name, groupTitle, streamUrl, " +
                        "logoUrl, tvgId, userAgent, referrer, isFavorite, lastWatchedAt, " +
                        ChannelSortPriority.SQL_CASE_EXPRESSION + " " +
                        "FROM channels"
                )

                db.execSQL("DROP TABLE channels")
                db.execSQL("DROP TABLE playlists")
                db.execSQL("ALTER TABLE playlists_new RENAME TO playlists")

                db.execSQL(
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
                        "sortPriority INTEGER NOT NULL DEFAULT 100, " +
                        "FOREIGN KEY(playlistId) REFERENCES playlists(id) ON DELETE CASCADE" +
                        ")"
                )
                db.execSQL(
                    "INSERT INTO channels (" +
                        "id, playlistId, position, name, groupTitle, streamUrl, " +
                        "logoUrl, tvgId, userAgent, referrer, isFavorite, lastWatchedAt, sortPriority" +
                        ") SELECT " +
                        "id, playlistId, position, name, groupTitle, streamUrl, " +
                        "logoUrl, tvgId, userAgent, referrer, isFavorite, lastWatchedAt, sortPriority " +
                        "FROM channels_backup"
                )
                db.execSQL("DROP TABLE channels_backup")

                db.execSQL("CREATE INDEX IF NOT EXISTS index_channels_playlistId ON channels(playlistId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_channels_isFavorite ON channels(isFavorite)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_channels_lastWatchedAt ON channels(lastWatchedAt)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_channels_sortPriority ON channels(sortPriority)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_channels_playlistId_position ON channels(playlistId, position)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_channels_playlistId_groupTitle ON channels(playlistId, groupTitle)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_channels_sortPriority_playlistId_position ON channels(sortPriority, playlistId, position)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_channels_groupTitle_sortPriority_playlistId_position ON channels(groupTitle, sortPriority, playlistId, position)")
            }
        }

        fun getInstance(context: Context): IptvDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    IptvDatabase::class.java,
                    "live_iptv.db"
                )
                    .addMigrations(MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5)
                    .build()
                    .also { instance = it }
            }
        }
    }
}
