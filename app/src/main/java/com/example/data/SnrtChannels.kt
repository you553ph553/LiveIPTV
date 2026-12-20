package com.example.data

import android.content.Context
import android.util.Base64
import android.util.Log
import androidx.compose.runtime.Immutable
import com.example.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * SNRT (Société Nationale de Radiodiffusion et de Télévision - Maroc) live HLS module.
 *
 * Handles:
 * - Local configurable channel list (assets/snrt_channels.json) with embedded fallback.
 * - Optional remote refresh from https://snrtlive.atlashoster.net/api/config ("streamurl" fields).
 * - Mandatory EasyBroadcast HTTP headers on manifest, segments, and token requests.
 * - Tolerant token parsing from https://token.easybroadcast.io/all?url=<encoded>.
 * - In-memory token caching with early refresh margin and 401/403 invalidation.
 * - Step-by-step diagnostic logs (token retrieval, final URL, manifest HTTP status).
 */
object SnrtChannels {

    const val TAG = "SnrtChannels"
    const val GROUP_NAME = "Maroc"
    const val PLAYLIST_SOURCE = "liveiptv://default/snrt_maroc"
    const val PLAYLIST_NAME = "Maroc"

    const val LOCAL_ASSET_NAME = "snrt_channels.json"
    const val BASE_STREAM_PREFIX = "https://cdn.live.easybroadcast.io/abr_corp/"
    const val STREAM_MANIFEST_SUFFIX = "/playlist_dvr.m3u8"
    const val TOKEN_ENDPOINT = "https://token.easybroadcast.io/all"
    const val CONFIG_ENDPOINT = "https://snrtlive.atlashoster.net/api/config"

    const val HEADER_USER_AGENT = "ExoPlayer"
    const val HEADER_REFERER = "https://snrtlive.ma/"

    val REQUIRED_HEADERS: Map<String, String> = mapOf(
        "User-Agent" to HEADER_USER_AGENT,
        "Referer" to HEADER_REFERER
    )

    private const val PREFS_NAME = "snrt_channels_prefs"
    private const val KEY_CACHED_CONFIG_JSON = "cached_remote_config_json"
    private const val KEY_CACHED_CONFIG_SOURCE = "cached_remote_config_source"

    private const val DEFAULT_TOKEN_TTL_MS = 120_000L
    private const val MIN_TOKEN_TTL_MS = 30_000L
    private const val MAX_TOKEN_TTL_MS = 6 * 3_600_000L
    private const val REFRESH_MARGIN_MS = 30_000L

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    private val STREAM_ID_REGEX = Regex("""/(?:ts_corp|abr_corp)/([^/?#]+)/""", RegexOption.IGNORE_CASE)
    private val TOKEN_QUERY_KEY_REGEX = Regex("""(?:^|[?&])(token|sig|signature|auth|wmsauthsign|hdnts|exp|expires|key)=""", RegexOption.IGNORE_CASE)
    private val HDNTS_EXP_REGEX = Regex("""exp=(\d{9,13})""", RegexOption.IGNORE_CASE)
    private val BARE_TOKEN_REGEX = Regex("""^[A-Za-z0-9._~+/=-]{8,1024}$""")

    @Immutable
    @Serializable
    data class SnrtChannel(
        val id: String,
        val name: String,
        val streamId: String,
        val baseUrl: String = buildStreamUrl(streamId),
        val logoUrl: String? = null,
        val tvgId: String? = null,
        val initials: String = defaultInitials(name),
        val accentColor: String = "#1E60D5",
        val optional: Boolean = false,
        val groupTitle: String = GROUP_NAME
    )

    data class ResolvedSnrtStream(
        val channelId: String,
        val channelName: String,
        val baseUrl: String,
        val url: String,
        val headers: Map<String, String>,
        val expiresAtMs: Long,
        val fromCache: Boolean
    )

    data class ConfigRefreshResult(
        val channels: List<SnrtChannel>,
        val source: String,
        val usedRemote: Boolean,
        val message: String
    )

    internal data class ParsedTokenResult(
        val resolvedUrl: String,
        val expiresAtMs: Long
    )

    private data class CachedToken(
        val resolvedUrl: String,
        val expiresAtMs: Long
    )

    private val tokenCache = ConcurrentHashMap<String, CachedToken>()
    private val tokenMutexes = ConcurrentHashMap<String, Mutex>()

    @Volatile
    private var cachedChannels: List<SnrtChannel>? = null

    val DEFAULT_CHANNELS: List<SnrtChannel> = listOf(
        SnrtChannel(
            id = "al_aoula",
            name = "Al Aoula",
            streamId = "73_aloula_w1dqfwm",
            logoUrl = "https://raw.githubusercontent.com/3nakib/IPTV/master/icons/AlAoula.ma.png",
            tvgId = "AlAoula.ma",
            initials = "AA",
            accentColor = "#1E60D5",
            optional = false
        ),
        SnrtChannel(
            id = "arryadia",
            name = "Arryadia",
            streamId = "73_arryadia_k2tgcj0",
            tvgId = "Arryadia.ma",
            initials = "AR",
            accentColor = "#0E9F6E",
            optional = false
        ),
        SnrtChannel(
            id = "athaqafia",
            name = "Athaqafia",
            streamId = "73_arrabia_hthcj4p",
            tvgId = "Athaqafia.ma",
            initials = "AT",
            accentColor = "#7C3AED",
            optional = false
        ),
        SnrtChannel(
            id = "al_maghribia",
            name = "Al Maghribia",
            streamId = "73_almaghribia_83tz85q",
            logoUrl = "https://raw.githubusercontent.com/3nakib/IPTV/master/icons/AlMaghribia.ma.png",
            tvgId = "AlMaghribia.ma",
            initials = "AM",
            accentColor = "#DC2626",
            optional = false
        ),
        SnrtChannel(
            id = "assadissa",
            name = "Assadissa",
            streamId = "73_assadissa_7b7u5n1",
            tvgId = "Assadissa.ma",
            initials = "AS",
            accentColor = "#0D9488",
            optional = false
        ),
        SnrtChannel(
            id = "tamazight",
            name = "Tamazight",
            streamId = "73_tamazight_tccybxt",
            tvgId = "TamazightTV.ma",
            initials = "TM",
            accentColor = "#D97706",
            optional = true
        ),
        SnrtChannel(
            id = "laayoune",
            name = "Laayoune",
            streamId = "73_laayoune_pgagr52",
            tvgId = "LaayouneTV.ma",
            initials = "LY",
            accentColor = "#2563EB",
            optional = true
        )
    )

    fun buildStreamUrl(streamId: String): String =
        "$BASE_STREAM_PREFIX${streamId.trim()}$STREAM_MANIFEST_SUFFIX"

    fun buildTokenRequestUrl(streamUrl: String): String {
        val encoded = URLEncoder.encode(streamUrl.trim(), StandardCharsets.UTF_8.name())
        return "$TOKEN_ENDPOINT?url=$encoded"
    }

    fun isSnrtStreamUrl(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        val lower = url.lowercase(Locale.US)
        if (lower.contains("cdn.live.easybroadcast.io/ts_corp/")) return true
        if (lower.contains("cdn.live.easybroadcast.io/abr_corp/") &&
            DEFAULT_CHANNELS.any { lower.contains(it.streamId.lowercase(Locale.US)) }
        ) return true
        return DEFAULT_CHANNELS.any { lower.contains(it.streamId.lowercase(Locale.US)) }
    }

    fun normalizeStreamUrl(url: String): String {
        val trimmed = url.trim()
        return if (trimmed.contains("cdn.live.easybroadcast.io/ts_corp/", ignoreCase = true)) {
            trimmed.replaceFirst("/ts_corp/", "/abr_corp/", ignoreCase = true)
        } else {
            trimmed
        }
    }

    fun extractTokenQueryString(resolvedUrl: String): String? {
        val idx = resolvedUrl.indexOf('?')
        if (idx < 0 || idx + 1 >= resolvedUrl.length) return null
        val hashIdx = resolvedUrl.indexOf('#', startIndex = idx)
        val qs = if (hashIdx >= 0) {
            resolvedUrl.substring(idx + 1, hashIdx)
        } else {
            resolvedUrl.substring(idx + 1)
        }
        return qs.takeIf { it.isNotBlank() }
    }

    fun extractStreamId(url: String?): String? {
        if (url.isNullOrBlank()) return null
        STREAM_ID_REGEX.find(url)?.groupValues?.getOrNull(1)?.let { return it }
        return DEFAULT_CHANNELS.firstOrNull { url.contains(it.streamId, ignoreCase = true) }?.streamId
    }

    fun findChannelForEntity(channel: ChannelEntity): SnrtChannel {
        val all = cachedChannels ?: DEFAULT_CHANNELS
        val normalizedUrl = normalizeStreamUrl(channel.streamUrl)
        val streamId = extractStreamId(normalizedUrl)
        val matched = all.firstOrNull {
            (streamId != null && it.streamId.equals(streamId, ignoreCase = true)) ||
                it.baseUrl.equals(normalizedUrl, ignoreCase = true) ||
                it.name.equals(channel.name, ignoreCase = true)
        }
        return matched ?: SnrtChannel(
            id = streamId ?: channel.id.toString(),
            name = channel.name,
            streamId = streamId ?: channel.name.lowercase(Locale.US).replace(Regex("[^a-z0-9]+"), "_"),
            baseUrl = normalizedUrl,
            logoUrl = channel.logoUrl,
            tvgId = channel.tvgId,
            initials = defaultInitials(channel.name)
        )
    }

    fun toM3u(channels: List<SnrtChannel> = cachedChannels ?: DEFAULT_CHANNELS): String {
        val sb = StringBuilder("#EXTM3U\n\n")
        channels.forEach { ch ->
            sb.append("#EXTINF:-1 ")
            if (!ch.tvgId.isNullOrBlank()) {
                sb.append("tvg-id=\"").append(ch.tvgId).append("\" ")
            }
            sb.append("tvg-name=\"").append(ch.name).append("\" ")
            if (!ch.logoUrl.isNullOrBlank()) {
                sb.append("tvg-logo=\"").append(ch.logoUrl).append("\" ")
            }
            sb.append("group-title=\"").append(GROUP_NAME).append("\",")
            sb.append(ch.name).append("\n")
            sb.append("#EXTVLCOPT:http-user-agent=").append(HEADER_USER_AGENT).append("\n")
            sb.append("#EXTVLCOPT:http-referrer=").append(HEADER_REFERER).append("\n")
            sb.append(ch.baseUrl).append("\n\n")
        }
        return sb.toString().trimEnd()
    }

    /**
     * Loads local JSON config from assets/snrt_channels.json (or cached remote override if saved),
     * falling back safely to [DEFAULT_CHANNELS].
     */
    fun loadChannels(context: Context, preferCachedRemote: Boolean = true): Pair<List<SnrtChannel>, String> {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (preferCachedRemote) {
            val savedJson = prefs.getString(KEY_CACHED_CONFIG_JSON, null)
            val savedSource = prefs.getString(KEY_CACHED_CONFIG_SOURCE, "remote") ?: "remote"
            if (!savedJson.isNullOrBlank()) {
                val parsed = runCatching { json.decodeFromString<List<SnrtChannel>>(savedJson) }
                    .getOrNull()
                    ?.map { it.copy(baseUrl = normalizeStreamUrl(it.baseUrl)) }
                if (!parsed.isNullOrEmpty()) {
                    cachedChannels = parsed
                    return parsed to savedSource
                }
            }
        }
        val local = loadLocalConfig(context)
        cachedChannels = local
        return local to "local"
    }

    fun loadLocalConfig(context: Context): List<SnrtChannel> {
        val parsed = runCatching {
            val raw = context.assets.open(LOCAL_ASSET_NAME).bufferedReader(Charsets.UTF_8).use { it.readText() }
            json.decodeFromString<List<SnrtChannel>>(raw)
                .map { it.copy(baseUrl = normalizeStreamUrl(it.baseUrl)) }
                .filter { it.name.isNotBlank() && it.baseUrl.startsWith("https://", ignoreCase = true) }
        }.onFailure { err ->
            logW("Unable to read assets/$LOCAL_ASSET_NAME, using built-in defaults: ${err.message}")
        }.getOrNull()
        return if (!parsed.isNullOrEmpty()) parsed else DEFAULT_CHANNELS
    }

    /**
     * Attempts to reload channel stream URLs from https://snrtlive.atlashoster.net/api/config.
     * Reads "streamurl" fields recursively if present; otherwise falls back to the local JSON list.
     */
    suspend fun refreshConfigFromRemote(
        context: Context,
        client: OkHttpClient = NetworkClient.okHttp
    ): ConfigRefreshResult = withContext(Dispatchers.IO) {
        val localList = loadLocalConfig(context)
        val request = Request.Builder()
            .url(CONFIG_ENDPOINT)
            .header("User-Agent", HEADER_USER_AGENT)
            .header("Referer", HEADER_REFERER)
            .header("Accept", "application/json, text/plain, */*")
            .build()

        logI("[CONFIG] Fetching remote SNRT config: $CONFIG_ENDPOINT")
        try {
            client.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (BuildConfig.DEBUG) {
                    logD("[CONFIG] HTTP ${response.code} raw body (${body.length} chars): ${body.take(1500)}")
                } else {
                    logI("[CONFIG] HTTP ${response.code} (${body.length} chars)")
                }
                if (!response.isSuccessful || body.isBlank()) {
                    cachedChannels = localList
                    return@withContext ConfigRefreshResult(
                        channels = localList,
                        source = "local",
                        usedRemote = false,
                        message = "Config distante indisponible (HTTP ${response.code}) — liste locale conservée."
                    )
                }
                val merged = parseRemoteConfigJson(body, localList)
                val updatedCount = merged.count { remote ->
                    localList.none { it.baseUrl.equals(remote.baseUrl, ignoreCase = true) }
                }
                val usedRemote = merged !== localList && (
                    updatedCount > 0 || body.contains("streamurl", ignoreCase = true)
                    )
                if (usedRemote) {
                    runCatching {
                        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                        prefs.edit()
                            .putString(KEY_CACHED_CONFIG_JSON, json.encodeToString(merged))
                            .putString(KEY_CACHED_CONFIG_SOURCE, "remote")
                            .apply()
                    }
                    cachedChannels = merged
                    logI("[CONFIG] Remote config applied: ${merged.size} channels ($updatedCount updated URLs)")
                    return@withContext ConfigRefreshResult(
                        channels = merged,
                        source = "remote",
                        usedRemote = true,
                        message = "Configuration SNRT mise à jour (${merged.size} chaînes)."
                    )
                }
                cachedChannels = localList
                ConfigRefreshResult(
                    channels = localList,
                    source = "local",
                    usedRemote = false,
                    message = "Aucun champ streamurl exploitable — liste locale conservée."
                )
            }
        } catch (t: Throwable) {
            logW("[CONFIG] Remote config fetch failed: ${t.message}")
            cachedChannels = localList
            ConfigRefreshResult(
                channels = localList,
                source = "local",
                usedRemote = false,
                message = "Impossible de joindre la config SNRT — liste locale conservée."
            )
        }
    }

    /**
     * Pure parser that searches any JSON object/array tree for objects containing a "streamurl"
     * field (case-insensitive) and merges updated URLs onto [fallbackChannels].
     * Returns the exact [fallbackChannels] instance when no valid streamurl entries exist.
     */
    fun parseRemoteConfigJson(
        jsonText: String,
        fallbackChannels: List<SnrtChannel> = DEFAULT_CHANNELS
    ): List<SnrtChannel> {
        val root = runCatching { json.parseToJsonElement(jsonText.trim()) }.getOrNull()
            ?: return fallbackChannels

        val discovered = mutableListOf<Pair<String?, String>>()
        fun walk(element: JsonElement) {
            when (element) {
                is JsonObject -> {
                    val streamUrl = element.entries.firstOrNull {
                        it.key.equals("streamurl", ignoreCase = true) ||
                            it.key.equals("stream_url", ignoreCase = true)
                    }?.value?.let { (it as? JsonPrimitive)?.contentOrNull?.trim() }

                    if (!streamUrl.isNullOrBlank() &&
                        (streamUrl.startsWith("https://", ignoreCase = true) ||
                            streamUrl.startsWith("http://", ignoreCase = true))
                    ) {
                        val candidateName = listOf("name", "title", "channel", "label", "slug", "id")
                            .firstNotNullOfOrNull { key ->
                                element.entries.firstOrNull { it.key.equals(key, ignoreCase = true) }
                                    ?.value?.let { (it as? JsonPrimitive)?.contentOrNull?.trim() }
                                    ?.takeIf { it.isNotEmpty() }
                            }
                        discovered.add(candidateName to streamUrl)
                    }
                    element.values.forEach { walk(it) }
                }
                is JsonArray -> element.forEach { walk(it) }
                else -> Unit
            }
        }
        walk(root)

        if (discovered.isEmpty()) return fallbackChannels

        val updated = fallbackChannels.toMutableList()
        var changed = false

        discovered.forEach { (rawName, rawUrl) ->
            val streamUrl = normalizeStreamUrl(
                rawUrl.replaceFirst(Regex("^http://", RegexOption.IGNORE_CASE), "https://")
            )
            val matchId = extractStreamId(streamUrl)
            val normName = rawName?.let(::normalizeMatchKey).orEmpty()

            val existingIdx = updated.indexOfFirst { ch ->
                (matchId != null && ch.streamId.equals(matchId, ignoreCase = true)) ||
                    (normName.isNotEmpty() && (
                        normalizeMatchKey(ch.name) == normName ||
                            normalizeMatchKey(ch.id) == normName ||
                            normName.contains(normalizeMatchKey(ch.name)) ||
                            (ch.id == "athaqafia" && normName.contains("arrabia"))
                        ))
            }

            if (existingIdx >= 0) {
                val cur = updated[existingIdx]
                if (!cur.baseUrl.equals(streamUrl, ignoreCase = true)) {
                    updated[existingIdx] = cur.copy(
                        baseUrl = streamUrl,
                        streamId = matchId ?: cur.streamId
                    )
                    changed = true
                }
            }
        }

        return if (changed) updated else fallbackChannels
    }

    /**
     * Resolves a fresh playable HLS URL with EasyBroadcast token for [channel].
     * Uses an in-memory cache and refreshes early ([REFRESH_MARGIN_MS] before expiration).
     * Pass [forceRefresh] = true after an HTTP 401/403 from ExoPlayer.
     */
    suspend fun resolveStreamUrl(
        channel: SnrtChannel,
        forceRefresh: Boolean = false,
        client: OkHttpClient = NetworkClient.okHttp,
        nowMs: Long = System.currentTimeMillis()
    ): Result<ResolvedSnrtStream> = withContext(Dispatchers.IO) {
        val cacheKey = channel.baseUrl.trim()
        val mutex = tokenMutexes.getOrPut(cacheKey) { Mutex() }

        mutex.withLock {
            if (!forceRefresh) {
                val cached = tokenCache[cacheKey]
                if (cached != null && nowMs + REFRESH_MARGIN_MS < cached.expiresAtMs) {
                    val remainingSec = ((cached.expiresAtMs - nowMs) / 1000L).coerceAtLeast(0L)
                    logI(
                        "[STEP 2/3] Cache HIT for ${channel.name} (${channel.streamId}) — ttl=${remainingSec}s url=${redactTokenForLog(cached.resolvedUrl)}"
                    )
                    return@withLock Result.success(
                        ResolvedSnrtStream(
                            channelId = channel.id,
                            channelName = channel.name,
                            baseUrl = channel.baseUrl,
                            url = cached.resolvedUrl,
                            headers = REQUIRED_HEADERS,
                            expiresAtMs = cached.expiresAtMs,
                            fromCache = true
                        )
                    )
                }
            } else {
                tokenCache.remove(cacheKey)
                logI("[STEP 1/3] Force-refreshing token for ${channel.name} (${channel.streamId})")
            }

            val tokenUrl = buildTokenRequestUrl(channel.baseUrl)
            logI("[STEP 1/3] Requesting token for ${channel.name} (${channel.streamId}): $tokenUrl")

            val request = Request.Builder()
                .url(tokenUrl)
                .header("User-Agent", HEADER_USER_AGENT)
                .header("Referer", HEADER_REFERER)
                .header("Accept", "*/*")
                .build()

            runCatching {
                client.newCall(request).execute().use { response ->
                    val rawBody = response.body?.string().orEmpty()
                    if (BuildConfig.DEBUG) {
                        logD(
                            "[STEP 1/3] Raw token response (${channel.name}, HTTP ${response.code}): ${rawBody.take(1000)}"
                        )
                    } else {
                        logI("[STEP 1/3] Token HTTP ${response.code} for ${channel.name} (${rawBody.length} chars)")
                    }

                    if (!response.isSuccessful) {
                        throw IOException("Échec du jeton SNRT (HTTP ${response.code})")
                    }

                    val parsed = parseTokenResponse(channel.baseUrl, rawBody, nowMs)
                        ?: throw IOException("Format de jeton SNRT invalide ou vide")

                    tokenCache[cacheKey] = CachedToken(
                        resolvedUrl = parsed.resolvedUrl,
                        expiresAtMs = parsed.expiresAtMs
                    )

                    val ttlSec = ((parsed.expiresAtMs - nowMs) / 1000L).coerceAtLeast(0L)
                    logI(
                        "[STEP 2/3] Final resolved URL for ${channel.name}: ${redactTokenForLog(parsed.resolvedUrl)} (ttl=${ttlSec}s)"
                    )

                    ResolvedSnrtStream(
                        channelId = channel.id,
                        channelName = channel.name,
                        baseUrl = channel.baseUrl,
                        url = parsed.resolvedUrl,
                        headers = REQUIRED_HEADERS,
                        expiresAtMs = parsed.expiresAtMs,
                        fromCache = false
                    )
                }
            }.onFailure { err ->
                logE("[STEP 1/3] Token error for ${channel.name}: ${err.message}")
            }
        }
    }

    /**
     * Invalidates any cached token associated with [streamUrlOrKey].
     */
    fun invalidateToken(streamUrlOrKey: String) {
        val base = stripQueryParams(streamUrlOrKey)
        val normalizedBase = normalizeStreamUrl(base)
        tokenCache.remove(streamUrlOrKey)
        tokenCache.remove(base)
        tokenCache.remove(normalizedBase)
        logI("[TOKEN] Invalidated cache entry for $normalizedBase")
    }

    /**
     * Clears the entire token cache (e.g. on memory trim).
     */
    fun clearTokenCache() {
        tokenCache.clear()
    }

    /**
     * Tolerant token parser supporting:
     * 1. Full signed HTTP(S) URL in plain text
     * 2. Query string ("?token=..." or "token=...")
     * 3. JSON containing a full URL ("url", "stream_url", "streamurl", "signed_url", "src", "hls", "link", "data", "result")
     * 4. JSON containing a token string ("token", "sig", "signature", "auth", "wmsAuthSign", "hdnts") + optional expiry
     * 5. Key=value plain text lines (e.g. "token=...")
     * 6. Bare opaque token string appended as "?token=<value>"
     */
    internal fun parseTokenResponse(
        baseUrl: String,
        rawBody: String,
        nowMs: Long = System.currentTimeMillis()
    ): ParsedTokenResult? {
        val cleaned = rawBody
            .replace("\uFEFF", "")
            .trim()
        if (cleaned.isEmpty()) return null

        // Reject obvious HTML error pages
        val lower = cleaned.lowercase(Locale.US)
        if (lower.startsWith("<!doctype") || lower.startsWith("<html") || lower.contains("<body")) {
            return null
        }

        // 1) Try JSON parsing first when body looks like JSON object/array
        if (cleaned.startsWith("{") || cleaned.startsWith("[")) {
            parseTokenJson(baseUrl, cleaned, nowMs)?.let { return it }
        }

        val unquoted = cleaned.trim('"', '\'', ' ', '\n', '\r', '\t')
        if (unquoted.isEmpty()) return null

        // 2) Full signed URL directly in body
        if (unquoted.startsWith("https://", ignoreCase = true) ||
            unquoted.startsWith("http://", ignoreCase = true)
        ) {
            val firstLine = unquoted.lineSequence().first().trim()
            val normalizedUrl = firstLine.replaceFirst(Regex("^http://", RegexOption.IGNORE_CASE), "https://")
            val expMs = extractExpiryFromUrl(normalizedUrl, nowMs) ?: (nowMs + DEFAULT_TOKEN_TTL_MS)
            return ParsedTokenResult(normalizedUrl, expMs)
        }

        // 3) Query string starting with "?" or "&"
        if (unquoted.startsWith("?") || unquoted.startsWith("&")) {
            val qs = unquoted.trimStart('?', '&').lineSequence().first().trim()
            if (qs.isEmpty()) return null
            val merged = appendQueryString(baseUrl, qs)
            val expMs = extractExpiryFromUrl(merged, nowMs) ?: (nowMs + DEFAULT_TOKEN_TTL_MS)
            return ParsedTokenResult(merged, expMs)
        }

        // 4) Plain-text key=value query fragment (e.g. "token=abc&expires=123")
        if (TOKEN_QUERY_KEY_REGEX.containsMatchIn(unquoted) && !unquoted.contains(' ')) {
            val qs = unquoted.lineSequence().first().trim().trimStart('?', '&')
            val merged = appendQueryString(baseUrl, qs)
            val expMs = extractExpiryFromUrl(merged, nowMs) ?: (nowMs + DEFAULT_TOKEN_TTL_MS)
            return ParsedTokenResult(merged, expMs)
        }

        // 5) Bare opaque token string
        val singleLine = unquoted.lineSequence().first().trim()
        if (BARE_TOKEN_REGEX.matches(singleLine)) {
            val encodedToken = URLEncoder.encode(singleLine, StandardCharsets.UTF_8.name())
            val merged = appendQueryString(baseUrl, "token=$encodedToken")
            val expMs = extractExpiryFromJwt(singleLine, nowMs) ?: (nowMs + DEFAULT_TOKEN_TTL_MS)
            return ParsedTokenResult(merged, expMs)
        }

        return null
    }

    private fun parseTokenJson(baseUrl: String, jsonText: String, nowMs: Long): ParsedTokenResult? {
        val root = runCatching { json.parseToJsonElement(jsonText) }.getOrNull() ?: return null

        var foundFullUrl: String? = null
        var foundTokenKey: String? = null
        var foundTokenValue: String? = null
        var foundExpiryHint: Long? = null

        val urlKeys = setOf("url", "streamurl", "stream_url", "signedurl", "signed_url", "src", "hls", "hls_url", "link", "file", "manifest")
        val tokenKeys = setOf("token", "sig", "signature", "auth", "wmsauthsign", "hdnts", "key", "value")
        val expiryKeys = setOf("expires", "exp", "expire", "expires_at", "expiresat", "ttl", "expires_in", "maxage")

        fun inspect(element: JsonElement) {
            when (element) {
                is JsonPrimitive -> {
                    val str = element.contentOrNull?.trim().orEmpty()
                    if (foundFullUrl == null &&
                        (str.startsWith("https://", ignoreCase = true) || str.startsWith("http://", ignoreCase = true))
                    ) {
                        foundFullUrl = str
                    } else if (foundTokenValue == null && str.startsWith("?")) {
                        foundTokenKey = "__qs__"
                        foundTokenValue = str.trimStart('?')
                    }
                }
                is JsonArray -> element.forEach(::inspect)
                is JsonObject -> {
                    for ((rawKey, value) in element.entries) {
                        val key = rawKey.lowercase(Locale.US)
                        val prim = value as? JsonPrimitive
                        if (prim != null) {
                            val str = prim.contentOrNull?.trim().orEmpty()
                            when {
                                key in urlKeys && str.startsWith("http", ignoreCase = true) -> {
                                    if (foundFullUrl == null) foundFullUrl = str
                                }
                                key in urlKeys && str.startsWith("?") -> {
                                    if (foundTokenValue == null) {
                                        foundTokenKey = "__qs__"
                                        foundTokenValue = str.trimStart('?')
                                    }
                                }
                                key in tokenKeys && str.isNotEmpty() && prim.booleanOrNull == null -> {
                                    if (foundTokenValue == null) {
                                        foundTokenKey = rawKey
                                        foundTokenValue = str
                                    }
                                }
                                key in expiryKeys -> {
                                    val numeric = prim.longOrNull ?: str.toLongOrNull()
                                    if (numeric != null && numeric > 0L && foundExpiryHint == null) {
                                        foundExpiryHint = normalizeExpiryToEpochMs(numeric, key, nowMs)
                                    }
                                }
                            }
                        } else {
                            inspect(value)
                        }
                    }
                }
            }
        }

        inspect(root)

        if (foundFullUrl != null) {
            val normalized = foundFullUrl!!.replaceFirst(Regex("^http://", RegexOption.IGNORE_CASE), "https://")
            val expMs = foundExpiryHint ?: extractExpiryFromUrl(normalized, nowMs) ?: (nowMs + DEFAULT_TOKEN_TTL_MS)
            return ParsedTokenResult(normalized, expMs)
        }

        val tokenVal = foundTokenValue?.trim().orEmpty()
        if (tokenVal.isNotEmpty()) {
            val merged = when {
                foundTokenKey == "__qs__" || tokenVal.startsWith("?") || tokenVal.startsWith("&") -> {
                    appendQueryString(baseUrl, tokenVal.trimStart('?', '&'))
                }
                TOKEN_QUERY_KEY_REGEX.containsMatchIn(tokenVal) -> {
                    appendQueryString(baseUrl, tokenVal.trimStart('?', '&'))
                }
                else -> {
                    val paramName = foundTokenKey?.takeIf { it.isNotBlank() && it != "value" } ?: "token"
                    appendQueryString(
                        baseUrl,
                        "$paramName=${URLEncoder.encode(tokenVal, StandardCharsets.UTF_8.name())}"
                    )
                }
            }
            val expMs = foundExpiryHint
                ?: extractExpiryFromUrl(merged, nowMs)
                ?: extractExpiryFromJwt(tokenVal, nowMs)
                ?: (nowMs + DEFAULT_TOKEN_TTL_MS)
            return ParsedTokenResult(merged, expMs)
        }

        return null
    }

    internal fun appendQueryString(baseUrl: String, queryString: String): String {
        val cleanQs = queryString.trim().trimStart('?', '&')
        if (cleanQs.isEmpty()) return baseUrl
        val hashIdx = baseUrl.indexOf('#')
        val urlNoHash = if (hashIdx >= 0) baseUrl.substring(0, hashIdx) else baseUrl
        val hash = if (hashIdx >= 0) baseUrl.substring(hashIdx) else ""
        val sep = when {
            !urlNoHash.contains('?') -> "?"
            urlNoHash.endsWith('?') || urlNoHash.endsWith('&') -> ""
            else -> "&"
        }
        return "$urlNoHash$sep$cleanQs$hash"
    }

    private fun extractExpiryFromUrl(url: String, nowMs: Long): Long? {
        val query = runCatching { URI(url).rawQuery }.getOrNull() ?: return null
        val params = query.split('&')
        for (pair in params) {
            val idx = pair.indexOf('=')
            if (idx <= 0) continue
            val key = pair.substring(0, idx).lowercase(Locale.US)
            val value = runCatching {
                URLDecoder.decode(pair.substring(idx + 1), StandardCharsets.UTF_8.name())
            }.getOrDefault(pair.substring(idx + 1))

            when (key) {
                "expires", "exp", "expire", "e", "end", "ttl", "expires_in" -> {
                    val num = value.toLongOrNull()
                    if (num != null && num > 0L) {
                        return normalizeExpiryToEpochMs(num, key, nowMs)
                    }
                }
                "hdnts" -> {
                    val m = HDNTS_EXP_REGEX.find(value)
                    val num = m?.groupValues?.getOrNull(1)?.toLongOrNull()
                    if (num != null && num > 0L) {
                        return normalizeExpiryToEpochMs(num, "exp", nowMs)
                    }
                }
                "token", "auth" -> {
                    extractExpiryFromJwt(value, nowMs)?.let { return it }
                }
            }
        }
        return null
    }

    private fun extractExpiryFromJwt(candidate: String, nowMs: Long): Long? {
        val parts = candidate.split('.')
        if (parts.size != 3) return null
        return runCatching {
            val payloadBytes = Base64.decode(parts[1], Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
            val obj = json.parseToJsonElement(String(payloadBytes, StandardCharsets.UTF_8)) as? JsonObject
            val exp = (obj?.get("exp") as? JsonPrimitive)?.longOrNull ?: return null
            normalizeExpiryToEpochMs(exp, "exp", nowMs)
        }.getOrNull()
    }

    private fun normalizeExpiryToEpochMs(value: Long, key: String, nowMs: Long): Long {
        val isDurationKey = key == "ttl" || key == "expires_in" || key == "maxage"
        val rawMs = when {
            isDurationKey -> nowMs + (value * 1000L)
            value < 1_000_000_000L -> nowMs + (value * 1000L)
            value < 10_000_000_000L -> value * 1000L
            else -> value
        }
        val minAllowed = nowMs + MIN_TOKEN_TTL_MS
        val maxAllowed = nowMs + MAX_TOKEN_TTL_MS
        return rawMs.coerceIn(minAllowed, maxAllowed)
    }

    private fun stripQueryParams(url: String): String {
        val idx = url.indexOf('?')
        return if (idx >= 0) url.substring(0, idx) else url
    }

    fun redactTokenForLog(url: String): String {
        if (BuildConfig.DEBUG) return url
        return url.replace(Regex("""([?&](?:token|sig|signature|auth|key|hdnts|wmsAuthSign)=)[^&]+""", RegexOption.IGNORE_CASE), "$1***")
    }

    private fun normalizeMatchKey(input: String): String =
        input.lowercase(Locale.US).replace(Regex("[^a-z0-9]"), "")

    private fun defaultInitials(name: String): String {
        val words = name.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        return when {
            words.size >= 2 -> "${words[0].first()}${words[1].first()}".uppercase(Locale.US)
            words.isNotEmpty() -> words[0].take(2).uppercase(Locale.US)
            else -> "TV"
        }
    }

    internal fun logD(msg: String) {
        runCatching { Log.d(TAG, msg) }
    }

    internal fun logI(msg: String) {
        runCatching { Log.i(TAG, msg) }
    }

    internal fun logW(msg: String) {
        runCatching { Log.w(TAG, msg) }
    }

    internal fun logE(msg: String) {
        runCatching { Log.e(TAG, msg) }
    }
}
