package com.example.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.example.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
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
import java.io.FileOutputStream
import java.io.IOException
import java.net.URLDecoder
import java.util.concurrent.TimeUnit

data class GitHubReleaseInfo(
    val tagName: String,
    val versionName: String,
    val releaseName: String,
    val notes: String,
    val apkUrl: String,
    val apkName: String,
    val apkSizeBytes: Long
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
    data class Error(val message: String) : UpdateUiState
}

enum class InstallLaunchStatus {
    LAUNCHED,
    NEEDS_PERMISSION,
    FAILED
}

object GitHubUpdateManager {

    const val DEFAULT_GITHUB_REPO = "you553ph553/liveIPTV"

    private val NON_DIGIT_SPLIT = Regex("[^0-9]+")
    private val jsonParser = Json { ignoreUnknownKeys = true }

    private const val WEB_USER_AGENT =
        "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36"

    fun normalizeRepoSlug(raw: String): String {
        val trimmed = raw.trim()
            .trimEnd('/')
            .removeSuffix(".git")
            .trimEnd('/')
        if (trimmed.isEmpty()) return ""
        val afterApi = trimmed.substringAfter("api.github.com/repos/", trimmed)
        val afterGithub = afterApi.substringAfter("github.com/", afterApi)
        val parts = afterGithub.split('/').filter { it.isNotBlank() }
        return if (parts.size >= 2) "${parts[0]}/${parts[1]}" else ""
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
                    "Configurez d'abord votre dépôt GitHub (ex: you553ph553/liveIPTV)."
                }

                // 1. Try GitHub Releases REST API (newest release with an APK asset)
                val apiRelease = runCatching { fetchLatestReleaseFromApi(repoSlug) }.getOrNull()
                if (apiRelease != null) {
                    return@runCatching apiRelease
                }

                // 2. Fallback to GitHub Web Releases HTML (zero API rate limit, uses /releases/latest & /releases/download/...)
                fetchLatestReleaseFromWeb(repoSlug)
                    ?: throw IOException("Aucune release avec fichier APK trouvée sur $repoSlug.")
            }
        }

    private fun fetchLatestReleaseFromApi(repoSlug: String): GitHubReleaseInfo? {
        val listJson = fetchText(
            url = "https://api.github.com/repos/$repoSlug/releases?per_page=10",
            accept = "application/vnd.github+json"
        )
        if (!listJson.isNullOrBlank()) {
            val parsedList = parseReleasesApiJson(listJson)
            if (parsedList.isNotEmpty()) {
                return parsedList.maxWithOrNull { a, b ->
                    compareVersionParts(parseVersionParts(a.tagName), parseVersionParts(b.tagName))
                }
            }
        }

        val latestJson = fetchText(
            url = "https://api.github.com/repos/$repoSlug/releases/latest",
            accept = "application/vnd.github+json"
        ) ?: return null

        val obj = jsonParser.parseToJsonElement(latestJson).jsonObject
        return parseSingleReleaseApiObject(obj)
    }

    internal fun parseReleasesApiJson(rawJson: String): List<GitHubReleaseInfo> {
        return runCatching {
            val arr: JsonArray = jsonParser.parseToJsonElement(rawJson).jsonArray
            arr.mapNotNull { elem ->
                val obj = elem.jsonObject
                if (obj["draft"]?.jsonPrimitive?.booleanOrNull == true) return@mapNotNull null
                parseSingleReleaseApiObject(obj)
            }
        }.getOrDefault(emptyList())
    }

    private fun parseSingleReleaseApiObject(releaseObj: JsonObject): GitHubReleaseInfo? {
        val tagName = releaseObj["tag_name"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
            ?: releaseObj["name"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
            ?: return null
        val cleanVersion = tagName.trim().removePrefix("v").removePrefix("V")
        val releaseName = releaseObj["name"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: tagName
        val notes = releaseObj["body"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()

        val assets = releaseObj["assets"]?.jsonArray ?: return null
        for (assetElem in assets) {
            val asset = assetElem.jsonObject
            val name = asset["name"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val url = asset["browser_download_url"]?.jsonPrimitive?.contentOrNull.orEmpty()
            if (name.endsWith(".apk", ignoreCase = true) && url.isNotBlank()) {
                return GitHubReleaseInfo(
                    tagName = tagName,
                    versionName = cleanVersion,
                    releaseName = releaseName,
                    notes = notes,
                    apkUrl = ensureHttpsGithubUrl(url),
                    apkName = name,
                    apkSizeBytes = asset["size"]?.jsonPrimitive?.longOrNull ?: 0L
                )
            }
        }
        return null
    }

    private fun fetchLatestReleaseFromWeb(repoSlug: String): GitHubReleaseInfo? {
        // First hit /releases/latest and follow redirect to /releases/tag/<tag>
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
                extractTagFromHtml(html, repoSlug)
            }

            if (candidateTag.isNotBlank()) {
                // GitHub loads release assets inside /releases/expanded_assets/<tag>
                val expandedHtml = fetchText(
                    url = "https://github.com/$repoSlug/releases/expanded_assets/$candidateTag",
                    accept = "text/html,application/xhtml+xml,*/*;q=0.8",
                    userAgent = WEB_USER_AGENT
                )
                val parsedFromExpanded = expandedHtml?.let {
                    parseExpandedAssetsHtml(it, repoSlug, candidateTag)
                }
                if (parsedFromExpanded != null) return parsedFromExpanded

                val parsedFromPage = parseReleasesPageHtml(html, repoSlug)
                if (parsedFromPage != null) return parsedFromPage
            }
        }

        // Fallback: scan /releases directly for any /releases/download/<tag>/<file>.apk
        val releasesHtml = fetchText(
            url = "https://github.com/$repoSlug/releases",
            accept = "text/html,application/xhtml+xml,*/*;q=0.8",
            userAgent = WEB_USER_AGENT
        ) ?: return null

        return parseReleasesPageHtml(releasesHtml, repoSlug)
    }

    private fun extractTagFromHtml(html: String, repoSlug: String): String {
        val tagRegex = Regex(
            Regex.escape("/$repoSlug/releases/tag/") + """([^"'?#/\\]+)""",
            RegexOption.IGNORE_CASE
        )
        return tagRegex.find(html)?.groupValues?.getOrNull(1).orEmpty()
    }

    internal fun parseExpandedAssetsHtml(
        html: String,
        repoSlug: String,
        fallbackTag: String
    ): GitHubReleaseInfo? {
        val downloadRegex = Regex(
            Regex.escape("/$repoSlug/releases/download/") + """([^/"'\\]+)/([^"'?\\]+\.apk)""",
            RegexOption.IGNORE_CASE
        )
        val match = downloadRegex.find(html) ?: return null
        val tag = match.groupValues[1].ifBlank { fallbackTag }
        val apkName = match.groupValues[2]
        val apkUrl = "https://github.com/$repoSlug/releases/download/$tag/$apkName"
        return GitHubReleaseInfo(
            tagName = tag,
            versionName = tag.trim().removePrefix("v").removePrefix("V"),
            releaseName = "Live IPTV $tag",
            notes = "",
            apkUrl = apkUrl,
            apkName = apkName,
            apkSizeBytes = 0L
        )
    }

    internal fun parseReleasesPageHtml(html: String, repoSlug: String): GitHubReleaseInfo? {
        val downloadRegex = Regex(
            Regex.escape("/$repoSlug/releases/download/") + """([^/"'\\]+)/([^"'?\\]+\.apk)""",
            RegexOption.IGNORE_CASE
        )
        val found = downloadRegex.findAll(html).map { match ->
            val tag = match.groupValues[1]
            val apkName = match.groupValues[2]
            GitHubReleaseInfo(
                tagName = tag,
                versionName = tag.trim().removePrefix("v").removePrefix("V"),
                releaseName = "Live IPTV $tag",
                notes = "",
                apkUrl = "https://github.com/$repoSlug/releases/download/$tag/$apkName",
                apkName = apkName,
                apkSizeBytes = 0L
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
        userAgent: String = "LiveIPTV/${BuildConfig.VERSION_NAME}"
    ): String? {
        val request = Request.Builder()
            .url(url)
            .header("Accept", accept)
            .header("User-Agent", userAgent)
            .build()
        return runCatching {
            NetworkClient.okHttp.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                resp.body?.string()
            }
        }.getOrNull()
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

    suspend fun downloadReleaseApk(
        context: Context,
        release: GitHubReleaseInfo,
        onProgress: (progress: Float, downloadedMb: Float, totalMb: Float) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
            updatesDir.listFiles()?.forEach { oldFile ->
                runCatching { oldFile.delete() }
            }

            val safeName = release.apkName
                .replace(Regex("[^a-zA-Z0-9._-]"), "_")
                .ifBlank { "LiveIPTV-update.apk" }
            val targetFile = File(updatesDir, safeName)

            val downloadClient = NetworkClient.okHttp.newBuilder()
                .readTimeout(90, TimeUnit.SECONDS)
                .build()

            val request = Request.Builder()
                .url(ensureHttpsGithubUrl(release.apkUrl))
                .header("User-Agent", WEB_USER_AGENT)
                .header("Accept", "application/octet-stream,*/*")
                .build()

            downloadClient.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) {
                    throw IOException("Téléchargement échoué (HTTP ${resp.code})")
                }
                val body = resp.body ?: throw IOException("Réponse vide")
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
            if (!targetFile.exists() || targetFile.length() < 10_000L) {
                runCatching { targetFile.delete() }
                throw IOException("Fichier APK téléchargé invalide ou incomplet.")
            }
            targetFile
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
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val intent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { context.startActivity(intent) }
        }
    }

    fun launchApkInstaller(context: Context, apkFile: File): InstallLaunchStatus {
        if (!apkFile.exists() || apkFile.length() < 10_000L) return InstallLaunchStatus.FAILED
        if (!canInstallPackages(context)) {
            return InstallLaunchStatus.NEEDS_PERMISSION
        }
        val uri = FileProvider.getUriForFile(
            context,
            "${BuildConfig.APPLICATION_ID}.fileprovider",
            apkFile
        )
        val viewIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (runCatching { context.startActivity(viewIntent) }.isSuccess) {
            return InstallLaunchStatus.LAUNCHED
        }

        @Suppress("DEPRECATION")
        val fallbackInstallIntent = Intent(Intent.ACTION_INSTALL_PACKAGE).apply {
            data = uri
            putExtra(Intent.EXTRA_NOT_UNKNOWN_SOURCE, true)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return if (runCatching { context.startActivity(fallbackInstallIntent) }.isSuccess) {
            InstallLaunchStatus.LAUNCHED
        } else {
            InstallLaunchStatus.FAILED
        }
    }
}
