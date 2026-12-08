package com.example.data

data class ParsedChannel(
    val name: String,
    val groupTitle: String,
    val streamUrl: String,
    val logoUrl: String? = null,
    val userAgent: String? = null,
    val referrer: String? = null
)

object M3uParser {

    private val attrRegex = Regex("""([a-zA-Z0-9_-]+)="([^"]*)"""")

    fun parse(rawContent: String): List<ParsedChannel> {
        val channels = mutableListOf<ParsedChannel>()
        val lines = rawContent.lineSequence()

        var pendingName: String? = null
        var pendingGroup: String? = null
        var pendingLogo: String? = null
        var pendingUserAgent: String? = null
        var pendingReferrer: String? = null

        for (rawLine in lines) {
            val line = rawLine.trim().trimStart('\uFEFF')
            if (line.isEmpty()) continue

            when {
                line.startsWith("#EXTM3U", ignoreCase = true) -> Unit
                line.startsWith("#EXTINF:", ignoreCase = true) -> {
                    val infoPart = line.substringAfter(':', "")
                    val commaIdx = findTitleCommaIndex(infoPart)
                    val metaPart = if (commaIdx >= 0) infoPart.substring(0, commaIdx) else infoPart
                    val rawTitle = if (commaIdx >= 0) infoPart.substring(commaIdx + 1).trim() else ""

                    val attrs = mutableMapOf<String, String>()
                    for (match in attrRegex.findAll(metaPart)) {
                        attrs[match.groupValues[1].lowercase()] = match.groupValues[2].trim()
                    }

                    pendingGroup = attrs["group-title"]?.takeIf { it.isNotBlank() } ?: pendingGroup
                    pendingLogo = attrs["tvg-logo"]?.takeIf { it.isNotBlank() }
                    val tvgName = attrs["tvg-name"]?.takeIf { it.isNotBlank() }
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
                        channels += ParsedChannel(
                            name = pendingName ?: fallbackName,
                            groupTitle = pendingGroup ?: "Sans groupe",
                            streamUrl = line,
                            logoUrl = pendingLogo,
                            userAgent = pendingUserAgent,
                            referrer = pendingReferrer
                        )
                    }
                    pendingName = null
                    pendingGroup = null
                    pendingLogo = null
                    pendingUserAgent = null
                    pendingReferrer = null
                }
            }
        }
        return channels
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
