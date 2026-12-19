package com.example.player

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.TrackGroup
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import java.util.Locale

data class VideoQualityOption(
    val id: String,
    val label: String,
    val details: String,
    val width: Int,
    val height: Int,
    val bitrate: Int,
    val frameRate: Float,
    val mediaTrackGroup: TrackGroup,
    val trackIndex: Int,
    val isSelected: Boolean
)

@OptIn(UnstableApi::class)
object VideoQualityHelper {

    /**
     * Extracts supported video qualities from Media3 [Tracks], deduplicated by resolution
     * (keeping the highest-bitrate variant per height) and sorted from highest to lowest.
     */
    fun extractQualities(tracks: Tracks): List<VideoQualityOption> {
        val byHeight = LinkedHashMap<Int, VideoQualityOption>()

        for (group in tracks.groups) {
            if (group.type != C.TRACK_TYPE_VIDEO) continue
            for (index in 0 until group.length) {
                if (!group.isTrackSupported(index)) continue
                val format = group.getTrackFormat(index)
                val height = format.height
                if (height <= 0) continue

                val width = if (format.width > 0) format.width else 0
                val bitrate = if (format.bitrate > 0) format.bitrate else 0
                val fps = if (format.frameRate > 0f) format.frameRate else 0f
                val isSelected = group.isTrackSelected(index)

                val candidate = VideoQualityOption(
                    id = "${width}x${height}_${bitrate}",
                    label = formatHeightLabel(height),
                    details = buildDetails(width, height, fps, bitrate),
                    width = width,
                    height = height,
                    bitrate = bitrate,
                    frameRate = fps,
                    mediaTrackGroup = group.mediaTrackGroup,
                    trackIndex = index,
                    isSelected = isSelected
                )

                val existing = byHeight[height]
                if (existing == null ||
                    candidate.bitrate > existing.bitrate ||
                    (candidate.bitrate == existing.bitrate && candidate.isSelected && !existing.isSelected)
                ) {
                    byHeight[height] = if (existing?.isSelected == true && !candidate.isSelected) {
                        candidate.copy(isSelected = true)
                    } else {
                        candidate
                    }
                }
            }
        }

        return byHeight.values.sortedWith(
            compareByDescending<VideoQualityOption> { it.height }
                .thenByDescending { it.bitrate }
        )
    }

    /**
     * Applies a specific video quality override to [player], or restores automatic ABR selection
     * when [option] is null.
     */
    fun applyQuality(player: ExoPlayer, option: VideoQualityOption?) {
        val builder = player.trackSelectionParameters.buildUpon()
            .clearOverridesOfType(C.TRACK_TYPE_VIDEO)
        if (option != null) {
            builder.addOverride(TrackSelectionOverride(option.mediaTrackGroup, listOf(option.trackIndex)))
        }
        player.trackSelectionParameters = builder.build()
    }

    fun formatHeightLabel(height: Int): String {
        return when {
            height >= 2000 -> "4K (${height}p)"
            height in 1400..1500 -> "1440p"
            height in 1050..1120 -> "1080p"
            height in 700..740 -> "720p"
            height in 560..590 -> "576p"
            height in 520..550 -> "540p"
            height in 460..500 -> "480p"
            height in 340..380 -> "360p"
            height in 220..260 -> "240p"
            else -> "${height}p"
        }
    }

    fun formatShortBadge(height: Int): String {
        return when {
            height >= 2000 -> "4K"
            height in 1400..1500 -> "1440p"
            height in 1050..1120 -> "1080p"
            height in 700..740 -> "720p"
            height in 560..590 -> "576p"
            height in 520..550 -> "540p"
            height in 460..500 -> "480p"
            height in 340..380 -> "360p"
            height in 220..260 -> "240p"
            else -> "${height}p"
        }
    }

    private fun buildDetails(width: Int, height: Int, fps: Float, bitrate: Int): String {
        val parts = mutableListOf<String>()
        val tier = when {
            height >= 2000 -> "Ultra HD"
            height >= 1400 -> "QHD"
            height >= 1000 -> "Full HD"
            height >= 700 -> "HD"
            height >= 460 -> "SD"
            else -> "Économique"
        }
        parts.add(tier)
        if (width > 0 && height > 0) {
            parts.add("${width}×${height}")
        }
        if (fps >= 1f) {
            val rounded = if (fps % 1f < 0.1f) fps.toInt().toString() else String.format(Locale.US, "%.0f", fps)
            parts.add("$rounded fps")
        }
        if (bitrate > 0) {
            val mbps = bitrate / 1_000_000f
            val formatted = if (mbps >= 1f) {
                String.format(Locale.US, "%.1f Mbps", mbps)
            } else {
                "${bitrate / 1_000} kbps"
            }
            parts.add(formatted)
        }
        return parts.joinToString(" • ")
    }
}
