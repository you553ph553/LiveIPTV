package com.example.data

import android.content.Context
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.net.URLEncoder
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap

/**
 * Resolves TV channel logos automatically when an M3U entry has no tvg-logo
 * or when its original logo URL fails to load. Queries Google Images first,
 * with Bing Images and Wikimedia PageImages fallbacks, and caches verified URLs
 * in memory + SharedPreferences to keep RAM and network usage low.
 */
object ChannelLogoResolver {

    private const val PREFS_NAME = "channel_logo_cache"
    private const val PREF_KEY_PREFIX = "logo_"
    private const val MAX_CANDIDATES = 8

    private val resolverScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lookupSemaphore = Semaphore(permits = 3)
    private val memoryCache: MutableMap<String, String> = Collections.synchronizedMap(
        object : LinkedHashMap<String, String>(64, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, String>?): Boolean {
                return size > 300
            }
        }
    )
    private val failedUrls: MutableSet<String> = Collections.synchronizedSet(HashSet())
    private val inFlight = ConcurrentHashMap<String, Deferred<List<String>>>()

    private const val BROWSER_USER_AGENT =
        "Mozilla/5.0 (Linux; Android 13; Pixel 7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36"

    private val DIRECT_IMAGE_REGEX = Regex(
        """https?://[^"'\\\s<>()]+?\.(?:png|webp|jpg|jpeg)(?:\?[^"'\\\s<>()]*)?""",
        RegexOption.IGNORE_CASE
    )
    private val GOOGLE_TBN_REGEX = Regex(
        """https://encrypted-tbn\d*\.gstatic\.com/images\?q=tbn:[^"'\\\s<>()]+""",
        RegexOption.IGNORE_CASE
    )
    private val BING_MURL_REGEX = Regex(
        """murl(?:&quot;|"|\\"):\s*(?:&quot;|"|\\")(https?://[^"'&\\\s<>]+)(?:&quot;|"|\\")""",
        RegexOption.IGNORE_CASE
    )
    private val BING_TBN_REGEX = Regex(
        """https://tse\d+\.mm\.bing\.net/th\?[^"'\\\s<>()]+""",
        RegexOption.IGNORE_CASE
    )

    fun normalizeLogoUrl(rawUrl: String?): String? {
        val cleaned = rawUrl?.trim()?.trim('"', '\'') ?: return null
        if (cleaned.isEmpty()) return null
        if (cleaned.equals("null", ignoreCase = true) ||
            cleaned.equals("none", ignoreCase = true) ||
            cleaned.equals("n/a", ignoreCase = true)
        ) {
            return null
        }
        val withScheme = if (cleaned.startsWith("//")) "https:$cleaned" else cleaned
        val lower = withScheme.lowercase()
        if (!lower.startsWith("http://") && !lower.startsWith("https://")) {
            return null
        }
        return withScheme
    }

    internal fun normalizeChannelKey(channelName: String): String {
        return channelName
            .lowercase()
            .replace(Regex("""\[[^\]]*]|\([^)]*\)"""), " ")
            .replace(Regex("""\b(hd|fhd|uhd|4k|sd|hevc|vip|live|ar|fr)\b"""), " ")
            .replace(Regex("""[^\p{L}\p{N}]+"""), " ")
            .trim()
    }

    fun getCachedLogo(context: Context, channelName: String?): String? {
        val key = channelName?.let(::normalizeChannelKey)?.takeIf { it.isNotEmpty() } ?: return null
        memoryCache[key]?.let { cached ->
            if (!failedUrls.contains(cached)) return cached
        }
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val saved = prefs.getString(PREF_KEY_PREFIX + key, null)?.let(::normalizeLogoUrl)
        if (saved != null && !failedUrls.contains(saved)) {
            memoryCache[key] = saved
            return saved
        }
        return null
    }

    fun rememberWorkingLogo(context: Context, channelName: String?, url: String?) {
        val key = channelName?.let(::normalizeChannelKey)?.takeIf { it.isNotEmpty() } ?: return
        val normalized = normalizeLogoUrl(url) ?: return
        failedUrls.remove(normalized)
        memoryCache[key] = normalized
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(PREF_KEY_PREFIX + key, normalized)
            .apply()
    }

    fun markFailed(context: Context, channelName: String?, url: String?) {
        val normalized = normalizeLogoUrl(url) ?: return
        failedUrls.add(normalized)
        val key = channelName?.let(::normalizeChannelKey)?.takeIf { it.isNotEmpty() } ?: return
        if (memoryCache.get(key) == normalized) {
            memoryCache.remove(key)
        }
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (prefs.getString(PREF_KEY_PREFIX + key, null) == normalized) {
            prefs.edit().remove(PREF_KEY_PREFIX + key).apply()
        }
    }

    suspend fun resolveLogoCandidates(
        context: Context,
        channelName: String,
        failedUrl: String? = null
    ): List<String> {
        if (failedUrl != null) {
            markFailed(context, channelName, failedUrl)
        }

        val cached = getCachedLogo(context, channelName)
        if (cached != null) return listOf(cached)

        val key = normalizeChannelKey(channelName).ifEmpty { channelName.trim().lowercase() }
        if (key.isEmpty()) return emptyList()

        val existing = inFlight[key]
        if (existing != null) {
            return existing.await().filterNot { failedUrls.contains(it) }
        }

        val deferred = CompletableDeferred<List<String>>()
        val race = inFlight.putIfAbsent(key, deferred)
        if (race != null) {
            return race.await().filterNot { failedUrls.contains(it) }
        }

        resolverScope.launch {
            try {
                val results = lookupSemaphore.withPermit {
                    withContext(Dispatchers.IO) {
                        fetchCandidatesNetwork(channelName)
                    }
                }
                deferred.complete(results)
            } catch (_: Throwable) {
                deferred.complete(emptyList())
            } finally {
                inFlight.remove(key, deferred)
            }
        }

        return deferred.await().filterNot { failedUrls.contains(it) }
    }

    private fun fetchCandidatesNetwork(channelName: String): List<String> {
        val cleanQuery = normalizeChannelKey(channelName).ifBlank { channelName.trim() }
        val encodedQuery = URLEncoder.encode("$cleanQuery tv channel logo png", "UTF-8")

        val collected = LinkedHashSet<String>()

        // 1. Primary: Google Images
        val googleUrl = "https://www.google.com/search?q=$encodedQuery&tbm=isch&udm=2&hl=fr&safe=active"
        fetchHtml(
            url = googleUrl,
            extraHeaders = mapOf(
                "Cookie" to "CONSENT=YES+cb.20210328-17-p0.fr+FX+475; SOCS=CAI",
                "Referer" to "https://www.google.com/"
            )
        )?.let { html ->
            collected.addAll(parseGoogleImagesHtml(html))
        }

        // 2. Fallback: Bing Images (if Google returned nothing or failed)
        if (collected.isEmpty()) {
            val bingUrl = "https://www.bing.com/images/search?q=$encodedQuery&form=HDRSC2&first=1"
            fetchHtml(
                url = bingUrl,
                extraHeaders = mapOf("Referer" to "https://www.bing.com/")
            )?.let { html ->
                collected.addAll(parseBingImagesHtml(html))
            }
        }

        // 3. Fallback: Wikipedia PageImages JSON API
        if (collected.isEmpty()) {
            val wikiSearch = URLEncoder.encode("$cleanQuery TV", "UTF-8")
            val wikiUrl =
                "https://en.wikipedia.org/w/api.php?action=query&generator=search&gsrsearch=$wikiSearch" +
                    "&gsrlimit=3&prop=pageimages&pithumbsize=320&format=json"
            fetchHtml(url = wikiUrl)?.let { json ->
                collected.addAll(parseWikipediaJson(json))
            }
        }

        return collected
            .filterNot { failedUrls.contains(it) }
            .take(MAX_CANDIDATES)
    }

    private fun fetchHtml(url: String, extraHeaders: Map<String, String> = emptyMap()): String? {
        return runCatching {
            val builder = Request.Builder()
                .url(url)
                .header("User-Agent", BROWSER_USER_AGENT)
                .header("Accept", "text/html,application/xhtml+xml,application/json;q=0.9,*/*;q=0.8")
                .header("Accept-Language", "fr-FR,fr;q=0.9,en-US;q=0.8,en;q=0.7")
            extraHeaders.forEach { (k, v) -> builder.header(k, v) }

            NetworkClient.okHttp.newCall(builder.build()).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                resp.body?.string()
            }
        }.getOrNull()
    }

    internal fun parseGoogleImagesHtml(html: String): List<String> {
        if (html.isBlank()) return emptyList()
        val unescaped = unescapeEscapedUrls(html)

        val directUrls = LinkedHashSet<String>()
        val tbnUrls = LinkedHashSet<String>()

        for (match in GOOGLE_TBN_REGEX.findAll(unescaped)) {
            val cleaned = cleanExtractedUrl(match.value)
            if (cleaned != null) {
                tbnUrls += cleaned
                if (tbnUrls.size >= 4) break
            }
        }

        for (match in DIRECT_IMAGE_REGEX.findAll(unescaped)) {
            val cleaned = cleanExtractedUrl(match.value)
            if (cleaned != null && isUsableLogoUrl(cleaned)) {
                directUrls += cleaned
                if (directUrls.size >= 4) break
            }
        }

        // Put Google's fast, hotlink-proof encrypted-tbn thumbnails early alongside clean direct PNG/WebP logos
        val ordered = LinkedHashSet<String>()
        directUrls.filter { it.contains(".png", ignoreCase = true) || it.contains(".webp", ignoreCase = true) }
            .take(2)
            .forEach { ordered += it }
        tbnUrls.take(3).forEach { ordered += it }
        directUrls.forEach { ordered += it }
        return ordered.take(MAX_CANDIDATES).toList()
    }

    internal fun parseBingImagesHtml(html: String): List<String> {
        if (html.isBlank()) return emptyList()
        val unescaped = unescapeEscapedUrls(html)
        val directUrls = LinkedHashSet<String>()
        val tbnUrls = LinkedHashSet<String>()

        for (match in BING_MURL_REGEX.findAll(unescaped)) {
            val cleaned = cleanExtractedUrl(match.groupValues[1])
            if (cleaned != null && isUsableLogoUrl(cleaned)) {
                directUrls += cleaned
                if (directUrls.size >= 4) break
            }
        }
        for (match in BING_TBN_REGEX.findAll(unescaped)) {
            val cleaned = cleanExtractedUrl(match.value)
            if (cleaned != null) {
                tbnUrls += cleaned
                if (tbnUrls.size >= 4) break
            }
        }

        val ordered = LinkedHashSet<String>()
        tbnUrls.take(3).forEach { ordered += it }
        directUrls.forEach { ordered += it }
        return ordered.take(MAX_CANDIDATES).toList()
    }

    internal fun parseWikipediaJson(json: String): List<String> {
        if (json.isBlank()) return emptyList()
        val unescaped = unescapeEscapedUrls(json)
        val thumbRegex = Regex(""""source"\s*:\s*"(https?://[^"]+)"""", RegexOption.IGNORE_CASE)
        return thumbRegex.findAll(unescaped)
            .mapNotNull { normalizeLogoUrl(it.groupValues[1]) }
            .filter { isUsableLogoUrl(it) }
            .distinct()
            .take(MAX_CANDIDATES)
            .toList()
    }

    private fun unescapeEscapedUrls(raw: String): String {
        return raw
            .replace("\\u003d", "=", ignoreCase = true)
            .replace("\\u0026", "&", ignoreCase = true)
            .replace("\\u002F", "/", ignoreCase = true)
            .replace("\\/", "/")
            .replace("&amp;", "&")
    }

    private fun cleanExtractedUrl(raw: String): String? {
        val trimmed = raw.trim().trimEnd(',', ';', '\\', '"', '\'')
        return normalizeLogoUrl(trimmed)
    }

    private fun isUsableLogoUrl(url: String): Boolean {
        val lower = url.lowercase()
        if (lower.endsWith(".svg") || lower.contains(".svg?")) return false
        if (lower.endsWith(".ico") || lower.contains(".ico?")) return false
        val blockedHosts = listOf(
            "google.com/images",
            "gstatic.com/images/branding",
            "gstatic.com/ui",
            "fonts.gstatic.com",
            "schema.org",
            "w3.org",
            "bing.com/sa/",
            "bing.com/rp/",
            "facebook.com/tr",
            "doubleclick.net"
        )
        return blockedHosts.none { lower.contains(it) }
    }
}
