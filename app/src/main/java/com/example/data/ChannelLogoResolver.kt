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
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.Request
import java.io.BufferedReader
import java.io.Reader
import java.io.StringReader
import java.net.URLEncoder
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * Resolves TV channel logos automatically when an M3U entry has no tvg-logo
 * or when its original logo URL fails to load.
 *
 * Sources (ordered by reliability & speed on Android / Android TV):
 * 1. iptv-org official logos.json & channels.json (matched by tvg-id, slug, and aliases; PNG/WebP/SVG)
 * 2. Wikipedia PageImages API (en & fr)
 * 3. Wikimedia Commons File API (raster thumbnails + SVG)
 * 4. Google Images, Bing Images & DuckDuckGo Images fallbacks
 */
object ChannelLogoResolver {

    private const val PREFS_NAME = "channel_logo_cache_v3"
    private const val PREF_KEY_PREFIX = "logo_"
    private const val MAX_CANDIDATES = 10

    private val resolverScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lookupSemaphore = Semaphore(permits = 6)
    private val iptvOrgMutex = Mutex()
    private val iptvOrgChannelsMutex = Mutex()
    private val jsonParser = Json { ignoreUnknownKeys = true }

    private val logoHttpClient by lazy {
        NetworkClient.okHttp.newBuilder()
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(7, TimeUnit.SECONDS)
            .callTimeout(9, TimeUnit.SECONDS)
            .build()
    }

    private const val MAX_MEMORY_CACHE = 256
    private const val MAX_FAILED_URLS = 400
    private const val INDEX_TTL_MS = 120_000L

    private val memoryCache: MutableMap<String, String> = Collections.synchronizedMap(
        object : LinkedHashMap<String, String>(48, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, String>?): Boolean {
                return size > MAX_MEMORY_CACHE
            }
        }
    )
    private val failedUrls: MutableSet<String> = Collections.synchronizedSet(LinkedHashSet())
    private val inFlight = ConcurrentHashMap<String, Deferred<List<String>>>()

    internal data class IptvOrgLogoIndex(
        val byExactId: Map<String, List<String>>,
        val bySlug: Map<String, List<String>>
    )

    private data class ScoredLogoUrl(
        val url: String,
        val inUse: Boolean,
        val isSvg: Boolean
    )

    @Volatile
    private var iptvOrgIndex: IptvOrgLogoIndex? = null

    @Volatile
    private var iptvOrgChannelNameToId: Map<String, String>? = null

    @Volatile
    private var indexTrimJob: kotlinx.coroutines.Job? = null

    private fun scheduleIndexRelease() {
        indexTrimJob?.cancel()
        indexTrimJob = resolverScope.launch {
            kotlinx.coroutines.delay(INDEX_TTL_MS)
            iptvOrgIndex = null
            iptvOrgChannelNameToId = null
        }
    }

    private fun recordFailedUrl(url: String) {
        synchronized(failedUrls) {
            if (failedUrls.size >= MAX_FAILED_URLS) {
                val it = failedUrls.iterator()
                if (it.hasNext()) {
                    it.next()
                    it.remove()
                }
            }
            failedUrls.add(url)
        }
    }

    fun trimMemory(aggressive: Boolean = false) {
        indexTrimJob?.cancel()
        indexTrimJob = null
        iptvOrgIndex = null
        iptvOrgChannelNameToId = null
        if (aggressive) {
            memoryCache.clear()
            synchronized(failedUrls) {
                failedUrls.clear()
            }
        }
    }

    private const val BROWSER_USER_AGENT =
        "Mozilla/5.0 (Linux; Android 13; Pixel 7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36"
    private val WIKIMEDIA_USER_AGENT =
        "LiveIPTV/${BuildConfig.VERSION_NAME} (https://github.com/you553ph553/LiveIPTV; Android)"

    private val DIRECT_IMAGE_REGEX = Regex(
        """https?://[^"'\\\s<>()]+?\.(?:png|webp|jpg|jpeg|svg)(?:\?[^"'\\\s<>()]*)?""",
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
    private val PAREN_BRACKET_REGEX = Regex("""\[[^\]]*]|\([^)]*\)""")
    private val QUALITY_TAG_REGEX = Regex("""\b(hd|fhd|uhd|4k|sd|hevc|vip|live|ar|fr)\b""")
    private val NON_ALNUM_REGEX = Regex("""[^\p{L}\p{N}]+""")

    private const val MAX_NORMALIZED_KEY_CACHE = 512
    private val normalizedKeyCache: MutableMap<String, String> = Collections.synchronizedMap(
        object : LinkedHashMap<String, String>(64, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, String>?): Boolean {
                return size > MAX_NORMALIZED_KEY_CACHE
            }
        }
    )

    private val SLUG_ALIASES = mapOf(
        "aljazeeraarabic" to "aljazeera",
        "aljazeeramubashir" to "aljazeeramubasher",
        "medi1tvarabic" to "medi1tv",
        "makkahtv" to "makkah",
        "mbcmisr" to "mbcmasr",
        "mbcegypt" to "mbcmasr",
        "alaoula" to "alaoula",
        "aloula" to "alaoula",
        "arryadia" to "arryadia",
        "athaqafia" to "athaqafia",
        "arrabia" to "athaqafia",
        "almaghribia" to "almaghribia",
        "assadissa" to "assadissa",
        "tamazight" to "tamazighttv",
        "laayoune" to "laayounetv"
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
                cleaned.startsWith("http://upload.wikimedia.org", ignoreCase = true) ||
                cleaned.startsWith("http://raw.githubusercontent.com", ignoreCase = true) ->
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
        normalizedKeyCache[channelName]?.let { return it }
        val normalized = channelName
            .lowercase()
            .replace("+", " plus ")
            .replace("&", " and ")
            .replace(PAREN_BRACKET_REGEX, " ")
            .replace(QUALITY_TAG_REGEX, " ")
            .replace(NON_ALNUM_REGEX, " ")
            .trim()
        normalizedKeyCache[channelName] = normalized
        return normalized
    }

    internal fun compactSlug(raw: String): String {
        return normalizeChannelKey(raw).filter { it.isLetterOrDigit() }
    }

    private fun cacheKey(channelName: String?, tvgId: String?): String? {
        val idPart = tvgId?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }
        val namePart = channelName?.let(::normalizeChannelKey)?.takeIf { it.isNotEmpty() }
        return when {
            idPart != null && namePart != null -> "${idPart}__${namePart}"
            idPart != null -> idPart
            else -> namePart
        }
    }

    fun getCachedLogo(context: Context, channelName: String?, tvgId: String? = null): String? {
        val key = cacheKey(channelName, tvgId) ?: return null
        memoryCache[key]?.let { cached ->
            if (!failedUrls.contains(cached)) return cached
        }
        return null
    }

    fun rememberWorkingLogo(
        context: Context,
        channelName: String?,
        url: String?,
        tvgId: String? = null
    ) {
        val key = cacheKey(channelName, tvgId) ?: return
        val normalized = normalizeLogoUrl(url) ?: return
        failedUrls.remove(normalized)
        memoryCache[key] = normalized
    }

    fun markFailed(
        context: Context,
        channelName: String?,
        url: String?,
        tvgId: String? = null
    ) {
        val normalized = normalizeLogoUrl(url) ?: return
        recordFailedUrl(normalized)
        val key = cacheKey(channelName, tvgId) ?: return
        if (memoryCache[key] == normalized) {
            memoryCache.remove(key)
        }
    }

    suspend fun resolveLogoCandidates(
        context: Context,
        channelName: String,
        channelGroup: String? = null,
        tvgId: String? = null,
        failedUrl: String? = null
    ): List<String> {
        if (failedUrl != null) {
            markFailed(context, channelName, failedUrl, tvgId)
        }

        val cached = getCachedLogo(context, channelName, tvgId)
        if (cached != null) return listOf(cached)

        val key = cacheKey(channelName, tvgId)
            ?: channelName.trim().lowercase().takeIf { it.isNotEmpty() }
            ?: return emptyList()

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
                        fetchCandidatesNetwork(channelName, channelGroup, tvgId)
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
        channelGroup: String?,
        tvgId: String?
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

        val collected = LinkedHashSet<String>()

        // 1. iptv-org official logos.json + channels.json (fast CDN, zero CAPTCHA, supports SVG & PNG)
        lookupIptvOrgLogos(channelName, tvgId).forEach { collected += it }

        // 2. Wikipedia PageImages API (official channel logos from Wikipedia articles)
        if (collected.size < 3) {
            fetchWikipediaLogos(queryBase, cleanName).forEach { collected += it }
        }

        // 3. Wikimedia Commons File API (320px raster PNG thumbnails + SVG)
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

        // 4. Search engines fallback (Google Images, Bing Images, DuckDuckGo)
        if (collected.size < 3) {
            val encodedQuery = URLEncoder.encode("$queryBase tv channel logo", "UTF-8")

            fetchText(
                url = "https://www.google.com/search?q=$encodedQuery&tbm=isch&gbv=1&hl=fr&safe=active",
                userAgent = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36",
                extraHeaders = mapOf(
                    "Cookie" to "CONSENT=YES+cb.20210328-17-p0.fr+FX+475; SOCS=CAI",
                    "Referer" to "https://www.google.com/"
                )
            )?.let { html ->
                collected.addAll(parseGoogleImagesHtml(html))
            }

            if (collected.size < 3) {
                fetchText(
                    url = "https://www.google.com/search?q=$encodedQuery&tbm=isch&udm=2&hl=fr&safe=active",
                    extraHeaders = mapOf(
                        "Cookie" to "CONSENT=YES+cb.20210328-17-p0.fr+FX+475; SOCS=CAI",
                        "Referer" to "https://www.google.com/"
                    )
                )?.let { html ->
                    collected.addAll(parseGoogleImagesHtml(html))
                }
            }

            if (collected.size < 3) {
                fetchText(
                    url = "https://www.bing.com/images/search?q=$encodedQuery&form=HDRSC2&first=1",
                    extraHeaders = mapOf("Referer" to "https://www.bing.com/")
                )?.let { html ->
                    collected.addAll(parseBingImagesHtml(html))
                }
            }

            if (collected.size < 3) {
                fetchDuckDuckGoImages(encodedQuery).forEach { collected += it }
            }
        }

        return collected
            .filterNot { failedUrls.contains(it) }
            .take(MAX_CANDIDATES)
    }

    private fun fetchWikipediaLogos(queryBase: String, cleanName: String): List<String> {
        val queries = linkedSetOf(
            "$cleanName TV channel",
            queryBase
        )
        val hosts = listOf("en.wikipedia.org", "fr.wikipedia.org")
        val results = LinkedHashSet<String>()

        for (q in queries) {
            if (results.size >= 3) break
            val encoded = URLEncoder.encode(q, "UTF-8")
            for (host in hosts) {
                val url = "https://$host/w/api.php?action=query&generator=search" +
                    "&gsrsearch=$encoded&gsrlimit=4&prop=pageimages&piprop=thumbnail&pithumbsize=320&format=json"
                fetchText(
                    url = url,
                    accept = "application/json",
                    userAgent = WIKIMEDIA_USER_AGENT
                )?.let { json ->
                    parseWikipediaPageImagesJson(json).forEach { results += it }
                }
                if (results.size >= 3) break
            }
        }
        return results.toList()
    }

    internal fun parseWikipediaPageImagesJson(json: String): List<String> {
        if (json.isBlank()) return emptyList()
        return runCatching {
            val root = jsonParser.parseToJsonElement(json).jsonObject
            val pages = root["query"]?.jsonObject?.get("pages")?.jsonObject ?: return@runCatching emptyList()
            val urls = LinkedHashSet<String>()
            for ((_, pageElem) in pages) {
                val thumb = pageElem.jsonObject["thumbnail"]
                    ?.jsonObject
                    ?.get("source")
                    ?.jsonPrimitive
                    ?.contentOrNull
                    ?.let(::normalizeLogoUrl)
                if (thumb != null && isUsableLogoUrl(thumb)) {
                    urls += thumb
                }
            }
            urls.take(4).toList()
        }.getOrDefault(emptyList())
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

    private suspend fun lookupIptvOrgLogos(channelName: String, tvgId: String?): List<String> {
        val index = getOrLoadIptvOrgIndex() ?: return emptyList()

        val directId = tvgId?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }
        if (directId != null) {
            index.byExactId[directId]?.takeIf { it.isNotEmpty() }?.let { return it }
            val idSlug = compactSlug(directId.substringBefore('.'))
            if (idSlug.isNotEmpty()) {
                index.bySlug[idSlug]?.takeIf { it.isNotEmpty() }?.let { return it }
            }
        }

        val slug = compactSlug(channelName)
        if (slug.isEmpty()) return emptyList()

        index.bySlug[slug]?.takeIf { it.isNotEmpty() }?.let { return it }
        SLUG_ALIASES[slug]?.let { alias ->
            index.bySlug[alias]?.takeIf { it.isNotEmpty() }?.let { return it }
        }

        val stripped = slug
            .removeSuffix("arabic")
            .removeSuffix("tv")
            .trim()
        if (stripped.isNotEmpty()) {
            index.bySlug[stripped]?.takeIf { it.isNotEmpty() }?.let { return it }
            index.bySlug["${stripped}tv"]?.takeIf { it.isNotEmpty() }?.let { return it }
        }

        // Secondary exact name/alt_name lookup via iptv-org channels.json
        val resolvedChannelId = getOrLoadIptvOrgChannelNameMap()?.get(slug)
        if (resolvedChannelId != null) {
            index.byExactId[resolvedChannelId.lowercase()]?.takeIf { it.isNotEmpty() }?.let { return it }
        }

        return index.bySlug.entries.firstOrNull { (k, _) ->
            k.length >= 4 && (slug.startsWith(k) || k.startsWith(slug))
        }?.value.orEmpty()
    }

    private suspend fun getOrLoadIptvOrgIndex(): IptvOrgLogoIndex? {
        iptvOrgIndex?.let {
            scheduleIndexRelease()
            return it
        }
        return iptvOrgMutex.withLock {
            iptvOrgIndex?.let {
                scheduleIndexRelease()
                return@withLock it
            }
            val parsed = fetchStream(
                url = "https://iptv-org.github.io/api/logos.json",
                accept = "application/json",
                userAgent = WIKIMEDIA_USER_AGENT
            ) { reader -> parseIptvOrgLogosIndex(reader) } ?: return@withLock null
            if (parsed.byExactId.isNotEmpty() || parsed.bySlug.isNotEmpty()) {
                iptvOrgIndex = parsed
                scheduleIndexRelease()
            }
            parsed
        }
    }

    private suspend fun getOrLoadIptvOrgChannelNameMap(): Map<String, String>? {
        iptvOrgChannelNameToId?.let {
            scheduleIndexRelease()
            return it
        }
        return iptvOrgChannelsMutex.withLock {
            iptvOrgChannelNameToId?.let {
                scheduleIndexRelease()
                return@withLock it
            }
            val parsed = fetchStream(
                url = "https://iptv-org.github.io/api/channels.json",
                accept = "application/json",
                userAgent = WIKIMEDIA_USER_AGENT
            ) { reader -> parseIptvOrgChannelsJson(reader) } ?: return@withLock null
            if (parsed.isNotEmpty()) {
                iptvOrgChannelNameToId = parsed
                scheduleIndexRelease()
            }
            parsed
        }
    }

    internal fun parseIptvOrgChannelsJson(json: String): Map<String, String> {
        if (json.isBlank()) return emptyMap()
        return StringReader(json).use { parseIptvOrgChannelsJson(it) }
    }

    private fun parseIptvOrgChannelsJson(input: Reader): Map<String, String> {
        return runCatching {
            val map = HashMap<String, String>(512)
            val parser = StreamingJsonReader(input)
            if (parser.skipWhitespace() != '['.code) return@runCatching emptyMap()
            parser.consume()
            while (true) {
                when (parser.skipWhitespace()) {
                    ']'.code, -1 -> break
                    ','.code -> {
                        parser.consume()
                        continue
                    }
                    '{'.code -> {
                        parser.consume()
                        var id: String? = null
                        var name: String? = null
                        val altNames = mutableListOf<String>()
                        while (true) {
                            when (parser.skipWhitespace()) {
                                '}'.code, -1 -> {
                                    if (parser.peek() == '}'.code) parser.consume()
                                    break
                                }
                                ','.code -> {
                                    parser.consume()
                                    continue
                                }
                                '"'.code -> {
                                    val key = parser.readString()
                                    if (parser.skipWhitespace() == ':'.code) parser.consume()
                                    when (key) {
                                        "id" -> id = parser.readStringOrSkip()
                                        "name" -> name = parser.readStringOrSkip()
                                        "alt_names" -> parser.readStringArrayInto(altNames)
                                        else -> parser.skipValue()
                                    }
                                }
                                else -> parser.consume()
                            }
                        }
                        val validId = id?.trim()?.takeIf { it.isNotEmpty() } ?: continue
                        if (!name.isNullOrBlank()) {
                            val slug = compactSlug(name)
                            if (slug.isNotEmpty() && !map.containsKey(slug)) {
                                map[slug] = validId
                            }
                        }
                        for (altName in altNames) {
                            val altSlug = compactSlug(altName)
                            if (altSlug.isNotEmpty() && !map.containsKey(altSlug)) {
                                map[altSlug] = validId
                            }
                        }
                    }
                    else -> parser.skipValue()
                }
            }
            map
        }.getOrDefault(emptyMap())
    }

    internal fun parseIptvOrgLogosIndex(json: String): IptvOrgLogoIndex {
        if (json.isBlank()) return IptvOrgLogoIndex(emptyMap(), emptyMap())
        return StringReader(json).use { parseIptvOrgLogosIndex(it) }
    }

    private fun parseIptvOrgLogosIndex(input: Reader): IptvOrgLogoIndex {
        return runCatching {
            val rawById = HashMap<String, MutableList<ScoredLogoUrl>>(512)
            val rawBySlug = HashMap<String, MutableList<ScoredLogoUrl>>(512)
            val parser = StreamingJsonReader(input)
            if (parser.skipWhitespace() != '['.code) return@runCatching IptvOrgLogoIndex(emptyMap(), emptyMap())
            parser.consume()
            while (true) {
                when (parser.skipWhitespace()) {
                    ']'.code, -1 -> break
                    ','.code -> {
                        parser.consume()
                        continue
                    }
                    '{'.code -> {
                        parser.consume()
                        var channelId = ""
                        var rawUrl: String? = null
                        var format = ""
                        var inUse = true
                        while (true) {
                            when (parser.skipWhitespace()) {
                                '}'.code, -1 -> {
                                    if (parser.peek() == '}'.code) parser.consume()
                                    break
                                }
                                ','.code -> {
                                    parser.consume()
                                    continue
                                }
                                '"'.code -> {
                                    val key = parser.readString()
                                    if (parser.skipWhitespace() == ':'.code) parser.consume()
                                    when (key) {
                                        "channel" -> channelId = parser.readStringOrSkip().orEmpty().trim()
                                        "url" -> rawUrl = parser.readStringOrSkip()
                                        "format" -> format = parser.readStringOrSkip().orEmpty()
                                        "in_use" -> inUse = parser.readBooleanOrDefault(true)
                                        else -> parser.skipValue()
                                    }
                                }
                                else -> parser.consume()
                            }
                        }
                        if (channelId.isEmpty()) continue
                        val url = rawUrl?.let(::normalizeLogoUrl) ?: continue
                        if (!isUsableLogoUrl(url)) continue
                        val isSvg = format.equals("SVG", ignoreCase = true) ||
                            url.lowercase().substringBefore('?').endsWith(".svg")
                        val entry = ScoredLogoUrl(url = url, inUse = inUse, isSvg = isSvg)

                        val exactKey = channelId.lowercase()
                        rawById.getOrPut(exactKey) { ArrayList(2) }.add(entry)

                        val baseSlug = channelId.substringBefore('.').lowercase().filter { it.isLetterOrDigit() }
                        if (baseSlug.isNotEmpty()) {
                            rawBySlug.getOrPut(baseSlug) { ArrayList(2) }.add(entry)
                        }
                    }
                    else -> parser.skipValue()
                }
            }

            fun sortAndDistinct(items: List<ScoredLogoUrl>): List<String> {
                return items
                    .sortedWith(compareByDescending<ScoredLogoUrl> { it.inUse }.thenBy { it.isSvg })
                    .map { it.url }
                    .distinct()
                    .take(4)
            }

            val byExactId = rawById.mapValues { (_, list) -> sortAndDistinct(list) }
            val bySlug = rawBySlug.mapValues { (_, list) -> sortAndDistinct(list) }
            IptvOrgLogoIndex(byExactId = byExactId, bySlug = bySlug)
        }.getOrDefault(IptvOrgLogoIndex(emptyMap(), emptyMap()))
    }

    internal fun parseIptvOrgLogosJson(json: String): Map<String, String> {
        return parseIptvOrgLogosIndex(json).bySlug.mapNotNull { (k, urls) ->
            urls.firstOrNull()?.let { k to it }
        }.toMap()
    }

    private fun <T> fetchStream(
        url: String,
        accept: String = "application/json",
        userAgent: String = BROWSER_USER_AGENT,
        block: (Reader) -> T
    ): T? {
        return runCatching {
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", userAgent)
                .header("Accept", accept)
                .header("Accept-Language", "fr-FR,fr;q=0.9,en-US;q=0.8,en;q=0.7")
                .build()
            logoHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val reader = resp.body?.charStream()?.buffered(8192) ?: return@use null
                reader.use(block)
            }
        }.getOrNull()
    }

    /** Minimal zero-dependency streaming JSON reader so multi-MB API files never build a DOM tree in RAM. */
    private class StreamingJsonReader(input: Reader) {
        private val reader = if (input is BufferedReader) input else BufferedReader(input, 8192)
        private var pushed: Int = -2

        fun peek(): Int {
            if (pushed == -2) pushed = reader.read()
            return pushed
        }

        fun consume(): Int {
            val c = peek()
            pushed = -2
            return c
        }

        fun skipWhitespace(): Int {
            while (true) {
                val c = peek()
                if (c == -1 || c > 32) return c
                consume()
            }
        }

        fun readString(): String {
            if (skipWhitespace() != '"'.code) return ""
            consume()
            val sb = StringBuilder(32)
            while (true) {
                val c = consume()
                if (c == -1 || c == '"'.code) break
                if (c == '\\'.code) {
                    when (val esc = consume()) {
                        '"'.code, '\\'.code, '/'.code -> sb.append(esc.toChar())
                        'b'.code -> sb.append('\b')
                        'f'.code -> sb.append('\u000C')
                        'n'.code -> sb.append('\n')
                        'r'.code -> sb.append('\r')
                        't'.code -> sb.append('\t')
                        'u'.code -> {
                            var code = 0
                            var valid = true
                            for (i in 0 until 4) {
                                val h = consume()
                                val digit = when (h) {
                                    in '0'.code..'9'.code -> h - '0'.code
                                    in 'a'.code..'f'.code -> 10 + h - 'a'.code
                                    in 'A'.code..'F'.code -> 10 + h - 'A'.code
                                    else -> -1
                                }
                                if (digit < 0) {
                                    valid = false
                                    break
                                }
                                code = (code shl 4) or digit
                            }
                            if (valid) sb.append(code.toChar())
                        }
                        -1 -> break
                        else -> sb.append(esc.toChar())
                    }
                } else {
                    sb.append(c.toChar())
                }
            }
            return sb.toString()
        }

        fun readStringOrSkip(): String? {
            return if (skipWhitespace() == '"'.code) {
                readString()
            } else {
                skipValue()
                null
            }
        }

        fun readBooleanOrDefault(default: Boolean): Boolean {
            return when (skipWhitespace()) {
                't'.code -> {
                    skipLiteral()
                    true
                }
                'f'.code -> {
                    skipLiteral()
                    false
                }
                else -> {
                    skipValue()
                    default
                }
            }
        }

        fun readStringArrayInto(out: MutableList<String>) {
            if (skipWhitespace() != '['.code) {
                skipValue()
                return
            }
            consume()
            while (true) {
                when (skipWhitespace()) {
                    ']'.code, -1 -> {
                        if (peek() == ']'.code) consume()
                        break
                    }
                    ','.code -> consume()
                    '"'.code -> out.add(readString())
                    else -> skipValue()
                }
            }
        }

        fun skipValue() {
            when (skipWhitespace()) {
                -1 -> Unit
                '"'.code -> readString()
                '{'.code -> skipNested('{', '}')
                '['.code -> skipNested('[', ']')
                else -> skipLiteral()
            }
        }

        private fun skipNested(open: Char, close: Char) {
            consume()
            var depth = 1
            while (depth > 0) {
                val c = consume()
                if (c == -1) break
                when (c) {
                    '"'.code -> {
                        pushed = c
                        readString()
                    }
                    open.code -> depth++
                    close.code -> depth--
                }
            }
        }

        private fun skipLiteral() {
            while (true) {
                val c = peek()
                if (c == -1 || c <= 32 || c == ','.code || c == '}'.code || c == ']'.code) break
                consume()
            }
        }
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

            logoHttpClient.newCall(builder.build()).execute().use { resp ->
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

        val ordered = LinkedHashSet<String>()
        tbnUrls.take(4).forEach { ordered += it }
        directUrls.filter {
            it.contains(".png", ignoreCase = true) ||
                it.contains(".webp", ignoreCase = true)
        }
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
