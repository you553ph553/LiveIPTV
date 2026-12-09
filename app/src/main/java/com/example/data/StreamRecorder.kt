package com.example.data

import android.content.Context
import android.os.Environment
import com.example.service.KeepAliveService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.net.URI
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

data class RecordingProgress(
    val channelId: Long,
    val channelName: String,
    val elapsedSeconds: Long,
    val bytesWritten: Long
)

class StreamRecorder(
    private val context: Context,
    private val scope: CoroutineScope
) {
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    private val _progress = MutableStateFlow<RecordingProgress?>(null)
    val progress: StateFlow<RecordingProgress?> = _progress.asStateFlow()

    private var activeJob: Job? = null

    fun getRecordingsDir(): File {
        val base = context.getExternalFilesDir(Environment.DIRECTORY_MOVIES) ?: context.filesDir
        return File(base, "LiveIPTV_Recordings").apply { mkdirs() }
    }

    fun startRecording(
        channel: ChannelEntity,
        defaultUserAgent: String,
        onCompleted: (RecordingEntity?, String?) -> Unit
    ) {
        if (activeJob?.isActive == true) {
            onCompleted(null, "Un enregistrement est déjà en cours.")
            return
        }

        val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val safeName = channel.name.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(36).ifBlank { "stream" }
        val outputFile = File(getRecordingsDir(), "${safeName}_$timestamp.ts")
        val startedAt = System.currentTimeMillis()
        val userAgent = channel.userAgent ?: defaultUserAgent

        KeepAliveService.start(context, "REC • ${channel.name}")

        activeJob = scope.launch(Dispatchers.IO) {
            var totalBytes = 0L
            var errorMessage: String? = null

            val timerJob = launch {
                while (isActive) {
                    _progress.value = RecordingProgress(
                        channelId = channel.id,
                        channelName = channel.name,
                        elapsedSeconds = (System.currentTimeMillis() - startedAt) / 1000L,
                        bytesWritten = totalBytes
                    )
                    delay(500)
                }
            }

            try {
                FileOutputStream(outputFile).use { fos ->
                    if (channel.streamUrl.contains(".m3u8", ignoreCase = true)) {
                        totalBytes = recordHlsLoop(
                            playlistUrl = channel.streamUrl,
                            userAgent = userAgent,
                            referrer = channel.referrer,
                            output = fos,
                            onBytes = { added -> totalBytes += added }
                        )
                    } else {
                        totalBytes = recordDirectStream(
                            streamUrl = channel.streamUrl,
                            userAgent = userAgent,
                            referrer = channel.referrer,
                            output = fos,
                            onBytes = { added -> totalBytes += added }
                        )
                    }
                }
            } catch (_: CancellationException) {
                // Normal stop by user
            } catch (e: Exception) {
                errorMessage = e.message ?: "Erreur pendant l'enregistrement"
            } finally {
                timerJob.cancel()
                _progress.value = null
                KeepAliveService.stop(context)

                val durationMs = System.currentTimeMillis() - startedAt
                val finalSize = outputFile.length()
                if (finalSize > 0L) {
                    onCompleted(
                        RecordingEntity(
                            channelName = channel.name,
                            groupTitle = channel.groupTitle,
                            filePath = outputFile.absolutePath,
                            fileSizeBytes = finalSize,
                            durationMillis = durationMs,
                            createdAt = startedAt
                        ),
                        errorMessage
                    )
                } else {
                    runCatching { outputFile.delete() }
                    onCompleted(null, errorMessage ?: "Aucune donnée enregistrée.")
                }
            }
        }
    }

    fun stopRecording() {
        activeJob?.cancel()
        activeJob = null
    }

    private suspend fun recordDirectStream(
        streamUrl: String,
        userAgent: String,
        referrer: String?,
        output: FileOutputStream,
        onBytes: (Long) -> Unit
    ): Long {
        val request = buildRequest(streamUrl, userAgent, referrer)
        var written = 0L
        httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IllegalStateException("HTTP ${response.code}")
            }
            val input = response.body?.byteStream() ?: throw IllegalStateException("Flux vide")
            val buffer = ByteArray(16 * 1024)
            while (kotlinx.coroutines.currentCoroutineContext().isActive) {
                val read = input.read(buffer)
                if (read <= 0) break
                output.write(buffer, 0, read)
                written += read
                onBytes(read.toLong())
            }
            output.flush()
        }
        return written
    }

    private suspend fun recordHlsLoop(
        playlistUrl: String,
        userAgent: String,
        referrer: String?,
        output: FileOutputStream,
        onBytes: (Long) -> Unit
    ): Long {
        var activeUrl = playlistUrl
        val seenSegments = LinkedHashSet<String>()
        var totalWritten = 0L

        while (kotlinx.coroutines.currentCoroutineContext().isActive) {
            val playlistText = fetchText(activeUrl, userAgent, referrer)
            val lines = playlistText.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()

            // If master playlist, pick highest bandwidth or first variant playlist
            val variant = pickVariantPlaylist(activeUrl, lines)
            if (variant != null) {
                activeUrl = variant
                continue
            }

            val segments = lines.filter { !it.startsWith("#") }.map { resolveUrl(activeUrl, it) }
            var downloadedAny = false
            for (segUrl in segments) {
                if (!kotlinx.coroutines.currentCoroutineContext().isActive) break
                if (seenSegments.add(segUrl)) {
                    downloadedAny = true
                    val bytes = downloadSegment(segUrl, userAgent, referrer, output)
                    totalWritten += bytes
                    onBytes(bytes)
                    if (seenSegments.size > 300) {
                        val first = seenSegments.firstOrNull()
                        if (first != null) seenSegments.remove(first)
                    }
                }
            }
            output.flush()
            if (lines.any { it.startsWith("#EXT-X-ENDLIST", ignoreCase = true) }) {
                break
            }
            delay(if (downloadedAny) 1500L else 2500L)
        }
        return totalWritten
    }

    private fun pickVariantPlaylist(baseUrl: String, lines: List<String>): String? {
        var nextIsVariant = false
        for (line in lines) {
            if (line.startsWith("#EXT-X-STREAM-INF", ignoreCase = true)) {
                nextIsVariant = true
            } else if (nextIsVariant && !line.startsWith("#")) {
                return resolveUrl(baseUrl, line)
            }
        }
        return null
    }

    private fun fetchText(url: String, userAgent: String, referrer: String?): String {
        httpClient.newCall(buildRequest(url, userAgent, referrer)).execute().use { res ->
            if (!res.isSuccessful) throw IllegalStateException("HTTP ${res.code}")
            return res.body?.string().orEmpty()
        }
    }

    private fun downloadSegment(
        url: String,
        userAgent: String,
        referrer: String?,
        output: FileOutputStream
    ): Long {
        httpClient.newCall(buildRequest(url, userAgent, referrer)).execute().use { res ->
            if (!res.isSuccessful) return 0L
            val bytes = res.body?.bytes() ?: return 0L
            output.write(bytes)
            return bytes.size.toLong()
        }
    }

    private fun resolveUrl(base: String, relative: String): String {
        return runCatching { URI(base).resolve(relative).toString() }.getOrDefault(relative)
    }

    private fun buildRequest(url: String, userAgent: String, referrer: String?): Request {
        return Request.Builder()
            .url(url)
            .header("User-Agent", userAgent)
            .apply {
                if (!referrer.isNullOrBlank()) {
                    header("Referer", referrer)
                }
            }
            .build()
    }
}
