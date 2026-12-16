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
import java.net.URLEncoder
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap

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
    private val lookupSemaphore = Semaphore(permits = 4)
    private val iptvOrgMutex = Mutex()
    private val iptvOrgChannelsMutex = Mutex()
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

    private val SLUG_ALIASES = mapOf(
        "aljazeeraarabic" to "aljazeera",
        "aljazeeramubashir" to "aljazeeramubasher",
        "medi1tvarabic" to "medi1tv",
        "makkahtv" to "makkah",
        "mbcmisr" to "mbcmasr",
        "mbcegypt" to "mbcmasr"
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
        return channelName
            .lowercase()
            .replace("+", " plus ")
            .replace("&", " and ")
            .replace(Regex("""\[[^\]]*]|\([^)]*\)"""), " ")
            .replace(Regex("""\b(hd|fhd|uhd|4k|sd|hevc|vip|live|ar|fr)\b"""), " ")
            .replace(Regex("""[^\p{L}\p{N}]+"""), " ")
            .trim()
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
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val saved = prefs.getString(PREF_KEY_PREFIX + key, null)?.let(::normalizeLogoUrl)
        if (saved != null && !failedUrls.contains(saved)) {
            memoryCache[key] = saved
            return saved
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
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(PREF_KEY_PREFIX + key, normalized)
            .apply()
    }

    fun markFailed(
        context: Context,
        channelName: String?,
        url: String?,
        tvgId: String? = null
    ) {
        val normalized = normalizeLogoUrl(url) ?: return
        failedUrls.add(normalized)
        val key = cacheKey(channelName, tvgId) ?: return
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
        if (collected.size < 2) {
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

            if (collected.size < 2) {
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

            if (collected.size < 2) {
                fetchText(
                    url = "https://www.bing.com/images/search?q=$encodedQuery&form=HDRSC2&first=1",
                    extraHeaders = mapOf("Referer" to "https://www.bing.com/")
                )?.let { html ->
                    collected.addAll(parseBingImagesHtml(html))
                }
            }

            if (collected.size < 2) {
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
        iptvOrgIndex?.let { return it }
        return iptvOrgMutex.withLock {
            iptvOrgIndex?.let { return@withLock it }
            val json = fetchText(
                url = "https://iptv-org.github.io/api/logos.json",
                accept = "application/json",
                userAgent = WIKIMEDIA_USER_AGENT
            ) ?: return@withLock null
            val parsed = parseIptvOrgLogosIndex(json)
            if (parsed.byExactId.isNotEmpty() || parsed.bySlug.isNotEmpty()) {
                iptvOrgIndex = parsed
            }
            parsed
        }
    }

    private suspend fun getOrLoadIptvOrgChannelNameMap(): Map<String, String>? {
        iptvOrgChannelNameToId?.let { return it }
        return iptvOrgChannelsMutex.withLock {
            iptvOrgChannelNameToId?.let { return@withLock it }
            val json = fetchText(
                url = "https://iptv-org.github.io/api/channels.json",
                accept = "application/json",
                userAgent = WIKIMEDIA_USER_AGENT
            ) ?: return@withLock null
            val parsed = parseIptvOrgChannelsJson(json)
            if (parsed.isNotEmpty()) {
                iptvOrgChannelNameToId = parsed
            }
            parsed
        }
    }

    internal fun parseIptvOrgChannelsJson(json: String): Map<String, String> {
        if (json.isBlank()) return emptyMap()
        return runCatching {
            val arr = jsonParser.parseToJsonElement(json).jsonArray
            val map = HashMap<String, String>(arr.size.coerceAtLeast(16))
            for (elem in arr) {
                val obj = elem.jsonObject
                val id = obj["id"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() } ?: continue
                val name = obj["name"]?.jsonPrimitive?.contentOrNull
                if (!name.isNullOrBlank()) {
                    val slug = compactSlug(name)
                    if (slug.isNotEmpty() && !map.containsKey(slug)) {
                        map[slug] = id
                    }
                }
                obj["alt_names"]?.jsonArray?.forEach { altElem ->
                    val altName = altElem.jsonPrimitive.contentOrNull
                    if (!altName.isNullOrBlank()) {
                        val altSlug = compactSlug(altName)
                        if (altSlug.isNotEmpty() && !map.containsKey(altSlug)) {
                            map[altSlug] = id
                        }
                    }
                }
            }
            map
        }.getOrDefault(emptyMap())
    }

    internal fun parseIptvOrgLogosIndex(json: String): IptvOrgLogoIndex {
        if (json.isBlank()) return IptvOrgLogoIndex(emptyMap(), emptyMap())
        return runCatching {
            val arr = jsonParser.parseToJsonElement(json).jsonArray
            val rawById = HashMap<String, MutableList<ScoredLogoUrl>>(arr.size.coerceAtLeast(16))
            val rawBySlug = HashMap<String, MutableList<ScoredLogoUrl>>(arr.size.coerceAtLeast(16))

            for (elem in arr) {
                val obj = elem.jsonObject
                val channelId = obj["channel"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                if (channelId.isEmpty()) continue
                val url = obj["url"]?.jsonPrimitive?.contentOrNull?.let(::normalizeLogoUrl) ?: continue
                if (!isUsableLogoUrl(url)) continue

                val format = obj["format"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val inUse = obj["in_use"]?.jsonPrimitive?.booleanOrNull ?: true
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
