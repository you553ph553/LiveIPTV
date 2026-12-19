package com.example.data

import java.io.BufferedReader
import java.io.StringReader

data class ParsedChannel(
    val name: String,
    val groupTitle: String,
    val streamUrl: String,
    val logoUrl: String? = null,
    val tvgId: String? = null,
    val userAgent: String? = null,
    val referrer: String? = null
)

object M3uParser {

    fun parse(rawContent: String): List<ParsedChannel> {
        return BufferedReader(StringReader(rawContent)).use { parse(it) }
    }

    /**
     * Streams lines directly from a BufferedReader and extracts #EXTINF attributes
     * without allocating regex MatchResults or HashMaps per channel.
     */
    fun parse(reader: BufferedReader): List<ParsedChannel> {
        val channels = ArrayList<ParsedChannel>(256)
        parseStreaming(reader, batchSize = 500) { batch ->
            channels.addAll(batch)
        }
        return channels
    }

    /**
     * Parses an M3U stream in fixed-size batches (default 500) so very large playlists
     * (10,000 - 50,000+ channels) can be inserted directly into Room without holding the
     * entire playlist in memory. Returns the total number of parsed channels.
     */
    fun parseStreaming(
        reader: BufferedReader,
        batchSize: Int = 500,
        onBatch: (List<ParsedChannel>) -> Unit
    ): Int {
        val safeBatchSize = batchSize.coerceAtLeast(1)
        val batch = ArrayList<ParsedChannel>(safeBatchSize)
        var totalCount = 0

        var pendingName: String? = null
        var pendingGroup: String? = null
        var pendingLogo: String? = null
        var pendingTvgId: String? = null
        var pendingUserAgent: String? = null
        var pendingReferrer: String? = null

        while (true) {
            val rawLine = reader.readLine() ?: break
            val line = rawLine.trim().trimStart('\uFEFF')
            if (line.isEmpty()) continue

            when {
                line.startsWith("#EXTM3U", ignoreCase = true) -> Unit
                line.startsWith("#EXTINF:", ignoreCase = true) -> {
                    val infoPart = line.substringAfter(':', "")
                    val commaIdx = findTitleCommaIndex(infoPart)
                    val metaPart = if (commaIdx >= 0) infoPart.substring(0, commaIdx) else infoPart
                    val rawTitle = if (commaIdx >= 0) infoPart.substring(commaIdx + 1).trim() else ""

                    val extractedGroup = extractAttribute(metaPart, "group-title")
                    if (extractedGroup != null) pendingGroup = extractedGroup
                    pendingLogo = ChannelLogoResolver.normalizeLogoUrl(
                        extractAttribute(metaPart, "tvg-logo")
                            ?: extractAttribute(metaPart, "logo")
                    )
                    pendingTvgId = extractAttribute(metaPart, "tvg-id")
                    val tvgName = extractAttribute(metaPart, "tvg-name")
                    pendingName = rawTitle.takeIf { it.isNotBlank() } ?: tvgName
                }
                line.startsWith("#EXTGRP:", ignoreCase = true) -> {
                    val grp = line.substringAfter(':', "").trim()
                    if (grp.isNotEmpty()) {
                        pendingGroup = grp
                    }
                }
                line.startsWith("#EXTVLCOPT:", ignoreCase = true) -> {
                    val opt = line.substringAfter(':', "").trim()
                    when {
                        opt.startsWith("http-user-agent=", ignoreCase = true) ->
                            pendingUserAgent = opt.substringAfter('=').trim().takeIf { it.isNotEmpty() }
                        opt.startsWith("http-referrer=", ignoreCase = true) ->
                            pendingReferrer = opt.substringAfter('=').trim().takeIf { it.isNotEmpty() }
                    }
                }
                line.startsWith("#") -> Unit
                else -> {
                    if (looksLikeStreamUrl(line)) {
                        val fallbackName = line.substringAfterLast('/').substringBefore('?').ifBlank { line }
                        batch += ParsedChannel(
                            name = pendingName ?: fallbackName,
                            groupTitle = pendingGroup ?: "Sans groupe",
                            streamUrl = line,
                            logoUrl = pendingLogo,
                            tvgId = pendingTvgId,
                            userAgent = pendingUserAgent,
                            referrer = pendingReferrer
                        )
                        totalCount++
                        if (batch.size >= safeBatchSize) {
                            onBatch(batch.toList())
                            batch.clear()
                        }
                    }
                    pendingName = null
                    pendingGroup = null
                    pendingLogo = null
                    pendingTvgId = null
                    pendingUserAgent = null
                    pendingReferrer = null
                }
            }
        }
        if (batch.isNotEmpty()) {
            onBatch(batch.toList())
            batch.clear()
        }
        return totalCount
    }

    private fun extractAttribute(metaPart: String, key: String): String? {
        var searchFrom = 0
        val keyLen = key.length
        while (searchFrom < metaPart.length) {
            val idx = metaPart.indexOf(key, startIndex = searchFrom, ignoreCase = true)
            if (idx < 0) return null
            val beforeOk = idx == 0 || metaPart[idx - 1].isWhitespace() || metaPart[idx - 1] == '"' || metaPart[idx - 1] == '\''
            val eqIdx = idx + keyLen
            if (beforeOk && eqIdx + 1 < metaPart.length && metaPart[eqIdx] == '=') {
                val quoteChar = metaPart[eqIdx + 1]
                if (quoteChar == '"' || quoteChar == '\'') {
                    val valStart = eqIdx + 2
                    val valEnd = metaPart.indexOf(quoteChar, startIndex = valStart)
                    if (valEnd >= valStart) {
                        return metaPart.substring(valStart, valEnd).trim().takeIf { it.isNotEmpty() }
                    }
                    return null
                }
            }
            searchFrom = idx + keyLen
        }
        return null
    }

    private fun findTitleCommaIndex(infoPart: String): Int {
        var inQuotes = false
        for (i in infoPart.indices) {
            val ch = infoPart[i]
            if (ch == '"') {
                inQuotes = !inQuotes
            } else if (ch == ',' && !inQuotes) {
                return i
            }
        }
        return -1
    }

    private fun looksLikeStreamUrl(line: String): Boolean {
        val lower = line.lowercase()
        return lower.startsWith("http://") ||
            lower.startsWith("https://") ||
            lower.startsWith("rtsp://") ||
            lower.startsWith("rtmp://") ||
            lower.startsWith("udp://") ||
            lower.startsWith("rtp://") ||
            lower.startsWith("mms://")
    }

    fun inferPlaylistNameFromUrl(url: String): String {
        val cleaned = url.trim().substringBefore('?').trimEnd('/')
        val lastSegment = cleaned.substringAfterLast('/')
            .removeSuffix(".m3u8")
            .removeSuffix(".m3u")
            .trim()
        return if (lastSegment.isNotBlank() && !lastSegment.contains("://")) {
            lastSegment.replace('_', ' ').replace('-', ' ')
        } else {
            cleaned.removePrefix("https://").removePrefix("http://").substringBefore('/').ifBlank { "Liste IPTV" }
        }
    }
}
