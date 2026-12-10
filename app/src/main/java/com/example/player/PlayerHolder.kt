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
import com.example.data.BufferPreset
import com.example.service.KeepAliveService
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

/**
 * Shared single-screen ExoPlayer holder so playback survives backgrounding
 * (background audio mode) and Picture-in-Picture transitions cleanly.
 */
@OptIn(UnstableApi::class)
object PlayerHolder {

    private val okHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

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

    private fun createOkHttpFactory(userAgent: String, referrer: String?): OkHttpDataSource.Factory {
        val headers = buildMap {
            put("User-Agent", userAgent)
            if (!referrer.isNullOrBlank()) {
                put("Referer", referrer)
            }
        }
        return OkHttpDataSource.Factory(okHttpClient)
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
