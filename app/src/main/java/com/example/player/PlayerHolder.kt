package com.example.player

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.upstream.DefaultAllocator
import com.example.data.BufferPreset
import com.example.data.NetworkClient
import com.example.data.SnrtChannels
import com.example.service.KeepAliveService
import okhttp3.OkHttpClient

/**
 * Shared single-screen ExoPlayer holder so playback survives backgrounding
 * (background audio mode) and Picture-in-Picture transitions cleanly.
 */
@OptIn(UnstableApi::class)
object PlayerHolder {

    var player: ExoPlayer? = null
        private set

    private var currentBufferPreset: BufferPreset? = null
    private var currentHeadersKey: String? = null

    @Volatile
    var keepAlive: Boolean = false

    fun getOrCreate(
        context: Context,
        bufferPreset: BufferPreset,
        userAgent: String,
        referrer: String?
    ): ExoPlayer {
        val headersKey = "$userAgent|${referrer.orEmpty()}"
        if (player != null && currentBufferPreset != bufferPreset) {
            release(context)
        }
        player?.let { existing ->
            return existing
        }

        val app = context.applicationContext
        val loadControl = DefaultLoadControl.Builder()
            .setAllocator(DefaultAllocator(true, C.DEFAULT_BUFFER_SEGMENT_SIZE))
            .setBufferDurationsMs(
                bufferPreset.minBufferMs,
                bufferPreset.maxBufferMs,
                bufferPreset.bufferForPlaybackMs,
                bufferPreset.bufferForPlaybackAfterRebufferMs
            )
            .setTargetBufferBytes(bufferPreset.targetBufferMb * 1024 * 1024)
            .setPrioritizeTimeOverSizeThresholds(false)
            .setBackBuffer(0, false)
            .build()

        val dataSourceFactory = createOkHttpFactory(userAgent, referrer)
        val built = ExoPlayer.Builder(app)
            .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory))
            .setLoadControl(loadControl)
            .setRenderersFactory(DefaultRenderersFactory(app).setEnableDecoderFallback(true))
            .build()
        built.setWakeMode(C.WAKE_MODE_NETWORK)

        player = built
        currentBufferPreset = bufferPreset
        currentHeadersKey = headersKey
        return built
    }

    fun createMediaSourceFactory(userAgent: String, referrer: String?): DefaultMediaSourceFactory {
        return DefaultMediaSourceFactory(createOkHttpFactory(userAgent, referrer))
    }

    /**
     * Creates a MediaSourceFactory tailored for SNRT EasyBroadcast HLS streams.
     * - Enforces mandatory headers (User-Agent: ExoPlayer, Referer: https://snrtlive.ma/)
     *   on BOTH the manifest and every segment (including redirects).
     * - Automatically propagates the EasyBroadcast token query parameters
     *   (token, token_path, expires) to child playlists (chunks_dvr.m3u8) and segments,
     *   because ExoPlayer does not inherit query parameters from the master manifest.
     * - Handles EasyBroadcast edge quirk where Arryadia returns HTTP 403 headers
     *   while still serving valid #EXTM3U / MPEG-TS media bytes (cdn-requestpullcode: 200).
     */
    fun createSnrtMediaSourceFactory(
        tokenQueryString: String? = null,
        onManifestHttpStatus: ((url: String, code: Int) -> Unit)? = null
    ): DefaultMediaSourceFactory {
        val snrtClient: OkHttpClient = NetworkClient.okHttp.newBuilder()
            .addInterceptor { chain ->
                val original = chain.request()
                var targetUrl = original.url.toString()

                // Append token query params to EasyBroadcast child playlists & segments
                if (!tokenQueryString.isNullOrBlank() &&
                    original.url.host.contains("easybroadcast.io", ignoreCase = true) &&
                    original.url.queryParameter("token") == null &&
                    original.url.queryParameter("hdnts") == null
                ) {
                    targetUrl = SnrtChannels.appendQueryString(targetUrl, tokenQueryString)
                }

                val request = original.newBuilder()
                    .url(targetUrl)
                    .header("User-Agent", SnrtChannels.HEADER_USER_AGENT)
                    .header("Referer", SnrtChannels.HEADER_REFERER)
                    .build()

                val response = chain.proceed(request)
                val path = request.url.encodedPath
                val isPlaylist = path.endsWith(".m3u8", ignoreCase = true)
                val isSegment = path.endsWith(".ts", ignoreCase = true) || path.endsWith(".m4s", ignoreCase = true)

                val effectiveResponse = if (
                    response.code == 403 &&
                    request.url.host.contains("easybroadcast.io", ignoreCase = true) &&
                    (isPlaylist || isSegment)
                ) {
                    val hasValidMedia = if (isPlaylist) {
                        runCatching {
                            val snippet = response.peekBody(64).string().trimStart()
                            snippet.startsWith("#EXTM3U")
                        }.getOrDefault(false)
                    } else {
                        runCatching {
                            val len = response.header("Content-Length")?.toLongOrNull()
                            val sample = response.peekBody(192).bytes()
                            val hasTsSync = sample.firstOrNull() == 0x47.toByte() &&
                                (sample.size <= 188 || sample[188] == 0x47.toByte())
                            if (path.endsWith(".ts", ignoreCase = true)) {
                                hasTsSync && (len == null || len > 1_000L)
                            } else {
                                (len ?: 0L) > 1_000L && sample.isNotEmpty()
                            }
                        }.getOrDefault(false)
                    }
                    if (hasValidMedia) {
                        SnrtChannels.logW(
                            "[STEP 3/3] EasyBroadcast returned HTTP 403 with valid ${if (isPlaylist) "#EXTM3U" else "MPEG-TS"} body — accepting stream for ${SnrtChannels.redactTokenForLog(request.url.toString())}"
                        )
                        response.newBuilder().code(200).message("OK").build()
                    } else {
                        response
                    }
                } else {
                    response
                }

                if (isPlaylist || effectiveResponse.code == 401 || effectiveResponse.code == 403) {
                    SnrtChannels.logI(
                        "[STEP 3/3] HTTP ${effectiveResponse.code} for ${SnrtChannels.redactTokenForLog(request.url.toString())}"
                    )
                    onManifestHttpStatus?.invoke(request.url.toString(), effectiveResponse.code)
                }
                effectiveResponse
            }
            .build()

        val factory = OkHttpDataSource.Factory(snrtClient)
            .setDefaultRequestProperties(SnrtChannels.REQUIRED_HEADERS)
        return DefaultMediaSourceFactory(factory)
    }

    private fun createOkHttpFactory(userAgent: String, referrer: String?): OkHttpDataSource.Factory {
        val headers = buildMap {
            put("User-Agent", userAgent)
            if (!referrer.isNullOrBlank()) {
                put("Referer", referrer)
            }
        }
        return OkHttpDataSource.Factory(NetworkClient.okHttp)
            .setDefaultRequestProperties(headers)
    }

    fun setVideoTrackEnabled(enabled: Boolean) {
        val p = player ?: return
        p.trackSelectionParameters = p.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, !enabled)
            .build()
    }

    fun release(context: Context? = null) {
        player?.release()
        player = null
        currentBufferPreset = null
        currentHeadersKey = null
        keepAlive = false
        if (context != null) {
            KeepAliveService.update(
                context = context,
                isRecording = KeepAliveService.isRecordingActive,
                isBgAudio = false
            )
        }
    }
}
