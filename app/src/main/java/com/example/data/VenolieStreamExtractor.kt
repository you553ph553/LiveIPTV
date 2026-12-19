package com.example.data

import android.util.Log
import com.example.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.net.URI
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * Extractor and configuration for Al Aoula live hosted at:
 *   http://venolie.com/navo/view/p/al-oulatv.php
 *
 * Live analysis findings:
 * - Both http:// and https:// venolie.com respond behind an Imunify360/WebShield JS challenge ("wsidchk").
 * - Once verified, the page embeds an ad script (n6wxm.com/vignette.min.js) and the real player iframe:
 *     https://snrt.player.easybroadcast.io/events/73_aloula_w1dqfwm
 * - The EasyBroadcast player is a Nuxt 3 SPA using HLS.js-based eblib (eblib.bundle.js) and
 *   token server https://token.easybroadcast.io/all.
 * - Real HLS manifest:
 *     https://cdn.live.easybroadcast.io/abr_corp/73_aloula_w1dqfwm/playlist_dvr.m3u8
 * - Required headers:
 *     User-Agent: ExoPlayer
 *     Referer: https://snrtlive.ma/ (or https://snrt.player.easybroadcast.io/)
 */
object VenolieStreamExtractor {

    const val TAG = "VenoliePlayer"

    const val PAGE_URL_HTTP = "http://venolie.com/navo/view/p/al-oulatv.php"
    const val PAGE_URL_HTTPS = "https://venolie.com/navo/view/p/al-oulatv.php"
    const val DEFAULT_IFRAME_URL = "https://snrt.player.easybroadcast.io/events/73_aloula_w1dqfwm"
    const val DEFAULT_STREAM_ID = "73_aloula_w1dqfwm"
    const val DEFAULT_CHANNEL_NAME = "Al Aoula"
    const val DEFAULT_REFERER_VENOLIE = "https://venolie.com/"
    const val DEFAULT_PLAYER_LIBRARY = "EasyBroadcast eblib (HLS.js)"

    const val BROWSER_USER_AGENT =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"

    val ALLOWED_WEBVIEW_HOSTS: Set<String> = setOf(
        "venolie.com",
        "easybroadcast.io",
        "easybroadcast.fr",
        "snrtlive.ma"
    )

    val AD_HOST_BLOCKLIST: Set<String> = setOf(
        "n6wxm.com",
        "histats.com",
        "doubleclick.net",
        "googlesyndication.com",
        "googleadservices.com",
        "google-analytics.com",
        "googletagmanager.com",
        "popads.net",
        "popcash.net",
        "propellerads.com",
        "exoclick.com",
        "adsterra.com",
        "juicyads.com",
        "outbrain.com",
        "taboola.com",
        "trafficjunky.net",
        "onclickalgo.com",
        "acint.net",
        "adnxs.com",
        "mgid.com",
        "al5sm.com",
        "monetag.com",
        "richpush.co",
        "tsyndicate.com",
        "profitablecpmrate.com",
        "highperformanceformat.com"
    )

    private val IFRAME_SRC_REGEX = Regex(
        """<iframe\b[^>]*\bsrc\s*=\s*["']([^"']+)["']""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
    )
    private val PLAYER_BOX_REGEX = Regex(
        """<iframe\b[^>]*\bid\s*=\s*["']PlayerBox["'][^>]*\bsrc\s*=\s*["']([^"']+)["']""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
    )
    private val DIRECT_MEDIA_REGEX = Regex(
        """https?(?:://|\\://)[^"'\\\s<>()]+?\.(?:m3u8|mpd)(?:\?[^"'\\\s<>()]*)?""",
        RegexOption.IGNORE_CASE
    )
    private val EASYBROADCAST_EVENT_ID_REGEX = Regex(
        """easybroadcast\.io/events/([A-Za-z0-9_-]+)""",
        RegexOption.IGNORE_CASE
    )
    private val EASYBROADCAST_CORP_ID_REGEX = Regex(
        """easybroadcast\.io/(?:abr_corp|ts_corp)/([A-Za-z0-9_-]+)/""",
        RegexOption.IGNORE_CASE
    )

    enum class StreamFormat {
        HLS,
        DASH,
        OTHER
    }

    data class ExtractedStream(
        val channelName: String,
        val streamUrl: String,
        val format: StreamFormat,
        val headers: Map<String, String>,
        val playerLibrary: String,
        val sourcePageUrl: String,
        val discoveredIframeUrl: String?,
        val isEasyBroadcast: Boolean,
        val tokenQueryString: String?
    )

    sealed class HttpExtractionResult {
        data class FoundDirectStream(
            val streamUrl: String,
            val finalPageUrl: String,
            val playerLibrary: String,
            val referer: String
        ) : HttpExtractionResult()

        data class FoundIframe(
            val iframeUrl: String,
            val finalPageUrl: String,
            val playerLibrary: String
        ) : HttpExtractionResult()

        data class ChallengeDetected(
            val finalPageUrl: String,
            val httpCode: Int
        ) : HttpExtractionResult()

        data class Failed(
            val reason: String,
            val lastHttpCode: Int? = null
        ) : HttpExtractionResult()
    }

    fun isSafeHttpUrl(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        val trimmed = url.trim()
        return runCatching {
            val uri = URI(trimmed)
            val scheme = uri.scheme?.lowercase(Locale.US)
            (scheme == "http" || scheme == "https") && !uri.host.isNullOrBlank()
        }.getOrDefault(false)
    }

    fun isAllowedPlayerHost(hostOrUrl: String?): Boolean {
        if (hostOrUrl.isNullOrBlank()) return false
        val host = extractHost(hostOrUrl) ?: return false
        return ALLOWED_WEBVIEW_HOSTS.any { allowed ->
            host == allowed || host.endsWith(".$allowed")
        }
    }

    fun isAdUrl(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        val lower = url.lowercase(Locale.US)
        if (lower.contains("/histats.js") || lower.contains("vignette.min.js")) return true
        val host = extractHost(url) ?: return false
        return AD_HOST_BLOCKLIST.any { blocked ->
            host == blocked || host.endsWith(".$blocked")
        }
    }

    fun isJsChallengeHtml(html: String): Boolean {
        if (html.isBlank()) return false
        val lower = html.lowercase(Locale.US)
        return lower.contains("wsidchk") ||
            lower.contains("please wait while your request is being verified") ||
            lower.contains("one moment, please...") ||
            lower.contains("/z0f76a1d14fd21a8fb5fd0d03e0fdc3d")
    }

    fun detectPlayerLibrary(html: String): String {
        val lower = html.lowercase(Locale.US)
        return when {
            lower.contains("eblib.bundle.js") || lower.contains("easybroadcast") -> DEFAULT_PLAYER_LIBRARY
            lower.contains("hls.js") || lower.contains("hls.min.js") -> "hls.js"
            lower.contains("jwplayer") -> "JW Player"
            lower.contains("clappr") -> "Clappr"
            lower.contains("video.js") || lower.contains("videojs") -> "Video.js"
            lower.contains("shaka-player") -> "Shaka Player"
            else -> "HTML5 / inconnu"
        }
    }

    fun extractDirectStreamUrl(html: String): String? {
        if (html.isBlank()) return null
        val normalized = html
            .replace("\\/", "/")
            .replace("&amp;", "&")
        val match = DIRECT_MEDIA_REGEX.find(normalized)?.value ?: return null
        val cleaned = match.trim().trimEnd(',', ';', '"', '\'', ')')
        return cleaned.takeIf(::isSafeHttpUrl)
    }

    fun extractIframeUrl(html: String, baseUrl: String): String? {
        if (html.isBlank()) return null
        val preferred = PLAYER_BOX_REGEX.find(html)?.groupValues?.getOrNull(1)
        if (!preferred.isNullOrBlank()) {
            val resolved = resolveRelativeUrl(baseUrl, preferred.replace("&amp;", "&"))
            if (isSafeHttpUrl(resolved)) return resolved
        }
        val candidates = IFRAME_SRC_REGEX.findAll(html)
            .map { it.groupValues[1].trim().replace("&amp;", "&") }
            .filter { it.isNotBlank() && !isAdUrl(it) }
            .map { resolveRelativeUrl(baseUrl, it) }
            .filter(::isSafeHttpUrl)
            .toList()

        return candidates.firstOrNull { it.contains("easybroadcast.io", ignoreCase = true) }
            ?: candidates.firstOrNull {
                val l = it.lowercase(Locale.US)
                l.contains("player") || l.contains("embed") || l.contains("live")
            }
            ?: candidates.firstOrNull()
    }

    fun extractEasyBroadcastStreamId(url: String?): String? {
        if (url.isNullOrBlank()) return null
        EASYBROADCAST_EVENT_ID_REGEX.find(url)?.groupValues?.getOrNull(1)?.let { return it }
        EASYBROADCAST_CORP_ID_REGEX.find(url)?.groupValues?.getOrNull(1)?.let { return it }
        return null
    }

    fun detectFormat(url: String): StreamFormat {
        val path = url.substringBefore('?').lowercase(Locale.US)
        return when {
            path.endsWith(".m3u8") -> StreamFormat.HLS
            path.endsWith(".mpd") -> StreamFormat.DASH
            else -> StreamFormat.OTHER
        }
    }

    fun candidatePageUrls(rawPageUrl: String): List<String> {
        val trimmed = rawPageUrl.trim()
        val urls = LinkedHashSet<String>()
        if (trimmed.startsWith("https://", ignoreCase = true)) {
            urls.add(trimmed)
            urls.add("http://" + trimmed.substring(8))
        } else if (trimmed.startsWith("http://", ignoreCase = true)) {
            urls.add("https://" + trimmed.substring(7))
            urls.add(trimmed)
        } else {
            urls.add(PAGE_URL_HTTPS)
            urls.add(PAGE_URL_HTTP)
        }
        return urls.toList()
    }

    private fun createExtractorClient(): OkHttpClient {
        val cookieStore = ConcurrentHashMap<String, MutableList<Cookie>>()
        val memoryCookieJar = object : CookieJar {
            override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
                cookieStore[url.host] = cookies.toMutableList()
            }

            override fun loadForRequest(url: HttpUrl): List<Cookie> {
                return cookieStore[url.host].orEmpty()
            }
        }
        return NetworkClient.okHttp.newBuilder()
            .cookieJar(memoryCookieJar)
            .followRedirects(true)
            .followSslRedirects(true)
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .build()
    }

    /**
     * Fetches the venolie.com page trying both HTTPS and HTTP schemes and handling
     * cross-protocol redirects. Detects JS anti-bot challenges cleanly.
     */
    suspend fun extractViaHttp(
        pageUrl: String = PAGE_URL_HTTP
    ): HttpExtractionResult = withContext(Dispatchers.IO) {
        val client = createExtractorClient()
        var lastError = "Page inaccessible"
        var lastHttpCode: Int? = null

        for (candidate in candidatePageUrls(pageUrl)) {
            if (!isSafeHttpUrl(candidate)) continue
            logI("[EXTRACT] Trying HTTP GET: $candidate")
            val request = Request.Builder()
                .url(candidate)
                .header("User-Agent", BROWSER_USER_AGENT)
                .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                .header("Accept-Language", "fr-FR,fr;q=0.9,en-US;q=0.8,en;q=0.7")
                .header("Upgrade-Insecure-Requests", "1")
                .build()

            try {
                client.newCall(request).execute().use { response ->
                    val finalUrl = response.request.url.toString()
                    val code = response.code
                    lastHttpCode = code
                    val body = response.body?.string().orEmpty()
                    logI("[EXTRACT] HTTP $code -> finalUrl=$finalUrl (${body.length} chars)")

                    if (!response.isSuccessful) {
                        lastError = "HTTP $code sur $finalUrl"
                        return@use
                    }

                    if (isJsChallengeHtml(body)) {
                        logW("[EXTRACT] JS anti-bot challenge detected (Imunify360/wsidchk) on $finalUrl")
                        return@withContext HttpExtractionResult.ChallengeDetected(
                            finalPageUrl = finalUrl,
                            httpCode = code
                        )
                    }

                    val library = detectPlayerLibrary(body)
                    extractDirectStreamUrl(body)?.let { streamUrl ->
                        logI("[EXTRACT] Direct stream found ($library): ${SnrtChannels.redactTokenForLog(streamUrl)}")
                        return@withContext HttpExtractionResult.FoundDirectStream(
                            streamUrl = streamUrl,
                            finalPageUrl = finalUrl,
                            playerLibrary = library,
                            referer = originRefererFor(finalUrl)
                        )
                    }

                    extractIframeUrl(body, finalUrl)?.let { iframeUrl ->
                        logI("[EXTRACT] Iframe found ($library): $iframeUrl")
                        return@withContext HttpExtractionResult.FoundIframe(
                            iframeUrl = iframeUrl,
                            finalPageUrl = finalUrl,
                            playerLibrary = library
                        )
                    }

                    lastError = "Aucun flux ou iframe trouvé dans la page ($finalUrl)"
                }
            } catch (e: IOException) {
                logW("[EXTRACT] Network error on $candidate: ${e.message}")
                lastError = e.message ?: "Erreur réseau"
            } catch (t: Throwable) {
                logE("[EXTRACT] Unexpected error on $candidate: ${t.message}")
                lastError = t.message ?: "Erreur inattendue"
            }
        }

        HttpExtractionResult.Failed(reason = lastError, lastHttpCode = lastHttpCode)
    }

    /**
     * Resolves an iframe URL, direct media URL, or EasyBroadcast stream ID into a ready-to-play
     * [ExtractedStream] for ExoPlayer (Media3). Always requests a fresh token for EasyBroadcast streams.
     */
    suspend fun resolveToNativeStream(
        discoveredUrl: String,
        channelName: String = DEFAULT_CHANNEL_NAME,
        sourcePageUrl: String = PAGE_URL_HTTPS,
        playerLibrary: String = DEFAULT_PLAYER_LIBRARY,
        refererHint: String? = null,
        forceRefreshToken: Boolean = true
    ): Result<ExtractedStream> = withContext(Dispatchers.IO) {
        if (!isSafeHttpUrl(discoveredUrl)) {
            return@withContext Result.failure(IllegalArgumentException("URL de flux invalide."))
        }

        val ebId = extractEasyBroadcastStreamId(discoveredUrl)
        if (ebId != null) {
            logI("[RESOLVE] EasyBroadcast stream ID detected: $ebId (source=$discoveredUrl)")
            return@withContext resolveEasyBroadcastById(
                streamId = ebId,
                channelName = channelName,
                sourcePageUrl = sourcePageUrl,
                discoveredIframeUrl = if (discoveredUrl.contains("/events/")) discoveredUrl else DEFAULT_IFRAME_URL,
                forceRefresh = forceRefreshToken
            )
        }

        val format = detectFormat(discoveredUrl)
        val headers = buildMap {
            put("User-Agent", BROWSER_USER_AGENT)
            put("Referer", refererHint?.takeIf { isSafeHttpUrl(it) } ?: originRefererFor(sourcePageUrl))
        }
        logI(
            "[RESOLVE] Native $format stream ready: ${SnrtChannels.redactTokenForLog(discoveredUrl)} headers=${headers.keys}"
        )
        Result.success(
            ExtractedStream(
                channelName = channelName,
                streamUrl = discoveredUrl,
                format = format,
                headers = headers,
                playerLibrary = playerLibrary,
                sourcePageUrl = sourcePageUrl,
                discoveredIframeUrl = null,
                isEasyBroadcast = false,
                tokenQueryString = null
            )
        )
    }

    suspend fun resolveEasyBroadcastById(
        streamId: String = DEFAULT_STREAM_ID,
        channelName: String = DEFAULT_CHANNEL_NAME,
        sourcePageUrl: String = PAGE_URL_HTTPS,
        discoveredIframeUrl: String? = DEFAULT_IFRAME_URL,
        forceRefresh: Boolean = true
    ): Result<ExtractedStream> = withContext(Dispatchers.IO) {
        val baseUrl = SnrtChannels.buildStreamUrl(streamId)
        val snrtChannel = SnrtChannels.DEFAULT_CHANNELS.firstOrNull {
            it.streamId.equals(streamId, ignoreCase = true)
        } ?: SnrtChannels.SnrtChannel(
            id = streamId,
            name = channelName,
            streamId = streamId,
            baseUrl = baseUrl
        )

        val tokenResult = SnrtChannels.resolveStreamUrl(
            channel = snrtChannel,
            forceRefresh = forceRefresh
        )
        tokenResult.map { resolved ->
            val tokenQs = SnrtChannels.extractTokenQueryString(resolved.url)
            logI(
                "[RESOLVE] EasyBroadcast ready ($channelName): url=${SnrtChannels.redactTokenForLog(resolved.url)} " +
                    "headers=${resolved.headers.keys} fromCache=${resolved.fromCache}"
            )
            ExtractedStream(
                channelName = channelName,
                streamUrl = resolved.url,
                format = StreamFormat.HLS,
                headers = resolved.headers,
                playerLibrary = DEFAULT_PLAYER_LIBRARY,
                sourcePageUrl = sourcePageUrl,
                discoveredIframeUrl = discoveredIframeUrl,
                isEasyBroadcast = true,
                tokenQueryString = tokenQs
            )
        }
    }

    fun originRefererFor(url: String): String {
        return runCatching {
            val uri = URI(url)
            if (uri.scheme != null && uri.host != null) {
                "${uri.scheme}://${uri.host}/"
            } else {
                DEFAULT_REFERER_VENOLIE
            }
        }.getOrDefault(DEFAULT_REFERER_VENOLIE)
    }

    private fun resolveRelativeUrl(baseUrl: String, candidate: String): String {
        val trimmed = candidate.trim()
        return when {
            trimmed.startsWith("//") -> {
                val scheme = runCatching { URI(baseUrl).scheme }.getOrNull() ?: "https"
                "$scheme:$trimmed"
            }
            trimmed.startsWith("http://", ignoreCase = true) ||
                trimmed.startsWith("https://", ignoreCase = true) -> trimmed
            else -> runCatching { URI(baseUrl).resolve(trimmed).toString() }.getOrDefault(trimmed)
        }
    }

    private fun extractHost(hostOrUrl: String): String? {
        val cleaned = hostOrUrl.trim()
        val rawHost = if (cleaned.contains("://")) {
            runCatching { URI(cleaned).host }.getOrNull()
        } else {
            cleaned.substringBefore('/').substringBefore(':').substringBefore('?')
        }
        return rawHost?.lowercase(Locale.US)?.removePrefix("www.")?.takeIf { it.isNotBlank() }
    }

    internal fun logD(msg: String) {
        if (BuildConfig.DEBUG) {
            runCatching { Log.d(TAG, msg) }
        }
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
