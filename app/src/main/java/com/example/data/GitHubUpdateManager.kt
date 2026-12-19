package com.example.data

import android.app.Activity
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.core.content.IntentCompat
import com.example.BuildConfig
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import okhttp3.Request
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.net.URLDecoder
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

data class GitHubReleaseInfo(
    val tagName: String,
    val versionName: String,
    val releaseName: String,
    val notes: String,
    val apkUrl: String,
    val apkName: String,
    val apkSizeBytes: Long,
    val releasePageUrl: String = "",
    val versionCode: Int? = null,
    val sha256: String? = null
)

sealed interface UpdateUiState {
    data object Idle : UpdateUiState
    data object Checking : UpdateUiState
    data class UpToDate(val currentVersion: String, val latestVersion: String) : UpdateUiState
    data class Available(val release: GitHubReleaseInfo, val currentVersion: String) : UpdateUiState
    data class Downloading(
        val release: GitHubReleaseInfo,
        val progress: Float,
        val downloadedMb: Float,
        val totalMb: Float
    ) : UpdateUiState
    data class ReadyToInstall(val release: GitHubReleaseInfo, val apkFile: File) : UpdateUiState
    data class NeedsInstallPermission(val release: GitHubReleaseInfo, val apkFile: File) : UpdateUiState
    data class Error(
        val message: String,
        val title: String = "Mise à jour impossible",
        val hint: String = "",
        val technicalDetail: String? = null
    ) : UpdateUiState
}

data class UpdateErrorInfo(
    val title: String,
    val message: String,
    val hint: String,
    val technicalDetail: String? = null
)

class UpdateException(val info: UpdateErrorInfo) : IOException(info.message)

enum class InstallLaunchStatus {
    LAUNCHED,
    NEEDS_PERMISSION,
    FAILED
}

data class InstallLaunchResult(
    val status: InstallLaunchStatus,
    val errorMessage: String? = null
)

object GitHubUpdateManager {

    const val DEFAULT_GITHUB_REPO = "you553ph553/LiveIPTV"

    private val NON_DIGIT_SPLIT = Regex("[^0-9]+")
    private val jsonParser = Json { ignoreUnknownKeys = true }
    private val installSeq = AtomicInteger(100)

    @Volatile
    private var activeInstallReceiver: BroadcastReceiver? = null

    @Volatile
    private var activeReceiverAppContext: Context? = null

    private const val WEB_USER_AGENT =
        "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36"

    fun findActivity(context: Context): Activity? {
        var current: Context? = context
        while (current is ContextWrapper) {
            if (current is Activity) return current
            current = current.baseContext
        }
        return null
    }

    fun normalizeRepoSlug(raw: String): String {
        val trimmed = raw.trim()
            .trimEnd('/')
            .removeSuffix(".git")
            .trimEnd('/')
        if (trimmed.isEmpty()) return ""
        val afterApi = trimmed.substringAfter("api.github.com/repos/", trimmed)
        val afterGithub = afterApi.substringAfter("github.com/", afterApi)
        val parts = afterGithub.split('/').filter { it.isNotBlank() }
        if (parts.size < 2) return ""
        val slug = "${parts[0]}/${parts[1]}"
        return if (slug.equals(DEFAULT_GITHUB_REPO, ignoreCase = true)) {
            DEFAULT_GITHUB_REPO
        } else {
            slug
        }
    }

    private val VERSION_CODE_REGEX = Regex("""(?i)\bversion[_ -]?code\s*[:=]\s*(\d+)""")
    private val SHA256_REGEX = Regex("""(?i)\bsha-?256\s*[:=]\s*([0-9a-f]{64})\b""")
    private val ALLOWED_GITHUB_HOSTS = setOf(
        "github.com",
        "objects.githubusercontent.com",
        "release-assets.githubusercontent.com"
    )

    fun extractVersionCode(notes: String?): Int? {
        if (notes.isNullOrBlank()) return null
        return VERSION_CODE_REGEX.find(notes)?.groupValues?.getOrNull(1)?.toIntOrNull()
    }

    fun extractSha256(digestField: String?, notes: String?): String? {
        val fromDigest = digestField
            ?.trim()
            ?.removePrefix("sha256:")
            ?.removePrefix("SHA256:")
            ?.lowercase(Locale.US)
            ?.takeIf { it.matches(Regex("^[0-9a-f]{64}$")) }
        if (fromDigest != null) return fromDigest
        if (notes.isNullOrBlank()) return null
        return SHA256_REGEX.find(notes)?.groupValues?.getOrNull(1)?.lowercase(Locale.US)
    }

    fun isRemoteUpdateAvailable(
        release: GitHubReleaseInfo,
        currentVersionName: String,
        currentVersionCode: Int
    ): Boolean {
        val remoteCode = release.versionCode
        if (remoteCode != null && remoteCode > 0 && currentVersionCode > 0) {
            if (remoteCode > currentVersionCode) return true
            if (remoteCode < currentVersionCode) return false
        }
        return isRemoteVersionNewer(release.versionName, currentVersionName)
    }

    fun isRemoteVersionNewer(remoteTagOrVersion: String, currentVersion: String): Boolean {
        val remoteParts = parseVersionParts(remoteTagOrVersion)
        val currentParts = parseVersionParts(currentVersion)
        if (remoteParts.isEmpty()) return false
        return compareVersionParts(remoteParts, currentParts) > 0
    }

    private fun compareVersionParts(a: List<Int>, b: List<Int>): Int {
        val maxLen = maxOf(a.size, b.size)
        for (i in 0 until maxLen) {
            val av = a.getOrElse(i) { 0 }
            val bv = b.getOrElse(i) { 0 }
            if (av != bv) return av.compareTo(bv)
        }
        return 0
    }

    private fun parseVersionParts(raw: String): List<Int> {
        val cleaned = raw.trim().removePrefix("v").removePrefix("V")
        return cleaned.split(NON_DIGIT_SPLIT)
            .mapNotNull { it.toIntOrNull() }
    }

    suspend fun fetchLatestRelease(repoInput: String): Result<GitHubReleaseInfo> =
        withContext(Dispatchers.IO) {
            runCatching {
                val repoSlug = normalizeRepoSlug(repoInput)
                require(repoSlug.isNotEmpty()) {
                    "Configurez d'abord votre dépôt GitHub (ex: you553ph553/LiveIPTV)."
                }

                var lastApiStatus = 0
                val apiResult = fetchLatestReleaseFromApi(repoSlug) { code -> lastApiStatus = code }
                if (apiResult != null) {
                    return@runCatching apiResult
                }

                val webResult = runCatching { fetchLatestReleaseFromWeb(repoSlug) }.getOrNull()
                if (webResult != null) {
                    return@runCatching webResult
                }

                val atomResult = runCatching { fetchLatestReleaseFromAtom(repoSlug) }.getOrNull()
                if (atomResult != null) {
                    return@runCatching atomResult
                }

                val errorInfo = when (lastApiStatus) {
                    404 -> UpdateErrorInfo(
                        title = "Release introuvable",
                        message = "Aucune version avec fichier APK n'a été trouvée sur le dépôt $repoSlug.",
                        hint = "Vérifiez que le dépôt est public dans Réglages → Dépôt GitHub, ou réessayez plus tard.",
                        technicalDetail = "HTTP 404"
                    )
                    403 -> UpdateErrorInfo(
                        title = "Service temporairement saturé",
                        message = "GitHub limite momentanément les requêtes depuis cette connexion.",
                        hint = "Patientez quelques minutes avant de réessayer, ou ouvrez la page GitHub.",
                        technicalDetail = "HTTP 403 (Rate Limit)"
                    )
                    0 -> UpdateErrorInfo(
                        title = "Connexion impossible",
                        message = "Impossible de joindre GitHub pour vérifier les mises à jour.",
                        hint = "Vérifiez que votre TV est bien connectée au Wi-Fi ou au câble Ethernet, puis réessayez."
                    )
                    else -> UpdateErrorInfo(
                        title = "Vérification impossible",
                        message = "GitHub n'a renvoyé aucune mise à jour exploitable pour le moment.",
                        hint = "Réessayez dans un instant ou consultez directement la page Releases sur GitHub.",
                        technicalDetail = "HTTP $lastApiStatus"
                    )
                }
                throw UpdateException(errorInfo)
            }
        }

    private fun fetchLatestReleaseFromApi(
        repoSlug: String,
        onStatusCode: (Int) -> Unit = {}
    ): GitHubReleaseInfo? {
        val latestResp = fetchTextWithStatus(
            url = "https://api.github.com/repos/$repoSlug/releases/latest",
            accept = "application/vnd.github+json",
            extraHeaders = mapOf("X-GitHub-Api-Version" to "2022-11-28")
        )
        if (latestResp != null) {
            onStatusCode(latestResp.first)
            val latestJson = latestResp.second
            if (!latestJson.isNullOrBlank()) {
                val parsed = runCatching {
                    val obj = jsonParser.parseToJsonElement(latestJson).jsonObject
                    parseSingleReleaseApiObject(obj, repoSlug)
                }.getOrNull()
                if (parsed != null) return parsed
            }
            if (latestResp.first == 403) {
                return null
            }
        }

        val listResp = fetchTextWithStatus(
            url = "https://api.github.com/repos/$repoSlug/releases?per_page=20",
            accept = "application/vnd.github+json",
            extraHeaders = mapOf("X-GitHub-Api-Version" to "2022-11-28")
        ) ?: return null
        onStatusCode(listResp.first)
        val listJson = listResp.second ?: return null

        val parsedList = parseReleasesApiJson(listJson, repoSlug)
        return parsedList.maxWithOrNull { a, b ->
            val codeA = a.versionCode
            val codeB = b.versionCode
            if (codeA != null && codeB != null && codeA != codeB) {
                codeA.compareTo(codeB)
            } else {
                compareVersionParts(parseVersionParts(a.tagName), parseVersionParts(b.tagName))
            }
        }
    }

    internal fun parseReleasesApiJson(rawJson: String, repoSlug: String = DEFAULT_GITHUB_REPO): List<GitHubReleaseInfo> {
        return runCatching {
            val arr: JsonArray = jsonParser.parseToJsonElement(rawJson).jsonArray
            arr.mapNotNull { elem ->
                val obj = elem.jsonObject
                if (obj["draft"]?.jsonPrimitive?.booleanOrNull == true) return@mapNotNull null
                parseSingleReleaseApiObject(obj, repoSlug)
            }
        }.getOrDefault(emptyList())
    }

    private fun parseSingleReleaseApiObject(releaseObj: JsonObject, repoSlug: String): GitHubReleaseInfo? {
        val tagName = releaseObj["tag_name"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
            ?: releaseObj["name"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
            ?: return null
        val cleanVersion = tagName.trim().removePrefix("v").removePrefix("V")
        val releaseName = releaseObj["name"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: tagName
        val notes = releaseObj["body"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        val remoteVersionCode = extractVersionCode(notes)
        val htmlUrl = releaseObj["html_url"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
            ?: "https://github.com/$repoSlug/releases/tag/$tagName"

        val assets = releaseObj["assets"]?.jsonArray ?: return null
        val apkAssets = assets.mapNotNull { elem ->
            val asset = elem.jsonObject
            val name = asset["name"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val url = asset["browser_download_url"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val digest = asset["digest"]?.jsonPrimitive?.contentOrNull
            if (name.endsWith(".apk", ignoreCase = true) && url.isNotBlank()) {
                GitHubReleaseInfo(
                    tagName = tagName,
                    versionName = cleanVersion,
                    releaseName = releaseName,
                    notes = notes,
                    apkUrl = ensureHttpsGithubUrl(url),
                    apkName = name,
                    apkSizeBytes = asset["size"]?.jsonPrimitive?.longOrNull ?: 0L,
                    releasePageUrl = ensureHttpsGithubUrl(htmlUrl),
                    versionCode = remoteVersionCode,
                    sha256 = extractSha256(digest, notes)
                )
            } else {
                null
            }
        }
        return apkAssets.firstOrNull {
            it.apkName.contains("LiveIPTV", ignoreCase = true) ||
                it.apkName.contains("universal", ignoreCase = true)
        } ?: apkAssets.firstOrNull()
    }

    private fun fetchLatestReleaseFromWeb(repoSlug: String): GitHubReleaseInfo? {
        val latestUrl = "https://github.com/$repoSlug/releases/latest"
        val latestResp = fetchFinalUrlAndBody(latestUrl)
        if (latestResp != null) {
            val (finalUrl, html) = latestResp
            val tagFromRedirect = finalUrl
                .substringAfter("/releases/tag/", "")
                .substringBefore('?')
                .substringBefore('#')
                .trim()
                .let { if (it.isNotEmpty()) runCatching { URLDecoder.decode(it, "UTF-8") }.getOrDefault(it) else "" }

            val candidateTag = tagFromRedirect.ifBlank {
                extractTagsFromReleasesHtml(html, repoSlug).firstOrNull().orEmpty()
            }

            if (candidateTag.isNotBlank()) {
                fetchExpandedAssetsForTag(repoSlug, candidateTag)?.let { return it }
                parseReleasesPageHtml(html, repoSlug)?.let { return it }
                probeDirectConventionApk(repoSlug, candidateTag)?.let { return it }
            }
        }

        val releasesHtml = fetchText(
            url = "https://github.com/$repoSlug/releases",
            accept = "text/html,application/xhtml+xml,*/*;q=0.8",
            userAgent = WEB_USER_AGENT
        ) ?: return null

        parseReleasesPageHtml(releasesHtml, repoSlug)?.let { return it }

        // Modern GitHub /releases lazy-loads assets via <include-fragment src=".../releases/expanded_assets/<tag>">
        val candidateTags = extractTagsFromReleasesHtml(releasesHtml, repoSlug)
            .sortedWith { a, b ->
                compareVersionParts(parseVersionParts(b), parseVersionParts(a))
            }
            .take(8)

        for (tag in candidateTags) {
            fetchExpandedAssetsForTag(repoSlug, tag)?.let { return it }
            probeDirectConventionApk(repoSlug, tag)?.let { return it }
        }
        return null
    }

    private fun fetchLatestReleaseFromAtom(repoSlug: String): GitHubReleaseInfo? {
        val atomXml = fetchText(
            url = "https://github.com/$repoSlug/releases.atom",
            accept = "application/atom+xml,application/xml,text/xml;q=0.9,*/*;q=0.8",
            userAgent = WEB_USER_AGENT
        ) ?: return null
        val candidateTags = extractTagsFromAtomXml(atomXml, repoSlug)
            .sortedWith { a, b ->
                compareVersionParts(parseVersionParts(b), parseVersionParts(a))
            }
            .take(8)
        for (tag in candidateTags) {
            fetchExpandedAssetsForTag(repoSlug, tag)?.let { return it }
            probeDirectConventionApk(repoSlug, tag)?.let { return it }
        }
        return null
    }

    internal fun extractTagsFromAtomXml(xml: String, repoSlug: String): List<String> {
        val escaped = Regex.escape("/$repoSlug/releases/tag/")
        val regex = Regex(escaped + """([^"'?#/\\<]+)""", RegexOption.IGNORE_CASE)
        return regex.findAll(xml)
            .mapNotNull { m ->
                val raw = m.groupValues.getOrNull(1)?.trim().orEmpty()
                if (raw.isEmpty() || raw.equals("latest", ignoreCase = true)) {
                    null
                } else {
                    runCatching { URLDecoder.decode(raw, "UTF-8") }.getOrDefault(raw)
                }
            }
            .distinct()
            .toList()
    }

    internal fun parseContentRangeTotalSize(contentRange: String?): Long {
        if (contentRange.isNullOrBlank()) return 0L
        val totalPart = contentRange.substringAfter('/', "").trim()
        return if (totalPart == "*") 0L else totalPart.toLongOrNull() ?: 0L
    }

    private fun probeDirectConventionApk(repoSlug: String, tag: String): GitHubReleaseInfo? {
        val encodedTag = runCatching { java.net.URLEncoder.encode(tag, "UTF-8") }.getOrDefault(tag)
        val cleanVersion = tag.trim().removePrefix("v").removePrefix("V")
        val candidateNames = listOf(
            "LiveIPTV-$tag.apk",
            "LiveIPTV-$cleanVersion.apk",
            "app-debug.apk",
            "app-release.apk"
        ).distinct()

        for (apkName in candidateNames) {
            val apkUrl = "https://github.com/$repoSlug/releases/download/$encodedTag/$apkName"
            // Use Range-GET instead of HEAD because signed GitHub/Azure blob URLs may reject HEAD.
            val rangeReq = Request.Builder()
                .url(apkUrl)
                .get()
                .header("Range", "bytes=0-0")
                .header("User-Agent", WEB_USER_AGENT)
                .build()
            val found = runCatching {
                NetworkClient.okHttp.newCall(rangeReq).execute().use { resp ->
                    if (!resp.isSuccessful) return@use null
                    val contentType = resp.header("Content-Type").orEmpty().lowercase()
                    if (contentType.contains("text/html")) return@use null
                    val rangeSize = parseContentRangeTotalSize(resp.header("Content-Range"))
                    val sizeBytes = if (rangeSize > 0L) {
                        rangeSize
                    } else {
                        resp.header("Content-Length")?.toLongOrNull() ?: 0L
                    }
                    GitHubReleaseInfo(
                        tagName = tag,
                        versionName = cleanVersion,
                        releaseName = "Live IPTV $tag",
                        notes = "",
                        apkUrl = apkUrl,
                        apkName = apkName,
                        apkSizeBytes = sizeBytes,
                        releasePageUrl = "https://github.com/$repoSlug/releases/tag/$encodedTag"
                    )
                }
            }.getOrNull()
            if (found != null) return found
        }
        return null
    }

    private fun fetchExpandedAssetsForTag(repoSlug: String, tag: String): GitHubReleaseInfo? {
        val expandedHtml = fetchText(
            url = "https://github.com/$repoSlug/releases/expanded_assets/$tag",
            accept = "text/html, text/fragment+html, */*;q=0.8",
            userAgent = WEB_USER_AGENT,
            extraHeaders = mapOf(
                "X-Requested-With" to "XMLHttpRequest",
                "Referer" to "https://github.com/$repoSlug/releases/tag/$tag"
            )
        ) ?: return null
        return parseExpandedAssetsHtml(expandedHtml, repoSlug, tag)
    }

    internal fun extractTagsFromReleasesHtml(html: String, repoSlug: String): List<String> {
        val escaped = Regex.escape("/$repoSlug/releases/")
        val regex = Regex(
            escaped + """(?:expanded_assets|tag)/([^"'?#/\\]+)""" ,
            RegexOption.IGNORE_CASE
        )
        return regex.findAll(html)
            .mapNotNull { m ->
                val raw = m.groupValues.getOrNull(1)?.trim().orEmpty()
                if (raw.isEmpty() || raw.equals("latest", ignoreCase = true)) {
                    null
                } else {
                    runCatching { URLDecoder.decode(raw, "UTF-8") }.getOrDefault(raw)
                }
            }
            .distinct()
            .toList()
    }

    internal fun parseExpandedAssetsHtml(
        html: String,
        repoSlug: String,
        fallbackTag: String
    ): GitHubReleaseInfo? {
        val downloadRegex = Regex(
            """(/""" + Regex.escape(repoSlug) + """/releases/download/([^/"'\\]+)/([^"'?\\]+\.apk))""",
            RegexOption.IGNORE_CASE
        )
        val match = downloadRegex.find(html) ?: return null
        val matchedPath = match.groupValues[1]
        val rawTag = match.groupValues[2].ifBlank { fallbackTag }
        val tag = runCatching { URLDecoder.decode(rawTag, "UTF-8") }.getOrDefault(rawTag)
        val apkName = match.groupValues[3]
        val apkUrl = "https://github.com$matchedPath"
        return GitHubReleaseInfo(
            tagName = tag,
            versionName = tag.trim().removePrefix("v").removePrefix("V"),
            releaseName = "Live IPTV $tag",
            notes = "",
            apkUrl = apkUrl,
            apkName = apkName,
            apkSizeBytes = 0L,
            releasePageUrl = "https://github.com/$repoSlug/releases/tag/$tag"
        )
    }

    internal fun parseReleasesPageHtml(html: String, repoSlug: String): GitHubReleaseInfo? {
        val downloadRegex = Regex(
            """(/""" + Regex.escape(repoSlug) + """/releases/download/([^/"'\\]+)/([^"'?\\]+\.apk))""",
            RegexOption.IGNORE_CASE
        )
        val found = downloadRegex.findAll(html).map { match ->
            val matchedPath = match.groupValues[1]
            val rawTag = match.groupValues[2]
            val tag = runCatching { URLDecoder.decode(rawTag, "UTF-8") }.getOrDefault(rawTag)
            val apkName = match.groupValues[3]
            GitHubReleaseInfo(
                tagName = tag,
                versionName = tag.trim().removePrefix("v").removePrefix("V"),
                releaseName = "Live IPTV $tag",
                notes = "",
                apkUrl = "https://github.com$matchedPath",
                apkName = apkName,
                apkSizeBytes = 0L,
                releasePageUrl = "https://github.com/$repoSlug/releases/tag/$tag"
            )
        }.toList()

        return found.maxWithOrNull { a, b ->
            compareVersionParts(parseVersionParts(a.tagName), parseVersionParts(b.tagName))
        }
    }

    private fun ensureHttpsGithubUrl(url: String): String {
        val trimmed = url.trim()
        return if (trimmed.startsWith("http://github.com/", ignoreCase = true) ||
            trimmed.startsWith("http://objects.githubusercontent.com/", ignoreCase = true)
        ) {
            "https://" + trimmed.removePrefix("http://")
        } else {
            trimmed
        }
    }

    private fun fetchText(
        url: String,
        accept: String,
        userAgent: String = "LiveIPTV/${BuildConfig.VERSION_NAME}",
        extraHeaders: Map<String, String> = emptyMap()
    ): String? {
        val result = fetchTextWithStatus(url, accept, userAgent, extraHeaders) ?: return null
        return if (result.first in 200..299) result.second else null
    }

    private fun fetchTextWithStatus(
        url: String,
        accept: String,
        userAgent: String = "LiveIPTV/${BuildConfig.VERSION_NAME}",
        extraHeaders: Map<String, String> = emptyMap()
    ): Pair<Int, String?>? {
        val builder = Request.Builder()
            .url(url)
            .header("Accept", accept)
            .header("User-Agent", userAgent)
        extraHeaders.forEach { (k, v) -> builder.header(k, v) }
        return runCatching {
            NetworkClient.okHttp.newCall(builder.build()).execute().use { resp ->
                val body = if (resp.isSuccessful) resp.body?.string() else null
                resp.code to body
            }
        }.getOrNull()
    }

    fun openUrlInBrowser(context: Context, url: String) {
        val safeUrl = url.trim().ifBlank { "https://github.com/$DEFAULT_GITHUB_REPO/releases" }
        val activity = findActivity(context)
        val launcherCtx = activity ?: context.applicationContext
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(safeUrl)).apply {
            if (activity == null) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { launcherCtx.startActivity(intent) }
    }

    private fun fetchFinalUrlAndBody(url: String): Pair<String, String>? {
        val request = Request.Builder()
            .url(url)
            .header("Accept", "text/html,application/xhtml+xml,*/*;q=0.8")
            .header("User-Agent", WEB_USER_AGENT)
            .build()
        return runCatching {
            NetworkClient.okHttp.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val finalUrl = resp.request.url.toString()
                val body = resp.body?.string().orEmpty()
                finalUrl to body
            }
        }.getOrNull()
    }

    internal fun isValidApkZipFile(file: File): Boolean {
        if (!file.exists() || file.length() < 100_000L) return false
        return runCatching {
            FileInputStream(file).use { input ->
                val header = ByteArray(4)
                if (input.read(header) < 4) return@use false
                header[0] == 0x50.toByte() &&
                    header[1] == 0x4B.toByte() &&
                    header[2] == 0x03.toByte() &&
                    header[3] == 0x04.toByte()
            }
        }.getOrDefault(false)
    }

    fun cleanupOldUpdates(context: Context) {
        val updatesDir = File(context.cacheDir, "updates")
        if (!updatesDir.exists()) return
        updatesDir.listFiles()?.forEach { oldFile ->
            runCatching { oldFile.delete() }
        }
    }

    internal fun isAllowedGithubDownloadUrl(rawUrl: String): Boolean {
        val uri = runCatching { java.net.URI(rawUrl.trim()) }.getOrNull() ?: return false
        if (!uri.scheme.equals("https", ignoreCase = true)) return false
        val host = uri.host?.lowercase(Locale.US) ?: return false
        return ALLOWED_GITHUB_HOSTS.contains(host) || host.endsWith(".githubusercontent.com")
    }

    internal fun computeFileSha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        FileInputStream(file).use { input ->
            val buffer = ByteArray(16 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    suspend fun downloadReleaseApk(
        context: Context,
        release: GitHubReleaseInfo,
        onProgress: (progress: Float, downloadedMb: Float, totalMb: Float) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val safeDownloadUrl = ensureHttpsGithubUrl(release.apkUrl)
            if (!isAllowedGithubDownloadUrl(safeDownloadUrl)) {
                throw UpdateException(
                    UpdateErrorInfo(
                        title = "Lien non sécurisé",
                        message = "Le lien de téléchargement ne provient pas d'une source GitHub HTTPS vérifiée.",
                        hint = "Vérifiez le dépôt configuré dans Réglages."
                    )
                )
            }

            val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
            cleanupOldUpdates(context)

            val safeName = release.apkName
                .replace(Regex("[^a-zA-Z0-9._-]"), "_")
                .trimStart('.')
                .ifBlank { "LiveIPTV-update.apk" }
            val targetFile = File(updatesDir, safeName)
            val baseCanonical = updatesDir.canonicalPath + File.separator
            if (!targetFile.canonicalPath.startsWith(baseCanonical)) {
                throw UpdateException(
                    UpdateErrorInfo(
                        title = "Fichier invalide",
                        message = "Le nom du fichier de mise à jour n'est pas valide.",
                        hint = "Ouvrez la page GitHub pour vérifier la release."
                    )
                )
            }

            val downloadClient = NetworkClient.okHttp.newBuilder()
                .readTimeout(90, TimeUnit.SECONDS)
                .build()

            val request = Request.Builder()
                .url(safeDownloadUrl)
                .header("User-Agent", WEB_USER_AGENT)
                .header("Accept", "application/vnd.android.package-archive,application/octet-stream,*/*")
                .build()

            val digest = if (!release.sha256.isNullOrBlank()) MessageDigest.getInstance("SHA-256") else null

            downloadClient.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) {
                    throw UpdateException(
                        UpdateErrorInfo(
                            title = "Téléchargement interrompu",
                            message = "Le serveur n'a pas pu fournir le fichier APK de la version ${release.tagName}.",
                            hint = "Vérifiez votre connexion Internet et réessayez dans un instant.",
                            technicalDetail = "HTTP ${resp.code}"
                        )
                    )
                }
                val contentType = resp.header("Content-Type").orEmpty().lowercase()
                if (contentType.contains("text/html")) {
                    throw UpdateException(
                        UpdateErrorInfo(
                            title = "Fichier APK introuvable",
                            message = "Le lien de téléchargement ne pointe pas vers un fichier d'installation valide.",
                            hint = "La release GitHub est peut-être encore en cours de publication. Réessayez plus tard."
                        )
                    )
                }
                val body = resp.body ?: throw UpdateException(
                    UpdateErrorInfo(
                        title = "Téléchargement vide",
                        message = "Aucune donnée n'a été reçue depuis GitHub.",
                        hint = "Vérifiez votre réseau et relancez la mise à jour."
                    )
                )
                val totalBytes = body.contentLength().takeIf { it > 0L } ?: release.apkSizeBytes
                val totalMb = totalBytes / (1024f * 1024f)

                body.byteStream().use { input ->
                    FileOutputStream(targetFile).use { output ->
                        val buffer = ByteArray(16 * 1024)
                        var copied = 0L
                        var lastEmit = 0L
                        while (true) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            output.write(buffer, 0, read)
                            digest?.update(buffer, 0, read)
                            copied += read
                            val now = System.currentTimeMillis()
                            if (now - lastEmit >= 120L) {
                                lastEmit = now
                                val progress = if (totalBytes > 0L) {
                                    (copied.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
                                } else {
                                    0f
                                }
                                onProgress(progress, copied / (1024f * 1024f), totalMb)
                            }
                        }
                        output.flush()
                        onProgress(1f, copied / (1024f * 1024f), totalMb)
                    }
                }
            }
            if (!isValidApkZipFile(targetFile)) {
                runCatching { targetFile.delete() }
                throw UpdateException(
                    UpdateErrorInfo(
                        title = "Téléchargement incomplet",
                        message = "Le fichier reçu est incomplet ou endommagé.",
                        hint = "Il a été supprimé automatiquement. Vérifiez votre connexion puis réessayez."
                    )
                )
            }
            val expectedHash = release.sha256?.lowercase(Locale.US)
            if (expectedHash != null && digest != null) {
                val actualHash = digest.digest().joinToString("") { "%02x".format(it) }
                if (actualHash != expectedHash) {
                    runCatching { targetFile.delete() }
                    throw UpdateException(
                        UpdateErrorInfo(
                            title = "Vérification de sécurité échouée",
                            message = "Le fichier téléchargé ne correspond pas à la signature SHA-256 attendue.",
                            hint = "Le fichier a été supprimé par sécurité. Relancez le téléchargement.",
                            technicalDetail = "SHA-256 mismatch"
                        )
                    )
                }
            }
            targetFile
        }
    }

    fun toFriendlyError(throwable: Throwable?, fallbackTitle: String = "Mise à jour impossible"): UpdateErrorInfo {
        if (throwable is UpdateException) return throwable.info
        val raw = throwable?.message.orEmpty()
        val lower = raw.lowercase(Locale.US)
        return when {
            throwable is java.net.UnknownHostException ||
                throwable is java.net.ConnectException ||
                throwable is java.net.NoRouteToHostException ||
                lower.contains("unable to resolve host") ||
                lower.contains("failed to connect") -> UpdateErrorInfo(
                title = "Connexion Internet requise",
                message = "Impossible de contacter GitHub depuis cet appareil.",
                hint = "Vérifiez votre Wi-Fi ou votre câble Ethernet, puis appuyez sur Réessayer.",
                technicalDetail = raw.take(120).takeIf { it.isNotBlank() }
            )
            throwable is java.net.SocketTimeoutException || lower.contains("timeout") -> UpdateErrorInfo(
                title = "Délai dépassé",
                message = "GitHub met trop de temps à répondre.",
                hint = "Votre connexion semble lente ou instable. Réessayez dans un instant.",
                technicalDetail = raw.take(120).takeIf { it.isNotBlank() }
            )
            lower.contains("enospc") || lower.contains("no space") || lower.contains("storage") -> UpdateErrorInfo(
                title = "Stockage insuffisant",
                message = "Il n'y a pas assez d'espace libre pour télécharger la mise à jour.",
                hint = "Libérez un peu d'espace (enregistrements ou applis inutiles), puis réessayez."
            )
            lower.contains("conflict") || lower.contains("incompatible") && lower.contains("signature") -> UpdateErrorInfo(
                title = "Signature différente",
                message = "La version installée a été signée avec une autre clé que cette mise à jour.",
                hint = "Désinstallez l'ancienne version une seule fois pour passer à la série officielle."
            )
            else -> UpdateErrorInfo(
                title = fallbackTitle,
                message = raw.takeIf { it.isNotBlank() && it.length < 180 && !it.contains("Exception") }
                    ?: "Une erreur inattendue s'est produite pendant la mise à jour.",
                hint = "Appuyez sur Réessayer ou consultez la page GitHub.",
                technicalDetail = raw.take(140).takeIf { it.isNotBlank() }
            )
        }
    }

    fun canInstallPackages(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.packageManager.canRequestPackageInstalls()
        } else {
            true
        }
    }

    fun openInstallPermissionSettings(context: Context) {
        val activity = findActivity(context)
        val launcherCtx = activity ?: context.applicationContext
        val packageUri = Uri.parse("package:${context.packageName}")

        val candidates = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                add(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, packageUri))
                add(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES))
            }
            add(Intent(Settings.ACTION_SECURITY_SETTINGS))
            add(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, packageUri))
        }

        for (intent in candidates) {
            if (activity == null) {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (runCatching { launcherCtx.startActivity(intent) }.isSuccess) {
                return
            }
        }
    }

    suspend fun launchApkInstaller(
        context: Context,
        apkFile: File,
        onPostConfirmOutcome: (errorMessage: String?) -> Unit = {}
    ): InstallLaunchResult {
        if (!isValidApkZipFile(apkFile)) {
            return InstallLaunchResult(
                status = InstallLaunchStatus.FAILED,
                errorMessage = "Fichier APK invalide ou corrompu."
            )
        }
        if (!canInstallPackages(context)) {
            return InstallLaunchResult(status = InstallLaunchStatus.NEEDS_PERMISSION)
        }

        val sessionResult = tryPackageInstallerSession(context, apkFile, onPostConfirmOutcome)
        if (sessionResult.status == InstallLaunchStatus.LAUNCHED) {
            return sessionResult
        }

        val intentResult = launchIntentApkInstaller(context, apkFile)
        if (intentResult.status == InstallLaunchStatus.LAUNCHED) {
            return intentResult
        }

        return InstallLaunchResult(
            status = InstallLaunchStatus.FAILED,
            errorMessage = sessionResult.errorMessage ?: intentResult.errorMessage
                ?: "Impossible d'ouvrir l'installateur Android."
        )
    }

    private suspend fun tryPackageInstallerSession(
        context: Context,
        apkFile: File,
        onPostConfirmOutcome: (errorMessage: String?) -> Unit
    ): InstallLaunchResult {
        val activity = findActivity(context)
        val appContext = context.applicationContext
        val installer = appContext.packageManager.packageInstaller
        val seq = installSeq.incrementAndGet()
        val statusAction = "${BuildConfig.APPLICATION_ID}.UPDATE_INSTALL_STATUS.$seq"
        val initialEvent = CompletableDeferred<Pair<Int, String?>>()

        unregisterActiveInstallReceiver()

        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context, intent: Intent) {
                val status = intent.getIntExtra(
                    PackageInstaller.EXTRA_STATUS,
                    PackageInstaller.STATUS_FAILURE
                )
                val statusMsg = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)

                when (status) {
                    PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                        val confirmIntent = IntentCompat.getParcelableExtra(
                            intent,
                            Intent.EXTRA_INTENT,
                            Intent::class.java
                        )
                        if (confirmIntent != null) {
                            val launched = if (activity != null && !activity.isFinishing && !activity.isDestroyed) {
                                runCatching { activity.startActivity(confirmIntent) }.isSuccess
                            } else {
                                confirmIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                runCatching { appContext.startActivity(confirmIntent) }.isSuccess
                            }
                            if (launched) {
                                initialEvent.complete(status to null)
                            } else {
                                initialEvent.complete(PackageInstaller.STATUS_FAILURE to "Ouverture de l'écran d'installation refusée.")
                                unregisterActiveInstallReceiver()
                            }
                        } else {
                            initialEvent.complete(PackageInstaller.STATUS_FAILURE to "Intent de confirmation manquant.")
                            unregisterActiveInstallReceiver()
                        }
                    }
                    PackageInstaller.STATUS_SUCCESS -> {
                        if (!initialEvent.isCompleted) {
                            initialEvent.complete(status to null)
                        } else {
                            onPostConfirmOutcome(null)
                        }
                        unregisterActiveInstallReceiver()
                    }
                    else -> {
                        val readable = formatPackageInstallerError(status, statusMsg)
                        if (!initialEvent.isCompleted) {
                            initialEvent.complete(status to readable)
                        } else {
                            onPostConfirmOutcome(readable)
                        }
                        unregisterActiveInstallReceiver()
                    }
                }
            }
        }

        val registered = runCatching {
            ContextCompat.registerReceiver(
                appContext,
                receiver,
                IntentFilter(statusAction),
                ContextCompat.RECEIVER_NOT_EXPORTED
            )
            activeInstallReceiver = receiver
            activeReceiverAppContext = appContext
        }
        if (registered.isFailure) {
            return InstallLaunchResult(InstallLaunchStatus.FAILED, registered.exceptionOrNull()?.message)
        }

        val sessionId = withContext(Dispatchers.IO) {
            runCatching {
                val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    params.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
                }
                val id = installer.createSession(params)
                installer.openSession(id).use { session ->
                    session.openWrite("liveiptv_update.apk", 0, apkFile.length()).use { out ->
                        FileInputStream(apkFile).use { input ->
                            val buf = ByteArray(32 * 1024)
                            while (true) {
                                val read = input.read(buf)
                                if (read <= 0) break
                                out.write(buf, 0, read)
                            }
                        }
                        session.fsync(out)
                    }
                    val callbackIntent = Intent(statusAction).setPackage(appContext.packageName)
                    val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
                    val pendingIntent = PendingIntent.getBroadcast(appContext, seq, callbackIntent, flags)
                    session.commit(pendingIntent.intentSender)
                }
                id
            }
        }

        if (sessionId.isFailure) {
            unregisterActiveInstallReceiver()
            return InstallLaunchResult(InstallLaunchStatus.FAILED, sessionId.exceptionOrNull()?.message)
        }

        val awaited = withTimeoutOrNull(6_000L) { initialEvent.await() }
        if (awaited == null) {
            unregisterActiveInstallReceiver()
            return InstallLaunchResult(InstallLaunchStatus.FAILED, "Délai dépassé lors de l'ouverture de l'installateur.")
        }

        return when (awaited.first) {
            PackageInstaller.STATUS_PENDING_USER_ACTION,
            PackageInstaller.STATUS_SUCCESS -> InstallLaunchResult(InstallLaunchStatus.LAUNCHED)
            else -> InstallLaunchResult(InstallLaunchStatus.FAILED, awaited.second)
        }
    }

    private fun unregisterActiveInstallReceiver() {
        val ctx = activeReceiverAppContext
        val rec = activeInstallReceiver
        activeInstallReceiver = null
        activeReceiverAppContext = null
        if (ctx != null && rec != null) {
            runCatching { ctx.unregisterReceiver(rec) }
        }
    }

    private fun formatPackageInstallerError(status: Int, rawMessage: String?): String {
        return when (status) {
            PackageInstaller.STATUS_FAILURE_CONFLICT ->
                "Signature différente : désinstallez l'ancienne version une seule fois puis réinstallez cette mise à jour."
            PackageInstaller.STATUS_FAILURE_INCOMPATIBLE ->
                "Cette mise à jour n'est pas compatible avec ce modèle d'appareil."
            PackageInstaller.STATUS_FAILURE_INVALID ->
                "Le fichier d'installation est invalide ou endommagé. Relancez le téléchargement."
            PackageInstaller.STATUS_FAILURE_STORAGE ->
                "Espace de stockage insuffisant. Libérez quelques mégaoctets puis réessayez."
            PackageInstaller.STATUS_FAILURE_ABORTED ->
                "Installation annulée avant la fin."
            else ->
                rawMessage?.takeIf { it.isNotBlank() } ?: "Impossible de finaliser l'installation (code $status)."
        }
    }

    private fun launchIntentApkInstaller(context: Context, apkFile: File): InstallLaunchResult {
        val activity = findActivity(context)
        val launcherCtx = activity ?: context.applicationContext
        val uri = runCatching {
            FileProvider.getUriForFile(
                launcherCtx,
                "${BuildConfig.APPLICATION_ID}.fileprovider",
                apkFile
            )
        }.getOrElse { err ->
            return InstallLaunchResult(InstallLaunchStatus.FAILED, err.message)
        }

        val viewIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            if (activity == null) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val viewResult = runCatching { launcherCtx.startActivity(viewIntent) }
        if (viewResult.isSuccess) {
            return InstallLaunchResult(InstallLaunchStatus.LAUNCHED)
        }

        @Suppress("DEPRECATION")
        val fallbackInstallIntent = Intent(Intent.ACTION_INSTALL_PACKAGE).apply {
            data = uri
            putExtra(Intent.EXTRA_NOT_UNKNOWN_SOURCE, true)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            if (activity == null) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val installResult = runCatching { launcherCtx.startActivity(fallbackInstallIntent) }
        return if (installResult.isSuccess) {
            InstallLaunchResult(InstallLaunchStatus.LAUNCHED)
        } else {
            InstallLaunchResult(
                status = InstallLaunchStatus.FAILED,
                errorMessage = installResult.exceptionOrNull()?.message
                    ?: viewResult.exceptionOrNull()?.message
            )
        }
    }
}
