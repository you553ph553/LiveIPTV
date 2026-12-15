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
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.IOException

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

    private val NON_DIGIT_SPLIT = Regex("[^0-9]+")

    fun normalizeRepoSlug(raw: String): String {
        val trimmed = raw.trim()
            .trimEnd('/')
            .removeSuffix(".git")
            .trimEnd('/')
        if (trimmed.isEmpty()) return ""
        val afterGithub = trimmed.substringAfter("github.com/", trimmed)
        val parts = afterGithub.split('/').filter { it.isNotBlank() }
        return if (parts.size >= 2) "${parts[0]}/${parts[1]}" else ""
    }

    fun isRemoteVersionNewer(remoteTagOrVersion: String, currentVersion: String): Boolean {
        val remoteParts = parseVersionParts(remoteTagOrVersion)
        val currentParts = parseVersionParts(currentVersion)
        if (remoteParts.isEmpty()) return false
        val maxLen = maxOf(remoteParts.size, currentParts.size)
        for (i in 0 until maxLen) {
            val r = remoteParts.getOrElse(i) { 0 }
            val c = currentParts.getOrElse(i) { 0 }
            if (r > c) return true
            if (r < c) return false
        }
        return false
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
                    "Configurez d'abord votre dépôt GitHub (ex: utilisateur/LiveIPTV)."
                }

                val latestJson = fetchJson("https://api.github.com/repos/$repoSlug/releases/latest")
                val releaseObj = if (latestJson != null) {
                    JSONObject(latestJson)
                } else {
                    val listJson = fetchJson("https://api.github.com/repos/$repoSlug/releases?per_page=1")
                        ?: throw IOException("Aucune release trouvée sur $repoSlug.")
                    val arr = JSONArray(listJson)
                    if (arr.length() == 0) {
                        throw IOException("Aucune release publiée sur $repoSlug.")
                    }
                    arr.getJSONObject(0)
                }

                val tagName = releaseObj.optString("tag_name").ifBlank {
                    releaseObj.optString("name")
                }
                val cleanVersion = tagName.trim().removePrefix("v").removePrefix("V")
                val releaseName = releaseObj.optString("name").ifBlank { tagName }
                val notes = releaseObj.optString("body").trim()

                val assets = releaseObj.optJSONArray("assets") ?: JSONArray()
                var apkUrl = ""
                var apkName = ""
                var apkSize = 0L
                for (i in 0 until assets.length()) {
                    val asset = assets.optJSONObject(i) ?: continue
                    val name = asset.optString("name")
                    if (name.endsWith(".apk", ignoreCase = true)) {
                        apkName = name
                        apkUrl = asset.optString("browser_download_url")
                        apkSize = asset.optLong("size", 0L)
                        break
                    }
                }
                if (apkUrl.isBlank()) {
                    throw IOException("Aucun fichier APK trouvé dans la release $tagName.")
                }

                GitHubReleaseInfo(
                    tagName = tagName,
                    versionName = cleanVersion,
                    releaseName = releaseName,
                    notes = notes,
                    apkUrl = apkUrl,
                    apkName = apkName,
                    apkSizeBytes = apkSize
                )
            }
        }

    private fun fetchJson(url: String): String? {
        val request = Request.Builder()
            .url(url)
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "LiveIPTV/${BuildConfig.VERSION_NAME}")
            .build()
        NetworkClient.okHttp.newCall(request).execute().use { resp ->
            if (resp.code == 404) return null
            if (!resp.isSuccessful) {
                throw IOException("GitHub API HTTP ${resp.code}")
            }
            return resp.body?.string()
        }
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

            val request = Request.Builder()
                .url(release.apkUrl)
                .header("User-Agent", "LiveIPTV/${BuildConfig.VERSION_NAME}")
                .build()

            NetworkClient.okHttp.newCall(request).execute().use { resp ->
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
        if (!apkFile.exists()) return InstallLaunchStatus.FAILED
        if (!canInstallPackages(context)) {
            return InstallLaunchStatus.NEEDS_PERMISSION
        }
        val uri = FileProvider.getUriForFile(
            context,
            "${BuildConfig.APPLICATION_ID}.fileprovider",
            apkFile
        )
        val installIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return if (runCatching { context.startActivity(installIntent) }.isSuccess) {
            InstallLaunchStatus.LAUNCHED
        } else {
            InstallLaunchStatus.FAILED
        }
    }
}
