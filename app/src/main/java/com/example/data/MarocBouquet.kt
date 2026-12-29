package com.example.data

import androidx.compose.runtime.Immutable
import java.util.Locale

/**
 * Unified display model for the "Maroc" bouquet (SNRT channels + 2M variants + other
 * Moroccan channels from imported playlists), ordered with the user's preferred sequence:
 * Al Aoula -> 2M -> 2M Monde (360p) -> 2M Monde +1 (1080p) -> Arryadia -> other SNRT -> rest.
 */
@Immutable
data class MarocBouquetEntry(
    val id: String,
    val name: String,
    val logoUrl: String?,
    val tvgId: String?,
    val initials: String,
    val accentColor: String,
    val groupTitle: String = SnrtChannels.GROUP_NAME,
    val optional: Boolean = false,
    val entityId: Long? = null,
    val snrtChannel: SnrtChannels.SnrtChannel? = null,
    val qualityTag: String = "DIRECT"
)

object MarocBouquetBuilder {

    fun build(
        snrtChannels: List<SnrtChannels.SnrtChannel>,
        dbMarocChannels: List<ChannelEntity>
    ): List<MarocBouquetEntry> {
        val entries = mutableListOf<MarocBouquetEntry>()
        val seenKeys = HashSet<String>()

        // 1. Add SNRT EasyBroadcast bouquet channels first (preferring DB match if already seeded)
        for (snrt in snrtChannels) {
            val streamKey = normalizeKey(snrt.baseUrl)
            val nameKey = normalizeNameKey(snrt.name)
            val matchedEntity = dbMarocChannels.firstOrNull { ch ->
                ch.streamUrl.contains(snrt.streamId, ignoreCase = true) ||
                    normalizeKey(ch.streamUrl) == streamKey ||
                    normalizeNameKey(ch.name) == nameKey
            }
            if (!seenKeys.add("name:$nameKey")) continue
            seenKeys.add("url:$streamKey")
            matchedEntity?.let { seenKeys.add("url:${normalizeKey(it.streamUrl)}") }

            entries += MarocBouquetEntry(
                id = "snrt_${snrt.id}",
                name = snrt.name,
                logoUrl = snrt.logoUrl ?: matchedEntity?.logoUrl,
                tvgId = snrt.tvgId ?: matchedEntity?.tvgId,
                initials = snrt.initials,
                accentColor = accentForChannel(snrt.name, snrt.accentColor),
                groupTitle = SnrtChannels.GROUP_NAME,
                optional = snrt.optional,
                entityId = matchedEntity?.id,
                snrtChannel = snrt,
                qualityTag = qualityTagForName(snrt.name, defaultTag = "HLS")
            )
        }

        // 2. Include 2M, 2M Monde variants, and all other Moroccan channels from DB playlists
        for (ch in dbMarocChannels) {
            val nameKey = normalizeNameKey(ch.name)
            val urlKey = normalizeKey(ch.streamUrl)
            if (seenKeys.contains("url:$urlKey")) continue
            // Deduplicate exact same name unless it's a distinct 2M variant (360p vs +1 1080p)
            val is2mVariant = nameKey.contains("2m")
            if (!is2mVariant && seenKeys.contains("name:$nameKey")) continue

            seenKeys.add("url:$urlKey")
            seenKeys.add("name:$nameKey")

            val isRegionalOptional = nameKey.contains("tamazight") || nameKey.contains("laayoune")
            entries += MarocBouquetEntry(
                id = "db_${ch.id}",
                name = ch.name,
                logoUrl = ch.logoUrl,
                tvgId = ch.tvgId,
                initials = initialsForChannel(ch.name),
                accentColor = accentForChannel(ch.name, "#0E7490"),
                groupTitle = SnrtChannels.GROUP_NAME,
                optional = isRegionalOptional,
                entityId = ch.id,
                snrtChannel = null,
                qualityTag = qualityTagForName(ch.name, defaultTag = "DIRECT")
            )
        }

        return entries.sortedWith(
            compareBy<MarocBouquetEntry> { priorityRank(it) }
                .thenBy { it.name.lowercase(Locale.ROOT) }
        )
    }

    fun accentForChannel(name: String, fallback: String): String {
        val lower = name.lowercase(Locale.ROOT)
        return when {
            lower.contains("al aoula") || lower.contains("aloula") -> "#1E60D5"
            lower.contains("2m") -> "#E11D48"
            lower.contains("arryadia") -> "#0E9F6E"
            lower.contains("athaqafia") || lower.contains("arrabia") -> "#7C3AED"
            lower.contains("maghribia") -> "#DC2626"
            lower.contains("assadissa") -> "#0D9488"
            lower.contains("tamazight") -> "#D97706"
            lower.contains("laayoune") -> "#2563EB"
            lower.contains("medi 1") || lower.contains("medi1") -> "#0284C7"
            else -> fallback
        }
    }

    fun qualityTagForName(name: String, defaultTag: String = "DIRECT"): String {
        val lower = name.lowercase(Locale.ROOT)
        return when {
            lower.contains("+1") && lower.contains("1080") -> "1080p • +1"
            lower.contains("1080") -> "1080p HD"
            lower.contains("720") -> "720p HD"
            lower.contains("360") -> "360p"
            lower.contains("+1") -> "+1"
            lower.contains("4k") || lower.contains("uhd") -> "4K"
            lower.contains("hd") -> "HD"
            else -> defaultTag
        }
    }

    private fun priorityRank(entry: MarocBouquetEntry): Int {
        val lower = entry.name.lowercase(Locale.ROOT)
        val tvg = entry.tvgId?.lowercase(Locale.ROOT).orEmpty()
        return when {
            lower == "al aoula" || tvg.startsWith("alaoula") -> 0
            lower == "2m" || lower.startsWith("2m (") || tvg.startsWith("2m.ma") -> 1
            tvg == "2mmonde.ma@sd" || lower.startsWith("2m monde (360") -> 2
            tvg == "2mmonde.ma@plus1" || lower.startsWith("2m monde +1") -> 3
            lower.startsWith("2m monde") || tvg.startsWith("2mmonde") -> 4
            lower.contains("arryadia") || tvg.startsWith("arryadia") -> 5
            lower.contains("athaqafia") || tvg.startsWith("athaqafia") -> 6
            lower.contains("al maghribia") || tvg.startsWith("almaghribia") -> 7
            lower.contains("assadissa") || tvg.startsWith("assadissa") -> 8
            lower.contains("tamazight") || tvg.startsWith("tamazight") -> 9
            lower.contains("laayoune") || tvg.startsWith("laayoune") -> 10
            else -> 11
        }
    }

    private fun normalizeKey(url: String): String =
        SnrtChannels.normalizeStreamUrl(url).trim().lowercase(Locale.ROOT).substringBefore('?')

    private val WHITESPACE_REGEX = Regex("""\s+""")

    private fun normalizeNameKey(name: String): String =
        name.trim().lowercase(Locale.ROOT).replace(WHITESPACE_REGEX, " ")

    private fun initialsForChannel(name: String): String {
        val trimmed = name.trim()
        if (trimmed.startsWith("2M", ignoreCase = true)) return "2M"
        val words = trimmed.split(WHITESPACE_REGEX).filter { it.isNotBlank() }
        return when {
            words.size >= 2 -> "${words[0].first()}${words[1].first()}".uppercase(Locale.ROOT)
            trimmed.length >= 2 -> trimmed.take(2).uppercase(Locale.ROOT)
            else -> trimmed.uppercase(Locale.ROOT).ifEmpty { "TV" }
        }
    }
}
