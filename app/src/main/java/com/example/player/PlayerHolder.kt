package com.example.player

import android.content.Context
import android.media.AudioManager
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.ForwardingAudioSink
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.upstream.DefaultAllocator
import java.nio.ByteBuffer
import com.example.data.BufferPreset
import com.example.data.NetworkClient
import com.example.data.SnrtChannels
import com.example.service.KeepAliveService
import okhttp3.OkHttpClient

/**
 * Shared single-screen ExoPlayer holder so playback survives backgrounding
 * (background audio mode) and Picture-in-Picture transitions cleanly.
 * Automatically yields audio focus and stops background playback whenever
 * another video or audio app takes the foreground.
 */
@OptIn(UnstableApi::class)
object PlayerHolder {

    val MEDIA_AUDIO_ATTRIBUTES: AudioAttributes = AudioAttributes.Builder()
        .setUsage(C.USAGE_MEDIA)
        .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
        .build()

    var player: ExoPlayer? = null
        private set

    private var currentBufferPreset: BufferPreset? = null
    private var currentHeadersKey: String? = null
    private var internalFocusListener: Player.Listener? = null

    @Volatile
    var keepAlive: Boolean = false

    @Volatile
    var pausedByAudioFocusLoss: Boolean = false

    @Volatile
    var pausedByUser: Boolean = false

    @Volatile
    private var activeSnrtTokenQuery: String? = null

    @Volatile
    private var activeSnrtHttpCallback: ((String, Int) -> Unit)? = null

    private val snrtOkHttpClient: OkHttpClient by lazy {
        NetworkClient.okHttp.newBuilder()
            .addInterceptor { chain ->
                val original = chain.request()
                var targetUrl = original.url.toString()
                val tokenQuery = activeSnrtTokenQuery

                if (!tokenQuery.isNullOrBlank() &&
                    original.url.host.contains("easybroadcast.io", ignoreCase = true) &&
                    original.url.queryParameter("token") == null &&
                    original.url.queryParameter("hdnts") == null
                ) {
                    targetUrl = SnrtChannels.appendQueryString(targetUrl, tokenQuery)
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
                    runCatching {
                        activeSnrtHttpCallback?.invoke(request.url.toString(), effectiveResponse.code)
                    }
                }
                effectiveResponse
            }
            .build()
    }

    fun clearPauseFlags() {
        pausedByAudioFocusLoss = false
        pausedByUser = false
    }

    fun isOtherAudioPlaying(context: Context): Boolean {
        val am = context.applicationContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            ?: return false
        val currentPlaying = player?.isPlaying == true
        return !currentPlaying && am.isMusicActive
    }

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
            .setRenderersFactory(createRenderersFactory(app))
            .setAudioAttributes(MEDIA_AUDIO_ATTRIBUTES, /* handleAudioFocus = */ true)
            .setHandleAudioBecomingNoisy(true)
            .build()
        built.setWakeMode(C.WAKE_MODE_NETWORK)

        val focusListener = object : Player.Listener {
            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                when {
                    !playWhenReady && reason == Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_FOCUS_LOSS -> {
                        pausedByAudioFocusLoss = true
                        keepAlive = false
                        KeepAliveService.update(
                            context = app,
                            isRecording = KeepAliveService.isRecordingActive,
                            isBgAudio = false
                        )
                    }
                    playWhenReady && reason == Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST -> {
                        pausedByAudioFocusLoss = false
                        pausedByUser = false
                    }
                }
            }
        }
        built.addListener(focusListener)
        internalFocusListener = focusListener

        player = built
        currentBufferPreset = bufferPreset
        currentHeadersKey = headersKey
        return built
    }

    fun createRenderersFactory(context: Context): DefaultRenderersFactory {
        val app = context.applicationContext
        return object : DefaultRenderersFactory(app) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean
            ): AudioSink? {
                val delegate = super.buildAudioSink(
                    context,
                    enableFloatOutput,
                    enableAudioTrackPlaybackParams
                ) ?: return null
                return LiveSafeAudioSink(delegate)
            }
        }.setEnableDecoderFallback(true)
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
        activeSnrtTokenQuery = tokenQueryString
        activeSnrtHttpCallback = onManifestHttpStatus
        val factory = OkHttpDataSource.Factory(snrtOkHttpClient)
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

    fun isActiveInstance(candidate: ExoPlayer): Boolean = player === candidate

    fun setVideoTrackEnabled(enabled: Boolean) {
        val p = player ?: return
        runCatching {
            p.trackSelectionParameters = p.trackSelectionParameters.buildUpon()
                .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, !enabled)
                .build()
        }
    }

    fun release(context: Context? = null) {
        val existing = player
        player = null
        val listener = internalFocusListener
        internalFocusListener = null
        activeSnrtTokenQuery = null
        activeSnrtHttpCallback = null
        if (existing != null) {
            runCatching {
                if (listener != null) existing.removeListener(listener)
                existing.stop()
                existing.clearMediaItems()
                existing.release()
            }
        }
        currentBufferPreset = null
        currentHeadersKey = null
        keepAlive = false
        pausedByAudioFocusLoss = false
        pausedByUser = false
        if (context != null) {
            KeepAliveService.update(
                context = context,
                isRecording = KeepAliveService.isRecordingActive,
                isBgAudio = false
            )
        }
    }

    /**
     * Wraps [AudioSink] so unannounced audio PTS jumps emitted by live IPTV/HLS encoders
     * resync cleanly without flooding `E/MediaCodecAudioRenderer: Audio sink error`.
     */
    private class LiveSafeAudioSink(delegate: AudioSink) : ForwardingAudioSink(delegate) {
        private var lastDiscontinuityLogMs: Long = 0L

        override fun setListener(listener: AudioSink.Listener) {
            super.setListener(object : AudioSink.Listener {
                override fun onPositionDiscontinuity() {
                    listener.onPositionDiscontinuity()
                }

                override fun onPositionAdvancing(playoutStartSystemTimeMs: Long) {
                    listener.onPositionAdvancing(playoutStartSystemTimeMs)
                }

                override fun onUnderrun(
                    bufferSize: Int,
                    bufferSizeMs: Long,
                    elapsedSinceLastFeedMs: Long
                ) {
                    listener.onUnderrun(bufferSize, bufferSizeMs, elapsedSinceLastFeedMs)
                }

                override fun onSkipSilenceEnabledChanged(skipSilenceEnabled: Boolean) {
                    listener.onSkipSilenceEnabledChanged(skipSilenceEnabled)
                }

                override fun onOffloadBufferEmptying() {
                    listener.onOffloadBufferEmptying()
                }

                override fun onOffloadBufferFull() {
                    listener.onOffloadBufferFull()
                }

                override fun onAudioSinkError(audioSinkError: Exception) {
                    if (audioSinkError is AudioSink.UnexpectedDiscontinuityException) {
                        logDiscontinuityQuietly(audioSinkError)
                        return
                    }
                    listener.onAudioSinkError(audioSinkError)
                }

                override fun onAudioCapabilitiesChanged() {
                    listener.onAudioCapabilitiesChanged()
                }

                override fun onAudioTrackInitialized(audioTrackConfig: AudioSink.AudioTrackConfig) {
                    listener.onAudioTrackInitialized(audioTrackConfig)
                }

                override fun onAudioTrackReleased(audioTrackConfig: AudioSink.AudioTrackConfig) {
                    listener.onAudioTrackReleased(audioTrackConfig)
                }

                override fun onSilenceSkipped() {
                    listener.onSilenceSkipped()
                }
            })
        }

        override fun handleBuffer(
            buffer: ByteBuffer,
            presentationTimeUs: Long,
            encodedAccessUnitCount: Int
        ): Boolean {
            return try {
                super.handleBuffer(buffer, presentationTimeUs, encodedAccessUnitCount)
            } catch (e: AudioSink.UnexpectedDiscontinuityException) {
                logDiscontinuityQuietly(e)
                runCatching { super.handleDiscontinuity() }
                try {
                    super.handleBuffer(buffer, presentationTimeUs, encodedAccessUnitCount)
                } catch (_: Throwable) {
                    true
                }
            } catch (e: IllegalStateException) {
                Log.w("LiveSafeAudioSink", "Recovering AudioSink state during channel switch: ${e.message}")
                runCatching { super.handleDiscontinuity() }
                true
            }
        }

        private fun logDiscontinuityQuietly(error: AudioSink.UnexpectedDiscontinuityException) {
            val now = android.os.SystemClock.elapsedRealtime()
            if (now - lastDiscontinuityLogMs >= 30_000L) {
                lastDiscontinuityLogMs = now
                Log.d(
                    "LiveSafeAudioSink",
                    "Resynced live audio timestamp discontinuity (${error.actualPresentationTimeUs - error.expectedPresentationTimeUs}us)"
                )
            }
        }
    }
}
