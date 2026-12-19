package com.example.data

import android.content.Context
import android.os.Environment
import com.example.service.KeepAliveService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.URI
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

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
    private val httpClient get() = NetworkClient.okHttp

    private val _progress = MutableStateFlow<RecordingProgress?>(null)
    val progress: StateFlow<RecordingProgress?> = _progress.asStateFlow()

    private var activeJob: Job? = null

    val isActiveRecording: Boolean
        get() = activeJob?.isActive == true

    fun getRecordingsDir(): File {
        val base = context.getExternalFilesDir(Environment.DIRECTORY_MOVIES) ?: context.filesDir
        return File(base, "LiveIPTV_Recordings").apply { mkdirs() }
    }

    fun startRecording(
        channel: ChannelEntity,
        defaultUserAgent: String,
        maxDurationMinutes: Int = 0,
        onCompleted: (RecordingEntity?, String?) -> Unit
    ) {
        if (activeJob?.isActive == true) {
            onCompleted(null, "Un enregistrement est déjà en cours.")
            return
        }

        val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val safeName = channel.name.replace(Regex("[^a-zA-Z0-9._-]+"), "_").take(36).ifBlank { "stream" }
        val outputFile = File(getRecordingsDir(), "${safeName}_$timestamp.ts")
        val startedAt = System.currentTimeMillis()
        val limitMs = maxDurationMinutes.coerceAtLeast(0) * 60_000L
        val userAgent = channel.userAgent ?: defaultUserAgent

        KeepAliveService.update(context, isRecording = true, isBgAudio = false)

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
                val isSnrt = SnrtChannels.isSnrtStreamUrl(channel.streamUrl)
                val targetUrl: String
                val effectiveUserAgent: String
                val effectiveReferrer: String?

                if (isSnrt) {
                    val snrtChannel = SnrtChannels.findChannelForEntity(channel)
                    val resolved = SnrtChannels.resolveStreamUrl(snrtChannel).getOrThrow()
                    targetUrl = resolved.url
                    effectiveUserAgent = SnrtChannels.HEADER_USER_AGENT
                    effectiveReferrer = SnrtChannels.HEADER_REFERER
                } else {
                    targetUrl = channel.streamUrl
                    effectiveUserAgent = userAgent
                    effectiveReferrer = channel.referrer
                }

                val tokenQuery = if (isSnrt) SnrtChannels.extractTokenQueryString(targetUrl) else null
                FileOutputStream(outputFile).use { fos ->
                    if (isHlsUrl(targetUrl)) {
                        totalBytes = recordHlsLoop(
                            playlistUrl = targetUrl,
                            userAgent = effectiveUserAgent,
                            referrer = effectiveReferrer,
                            tokenQueryString = tokenQuery,
                            startedAt = startedAt,
                            limitMs = limitMs,
                            output = fos,
                            onBytes = { added -> totalBytes += added }
                        )
                    } else {
                        totalBytes = recordDirectStream(
                            streamUrl = channel.streamUrl,
                            userAgent = userAgent,
                            referrer = channel.referrer,
                            startedAt = startedAt,
                            limitMs = limitMs,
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
                KeepAliveService.update(context, isRecording = false, isBgAudio = KeepAliveService.isBgAudioActive)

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

    private fun isHlsUrl(url: String): Boolean =
        url.substringBefore('?').lowercase(Locale.US).endsWith(".m3u8")

    private fun overLimit(startedAt: Long, limitMs: Long): Boolean =
        limitMs > 0L && (System.currentTimeMillis() - startedAt) >= limitMs

    private suspend fun recordDirectStream(
        streamUrl: String,
        userAgent: String,
        referrer: String?,
        startedAt: Long,
        limitMs: Long,
        output: FileOutputStream,
        onBytes: (Long) -> Unit
    ): Long {
        val request = buildRequest(streamUrl, userAgent, referrer)
        var written = 0L
        var switchedToHls = false

        httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("HTTP ${response.code}")
            }
            val input = response.body?.byteStream() ?: throw IOException("Flux vide")
            val buffer = ByteArray(32 * 1024)
            var firstRead = input.read(buffer)
            if (firstRead >= 7 && String(buffer, 0, 7, Charsets.ISO_8859_1) == "#EXTM3U") {
                switchedToHls = true
            } else {
                var read = firstRead
                while (read >= 0 && currentCoroutineContext().isActive && !overLimit(startedAt, limitMs)) {
                    if (read > 0) {
                        output.write(buffer, 0, read)
                        written += read
                        onBytes(read.toLong())
                    }
                    read = input.read(buffer)
                }
                output.flush()
            }
        }

        if (switchedToHls) {
            return recordHlsLoop(
                playlistUrl = streamUrl,
                userAgent = userAgent,
                referrer = referrer,
                startedAt = startedAt,
                limitMs = limitMs,
                output = output,
                onBytes = onBytes
            )
        }
        return written
    }

    private suspend fun recordHlsLoop(
        playlistUrl: String,
        userAgent: String,
        referrer: String?,
        tokenQueryString: String? = null,
        startedAt: Long,
        limitMs: Long,
        output: FileOutputStream,
        onBytes: (Long) -> Unit
    ): Long {
        var activeUrl = playlistUrl
        val seenSegments = LinkedHashSet<String>()
        var totalWritten = 0L
        val bwRegex = Regex("BANDWIDTH=(\\d+)")

        while (currentCoroutineContext().isActive && !overLimit(startedAt, limitMs)) {
            val playlistText = fetchText(appendTokenIfNeeded(activeUrl, tokenQueryString), userAgent, referrer)
            val lines = playlistText.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()

            val variant = pickBestVariantPlaylist(activeUrl, lines, bwRegex)
            if (variant != null) {
                activeUrl = appendTokenIfNeeded(variant, tokenQueryString)
                continue
            }

            if (lines.any { it.startsWith("#EXT-X-KEY", ignoreCase = true) && !it.contains("METHOD=NONE", ignoreCase = true) }) {
                throw IOException("Flux HLS chiffré non pris en charge")
            }
            if (lines.any { it.startsWith("#EXT-X-MAP", ignoreCase = true) }) {
                throw IOException("HLS fMP4 non pris en charge")
            }

            var targetDuration = 6
            for (line in lines) {
                if (line.startsWith("#EXT-X-TARGETDURATION:", ignoreCase = true)) {
                    targetDuration = line.substringAfter(':').trim().toIntOrNull() ?: 6
                }
            }

            val segments = lines.filter { !it.startsWith("#") }.map {
                appendTokenIfNeeded(resolveUrl(activeUrl, it), tokenQueryString)
            }
            for (segUrl in segments) {
                if (!currentCoroutineContext().isActive || overLimit(startedAt, limitMs)) break
                if (seenSegments.add(segUrl)) {
                    val bytes = downloadSegment(segUrl, userAgent, referrer, output)
                    totalWritten += bytes
                    onBytes(bytes)
                }
            }
            while (seenSegments.size > 400) {
                val first = seenSegments.firstOrNull() ?: break
                seenSegments.remove(first)
            }
            output.flush()
            if (lines.any { it.equals("#EXT-X-ENDLIST", ignoreCase = true) }) {
                break
            }
            val waitMs = (targetDuration * 500L).coerceIn(1000L, 5000L)
            delay(waitMs)
        }
        return totalWritten
    }

    private fun pickBestVariantPlaylist(baseUrl: String, lines: List<String>, bwRegex: Regex): String? {
        if (!lines.any { it.startsWith("#EXT-X-STREAM-INF", ignoreCase = true) }) return null
        var bestBandwidth = -1L
        var bestUri: String? = null
        for (i in lines.indices) {
            if (lines[i].startsWith("#EXT-X-STREAM-INF", ignoreCase = true)) {
                val bw = bwRegex.find(lines[i])?.groupValues?.get(1)?.toLongOrNull() ?: 0L
                var j = i + 1
                while (j < lines.size && (lines[j].isEmpty() || lines[j].startsWith("#"))) j++
                if (j < lines.size && bw > bestBandwidth) {
                    bestBandwidth = bw
                    bestUri = lines[j]
                }
            }
        }
        return bestUri?.let { resolveUrl(baseUrl, it) }
            ?: throw IOException("Playlist HLS vide")
    }

    private fun fetchText(url: String, userAgent: String, referrer: String?): String {
        httpClient.newCall(buildRequest(url, userAgent, referrer)).execute().use { res ->
            val bodyText = res.body?.string().orEmpty()
            val isSnrtWrappedManifest = res.code == 403 &&
                url.contains("easybroadcast.io", ignoreCase = true) &&
                bodyText.trimStart().startsWith("#EXTM3U")
            if (!res.isSuccessful && !isSnrtWrappedManifest) throw IOException("HTTP ${res.code}")
            return bodyText
        }
    }

    private fun downloadSegment(
        url: String,
        userAgent: String,
        referrer: String?,
        output: FileOutputStream
    ): Long {
        httpClient.newCall(buildRequest(url, userAgent, referrer)).execute().use { res ->
            val bytes = res.body?.bytes() ?: return 0L
            val isSnrtWrappedTs = res.code == 403 &&
                url.contains("easybroadcast.io", ignoreCase = true) &&
                bytes.size > 1_000 &&
                bytes[0] == 0x47.toByte()
            if (!res.isSuccessful && !isSnrtWrappedTs) return 0L
            output.write(bytes)
            return bytes.size.toLong()
        }
    }

    private fun appendTokenIfNeeded(url: String, tokenQueryString: String?): String {
        if (tokenQueryString.isNullOrBlank()) return url
        if (!url.contains("easybroadcast.io", ignoreCase = true)) return url
        if (url.contains("token=", ignoreCase = true) || url.contains("hdnts=", ignoreCase = true)) return url
        return SnrtChannels.appendQueryString(url, tokenQueryString)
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
