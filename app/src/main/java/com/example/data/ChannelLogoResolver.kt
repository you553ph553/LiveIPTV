package com.example.data

import android.content.Context
import com.example.BuildConfig
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.Request
import java.net.URLEncoder
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap

/**
 * Resolves TV channel logos automatically when an M3U entry has no tvg-logo
 * or when its original logo URL fails to load.
 * Sources (in order):
 * 1. Google Images static (gbv=1) & standard (udm=2)
 * 2. DuckDuckGo Images JSON (i.js) & Bing Images
 * 3. Wikimedia Commons File API (320px raster PNG thumbnails)
 * 4. iptv-org official logos index (logos.json)
 */
object ChannelLogoResolver {

    private const val PREFS_NAME = "channel_logo_cache_v2"
    private const val PREF_KEY_PREFIX = "logo_"
    private const val MAX_CANDIDATES = 10

    private val resolverScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lookupSemaphore = Semaphore(permits = 3)
    private val iptvOrgMutex = Mutex()
    private val jsonParser = Json { ignoreUnknownKeys = true }

    private val memoryCache: MutableMap<String, String> = Collections.synchronizedMap(
        object : LinkedHashMap<String, String>(64, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, String>?): Boolean {
                return size > 300
            }
        }
    )
    private val failedUrls: MutableSet<String> = Collections.synchronizedSet(HashSet())
    private val inFlight = ConcurrentHashMap<String, Deferred<List<String>>>()

    @Volatile
    private var iptvOrgLogosBySlug: Map<String, String>? = null

    private const val BROWSER_USER_AGENT =
        "Mozilla/5.0 (Linux; Android 13; Pixel 7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36"
    private val WIKIMEDIA_USER_AGENT =
        "LiveIPTV/${BuildConfig.VERSION_NAME} (https://github.com/you553ph553/liveIPTV; Android)"

    private val DIRECT_IMAGE_REGEX = Regex(
        """https?://[^"'\\\s<>()]+?\.(?:png|webp|jpg|jpeg)(?:\?[^"'\\\s<>()]*)?""",
        RegexOption.IGNORE_CASE
    )
    private val GOOGLE_TBN_REGEX = Regex(
        """https?://(?:encrypted-tbn\d*|t\d+)\.gstatic\.com/images\?q=tbn:[^"'\\\s<>()]+""",
        RegexOption.IGNORE_CASE
    )
    private val DDG_VQD_REGEX = Regex(
        """vqd\s*[:=]\s*["']?([0-9]+-[0-9]+(?:-[0-9]+)?)["']?""",
        RegexOption.IGNORE_CASE
    )
    private val BING_MURL_REGEX = Regex(
        """murl(?:&quot;|"|\\"):\s*(?:&quot;|"|\\")(https?://[^"'&\\\s<>]+)(?:&quot;|"|\\")""",
        RegexOption.IGNORE_CASE
    )
    private val BING_TBN_REGEX = Regex(
        """https?://tse\d+\.mm\.bing\.net/th\?[^"'\\\s<>()]+""",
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
        val withScheme = when {
            cleaned.startsWith("//") -> "https:$cleaned"
            cleaned.startsWith("http://encrypted-tbn", ignoreCase = true) ||
                cleaned.startsWith("http://t0.gstatic.com", ignoreCase = true) ||
                cleaned.startsWith("http://t1.gstatic.com", ignoreCase = true) ||
                cleaned.startsWith("http://t2.gstatic.com", ignoreCase = true) ||
                cleaned.startsWith("http://t3.gstatic.com", ignoreCase = true) ||
                cleaned.startsWith("http://tse", ignoreCase = true) ||
                cleaned.startsWith("http://upload.wikimedia.org", ignoreCase = true) ->
                "https://" + cleaned.removePrefix("http://")
            else -> cleaned
        }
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

    private fun compactSlug(raw: String): String {
        return normalizeChannelKey(raw).filter { it.isLetterOrDigit() }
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
        if (memoryCache[key] == normalized) {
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
        channelGroup: String? = null,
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
                        fetchCandidatesNetwork(channelName, channelGroup)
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

    private suspend fun fetchCandidatesNetwork(
        channelName: String,
        channelGroup: String?
    ): List<String> {
        val cleanName = normalizeChannelKey(channelName).ifBlank { channelName.trim() }
        val cleanGroup = channelGroup?.trim()?.takeIf {
            it.isNotEmpty() &&
                !it.equals("Sans groupe", ignoreCase = true) &&
                !it.equals("Favoris", ignoreCase = true) &&
                !cleanName.contains(it, ignoreCase = true)
        }
        val queryBase = if (cleanName.length <= 4 && cleanGroup != null) {
            "$cleanName $cleanGroup"
        } else {
            cleanName
        }
        val encodedQuery = URLEncoder.encode("$queryBase tv channel logo", "UTF-8")

        val collected = LinkedHashSet<String>()

        // 1. Google Images Basic/Non-JS HTML (gbv=1 returns static <img src="https://encrypted-tbn...">)
        val googleStaticUrl =
            "https://www.google.com/search?q=$encodedQuery&tbm=isch&gbv=1&hl=fr&safe=active"
        fetchText(
            url = googleStaticUrl,
            userAgent = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36",
            extraHeaders = mapOf(
                "Cookie" to "CONSENT=YES+cb.20210328-17-p0.fr+FX+475; SOCS=CAI",
                "Referer" to "https://www.google.com/"
            )
        )?.let { html ->
            collected.addAll(parseGoogleImagesHtml(html))
        }

        // 2. Google Images standard HTML if static mode yielded nothing
        if (collected.isEmpty()) {
            val googleModernUrl =
                "https://www.google.com/search?q=$encodedQuery&tbm=isch&udm=2&hl=fr&safe=active"
            fetchText(
                url = googleModernUrl,
                extraHeaders = mapOf(
                    "Cookie" to "CONSENT=YES+cb.20210328-17-p0.fr+FX+475; SOCS=CAI",
                    "Referer" to "https://www.google.com/"
                )
            )?.let { html ->
                collected.addAll(parseGoogleImagesHtml(html))
            }
        }

        // 3. DuckDuckGo Images JSON (clean JSON API via vqd token)
        if (collected.size < 2) {
            fetchDuckDuckGoImages(encodedQuery).forEach { collected += it }
        }

        // 4. Bing Images fallback
        if (collected.isEmpty()) {
            val bingUrl = "https://www.bing.com/images/search?q=$encodedQuery&form=HDRSC2&first=1"
            fetchText(
                url = bingUrl,
                extraHeaders = mapOf("Referer" to "https://www.bing.com/")
            )?.let { html ->
                collected.addAll(parseBingImagesHtml(html))
            }
        }

        // 5. Wikimedia Commons File API (converts even SVG logos to 320px raster PNGs)
        if (collected.size < 3) {
            val commonsQuery = URLEncoder.encode("$queryBase logo", "UTF-8")
            val commonsUrl =
                "https://commons.wikimedia.org/w/api.php?action=query&generator=search" +
                    "&gsrnamespace=6&gsrsearch=$commonsQuery&gsrlimit=6" +
                    "&prop=imageinfo&iiprop=url&iiurlwidth=320&format=json"
            fetchText(
                url = commonsUrl,
                accept = "application/json",
                userAgent = WIKIMEDIA_USER_AGENT
            )?.let { json ->
                collected.addAll(parseWikimediaCommonsJson(json))
            }
        }

        // 6. iptv-org official logos.json fallback (reliable CDN backup when search engines block/limit)
        if (collected.size < 3) {
            lookupIptvOrgLogo(channelName)?.let { collected += it }
        }

        return collected
            .filterNot { failedUrls.contains(it) }
            .take(MAX_CANDIDATES)
    }

    private fun fetchDuckDuckGoImages(encodedQuery: String): List<String> {
        val landing = fetchText(
            url = "https://duckduckgo.com/?q=$encodedQuery&iax=images&ia=images",
            extraHeaders = mapOf("Referer" to "https://duckduckgo.com/")
        ) ?: return emptyList()

        val vqd = DDG_VQD_REGEX.find(landing)?.groupValues?.getOrNull(1) ?: return emptyList()
        val encodedVqd = URLEncoder.encode(vqd, "UTF-8")
        val json = fetchText(
            url = "https://duckduckgo.com/i.js?l=fr-fr&o=json&q=$encodedQuery&vqd=$encodedVqd&f=,,,&p=1",
            accept = "application/json, text/javascript, */*; q=0.01",
            extraHeaders = mapOf("Referer" to "https://duckduckgo.com/")
        ) ?: return emptyList()

        return parseDuckDuckGoJson(json)
    }

    internal fun parseDuckDuckGoJson(json: String): List<String> {
        if (json.isBlank()) return emptyList()
        return runCatching {
            val root = jsonParser.parseToJsonElement(json).jsonObject
            val results = root["results"]?.jsonArray ?: return@runCatching emptyList()
            val urls = LinkedHashSet<String>()
            for (elem in results) {
                val obj = elem.jsonObject
                val thumb = obj["thumbnail"]?.jsonPrimitive?.contentOrNull?.let(::normalizeLogoUrl)
                val img = obj["image"]?.jsonPrimitive?.contentOrNull?.let(::normalizeLogoUrl)
                if (thumb != null && isUsableLogoUrl(thumb)) urls += thumb
                if (img != null && isUsableLogoUrl(img)) urls += img
                if (urls.size >= 5) break
            }
            urls.toList()
        }.getOrDefault(emptyList())
    }

    private suspend fun lookupIptvOrgLogo(channelName: String): String? {
        val index = getOrLoadIptvOrgIndex() ?: return null
        val slug = compactSlug(channelName)
        if (slug.isEmpty()) return null

        index[slug]?.let { return it }
        // Try matching without trailing "arabic" / "tv" (e.g. "medi1tvarabic" -> "medi1tv")
        val stripped = slug
            .removeSuffix("arabic")
            .removeSuffix("tv")
            .trim()
        if (stripped.isNotEmpty()) {
            index[stripped]?.let { return it }
            index["${stripped}tv"]?.let { return it }
        }
        return index.entries.firstOrNull { (k, _) ->
            k.length >= 4 && (slug.startsWith(k) || k.startsWith(slug))
        }?.value
    }

    private suspend fun getOrLoadIptvOrgIndex(): Map<String, String>? {
        iptvOrgLogosBySlug?.let { return it }
        return iptvOrgMutex.withLock {
            iptvOrgLogosBySlug?.let { return@withLock it }
            val json = fetchText(
                url = "https://iptv-org.github.io/api/logos.json",
                accept = "application/json",
                userAgent = WIKIMEDIA_USER_AGENT
            ) ?: return@withLock null
            val parsed = parseIptvOrgLogosJson(json)
            iptvOrgLogosBySlug = parsed
            parsed
        }
    }

    internal fun parseIptvOrgLogosJson(json: String): Map<String, String> {
        if (json.isBlank()) return emptyMap()
        return runCatching {
            val arr = jsonParser.parseToJsonElement(json).jsonArray
            val map = HashMap<String, String>(arr.size.coerceAtLeast(16))
            for (elem in arr) {
                val obj = elem.jsonObject
                val format = obj["format"]?.jsonPrimitive?.contentOrNull.orEmpty()
                if (format.equals("SVG", ignoreCase = true)) continue
                val channelId = obj["channel"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val url = obj["url"]?.jsonPrimitive?.contentOrNull?.let(::normalizeLogoUrl) ?: continue
                if (!isUsableLogoUrl(url)) continue
                val baseId = channelId.substringBefore('.').lowercase().filter { it.isLetterOrDigit() }
                if (baseId.isNotEmpty() && !map.containsKey(baseId)) {
                    map[baseId] = url
                }
            }
            map
        }.getOrDefault(emptyMap())
    }

    private fun fetchText(
        url: String,
        accept: String = "text/html,application/xhtml+xml,application/json;q=0.9,*/*;q=0.8",
        userAgent: String = BROWSER_USER_AGENT,
        extraHeaders: Map<String, String> = emptyMap()
    ): String? {
        return runCatching {
            val builder = Request.Builder()
                .url(url)
                .header("User-Agent", userAgent)
                .header("Accept", accept)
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
                if (tbnUrls.size >= 5) break
            }
        }

        for (match in DIRECT_IMAGE_REGEX.findAll(unescaped)) {
            val cleaned = cleanExtractedUrl(match.value)
            if (cleaned != null && isUsableLogoUrl(cleaned)) {
                directUrls += cleaned
                if (directUrls.size >= 5) break
            }
        }

        // Google's encrypted-tbn / t0..t3 thumbnails are hotlink-proof and fast; try them first,
        // with direct PNG/WebP logos immediately after as fallback.
        val ordered = LinkedHashSet<String>()
        tbnUrls.take(4).forEach { ordered += it }
        directUrls.filter { it.contains(".png", ignoreCase = true) || it.contains(".webp", ignoreCase = true) }
            .take(3)
            .forEach { ordered += it }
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
        tbnUrls.take(4).forEach { ordered += it }
        directUrls.forEach { ordered += it }
        return ordered.take(MAX_CANDIDATES).toList()
    }

    internal fun parseWikimediaCommonsJson(json: String): List<String> {
        if (json.isBlank()) return emptyList()
        return runCatching {
            val root = jsonParser.parseToJsonElement(json).jsonObject
            val pages = root["query"]?.jsonObject?.get("pages")?.jsonObject ?: return@runCatching emptyList()
            val urls = LinkedHashSet<String>()
            for ((_, pageElem) in pages) {
                val imageInfoArr = pageElem.jsonObject["imageinfo"]?.jsonArray ?: continue
                for (infoElem in imageInfoArr) {
                    val info = infoElem.jsonObject
                    val thumb = info["thumburl"]?.jsonPrimitive?.contentOrNull?.let(::normalizeLogoUrl)
                    val raw = info["url"]?.jsonPrimitive?.contentOrNull?.let(::normalizeLogoUrl)
                    if (thumb != null && isUsableLogoUrl(thumb)) urls += thumb
                    if (raw != null && isUsableLogoUrl(raw)) urls += raw
                }
            }
            urls.take(MAX_CANDIDATES).toList()
        }.getOrDefault(emptyList())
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
            "doubleclick.net",
            "duckduckgo.com/assets"
        )
        return blockedHosts.none { lower.contains(it) }
    }
}
