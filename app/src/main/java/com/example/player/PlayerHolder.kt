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
     * Enforces mandatory headers (User-Agent: ExoPlayer, Referer: https://snrtlive.ma/)
     * on BOTH the manifest and every segment (including redirects) while logging the
     * exact HTTP status code returned for manifests.
     */
    fun createSnrtMediaSourceFactory(
        onManifestHttpStatus: ((url: String, code: Int) -> Unit)? = null
    ): DefaultMediaSourceFactory {
        val snrtClient: OkHttpClient = NetworkClient.okHttp.newBuilder()
            .addInterceptor { chain ->
                val original = chain.request()
                val reqBuilder = original.newBuilder()
                    .header("User-Agent", SnrtChannels.HEADER_USER_AGENT)
                    .header("Referer", SnrtChannels.HEADER_REFERER)
                val request = reqBuilder.build()
                val response = chain.proceed(request)
                val path = request.url.encodedPath
                if (path.endsWith(".m3u8", ignoreCase = true) || response.code == 401 || response.code == 403) {
                    SnrtChannels.logI(
                        "[STEP 3/3] HTTP ${response.code} for ${SnrtChannels.redactTokenForLog(request.url.toString())}"
                    )
                    if (path.endsWith(".m3u8", ignoreCase = true) || response.code == 401 || response.code == 403) {
                        onManifestHttpStatus?.invoke(request.url.toString(), response.code)
                    }
                }
                response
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
