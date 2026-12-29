package com.example.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import java.util.Locale

object ChannelSortPriority {
    const val DEFAULT_PRIORITY = 100

    /**
     * Single source of truth for default channel priority order, computed once at import time
     * and stored in the indexed `channels.sortPriority` column (no SQL CASE/LOWER/LIKE sorting).
     */
    fun compute(
        name: String,
        groupTitle: String,
        tvgId: String? = null,
        streamUrl: String = ""
    ): Int {
        val lowerName = name.lowercase(Locale.ROOT)
        val lowerTvg = tvgId?.lowercase(Locale.ROOT).orEmpty()
        val lowerUrl = streamUrl.lowercase(Locale.ROOT)
        return when {
            lowerName == "al aoula" || lowerTvg.startsWith("alaoula") || lowerUrl.contains("73_aloula") -> 0
            lowerName == "2m" || lowerName.startsWith("2m (") || lowerTvg.startsWith("2m.ma") -> 1
            lowerTvg == "2mmonde.ma@sd" || lowerName.startsWith("2m monde (360") -> 2
            lowerTvg == "2mmonde.ma@plus1" || lowerName.startsWith("2m monde +1") -> 3
            lowerName.startsWith("2m monde") || lowerTvg.startsWith("2mmonde") -> 4
            lowerName == "arryadia" || lowerTvg.startsWith("arryadia") || lowerUrl.contains("73_arryadia") -> 5
            lowerName == "athaqafia" || lowerTvg.startsWith("athaqafia") || lowerUrl.contains("73_arrabia") -> 6
            lowerName == "al maghribia" || lowerTvg.startsWith("almaghribia") || lowerUrl.contains("73_almaghribia") -> 7
            lowerName == "assadissa" || lowerTvg.startsWith("assadissa") || lowerUrl.contains("73_assadissa") -> 8
            lowerName == "tamazight" || lowerTvg.startsWith("tamazight") || lowerUrl.contains("73_tamazight") -> 9
            lowerName == "laayoune" || lowerTvg.startsWith("laayoune") || lowerUrl.contains("73_laayoune") -> 10
            groupTitle == "Maroc" || groupTitle == "SNRT Maroc" -> 11
            else -> DEFAULT_PRIORITY
        }
    }

    const val SQL_CASE_EXPRESSION =
        "CASE " +
            "WHEN LOWER(name) = 'al aoula' OR tvgId LIKE 'AlAoula%' OR streamUrl LIKE '%73_aloula%' THEN 0 " +
            "WHEN LOWER(name) = '2m' OR LOWER(name) LIKE '2m (%' OR tvgId LIKE '2M.ma%' THEN 1 " +
            "WHEN tvgId = '2MMonde.ma@SD' OR LOWER(name) LIKE '2m monde (360%' THEN 2 " +
            "WHEN tvgId = '2MMonde.ma@Plus1' OR LOWER(name) LIKE '2m monde +1%' THEN 3 " +
            "WHEN LOWER(name) LIKE '2m monde%' OR tvgId LIKE '2MMonde%' THEN 4 " +
            "WHEN LOWER(name) = 'arryadia' OR tvgId LIKE 'Arryadia%' OR streamUrl LIKE '%73_arryadia%' THEN 5 " +
            "WHEN LOWER(name) = 'athaqafia' OR tvgId LIKE 'Athaqafia%' OR streamUrl LIKE '%73_arrabia%' THEN 6 " +
            "WHEN LOWER(name) = 'al maghribia' OR tvgId LIKE 'AlMaghribia%' OR streamUrl LIKE '%73_almaghribia%' THEN 7 " +
            "WHEN LOWER(name) = 'assadissa' OR tvgId LIKE 'Assadissa%' OR streamUrl LIKE '%73_assadissa%' THEN 8 " +
            "WHEN LOWER(name) = 'tamazight' OR tvgId LIKE 'Tamazight%' OR streamUrl LIKE '%73_tamazight%' THEN 9 " +
            "WHEN LOWER(name) = 'laayoune' OR tvgId LIKE 'Laayoune%' OR streamUrl LIKE '%73_laayoune%' THEN 10 " +
            "WHEN groupTitle IN ('Maroc', 'SNRT Maroc') THEN 11 " +
            "ELSE 100 " +
            "END"
}

@Entity(tableName = "playlists")
data class PlaylistEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val source: String,
    val isLocalFile: Boolean,
    val channelCount: Int = 0,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "channels",
    foreignKeys = [
        ForeignKey(
            entity = PlaylistEntity::class,
            parentColumns = ["id"],
            childColumns = ["playlistId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index("playlistId"),
        Index("isFavorite"),
        Index("lastWatchedAt"),
        Index("sortPriority"),
        Index(value = ["playlistId", "position"]),
        Index(value = ["playlistId", "groupTitle"]),
        Index(value = ["sortPriority", "playlistId", "position"]),
        Index(value = ["groupTitle", "sortPriority", "playlistId", "position"])
    ]
)
data class ChannelEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val playlistId: Long,
    val position: Int,
    val name: String,
    val groupTitle: String,
    val streamUrl: String,
    val logoUrl: String? = null,
    val tvgId: String? = null,
    val userAgent: String? = null,
    val referrer: String? = null,
    val isFavorite: Boolean = false,
    val lastWatchedAt: Long = 0L,
    @ColumnInfo(defaultValue = "100")
    val sortPriority: Int = ChannelSortPriority.DEFAULT_PRIORITY
)

@Entity(tableName = "recordings")
data class RecordingEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val channelName: String,
    val groupTitle: String,
    val filePath: String,
    val fileSizeBytes: Long = 0L,
    val durationMillis: Long = 0L,
    val createdAt: Long = System.currentTimeMillis()
)
