package com.liveiptv.app

import android.content.Context
import androidx.media3.common.C
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory

/** Lecteur unique qui survit à l'activité (audio en arrière-plan, PIP). */
object PlayerHolder {
    var player: ExoPlayer? = null

    /** true quand le lecteur doit continuer à jouer en arrière-plan. */
    @Volatile
    var keepAlive = false

    fun get(ctx: Context): ExoPlayer {
        player?.let { return it }
        val app = ctx.applicationContext
        // durées (ms) + plafond mémoire (Mo) : évite que le tampon grossisse trop sur une TV avec peu de RAM
        val cfg = when (Prefs.buffer) {
            0 -> intArrayOf(1500, 6000, 800, 1500, 8)
            2 -> intArrayOf(8000, 30000, 2500, 5000, 48)
            else -> intArrayOf(3000, 15000, 1500, 3000, 24)
        }
        val lc = DefaultLoadControl.Builder()
            .setBufferDurationsMs(cfg[0], cfg[1], cfg[2], cfg[3])
            .setTargetBufferBytes(cfg[4] * 1024 * 1024)
            .setPrioritizeTimeOverSizeThresholds(false)
            .setBackBuffer(0, false)
            .build()
        val http = DefaultHttpDataSource.Factory()
            .setAllowCrossProtocolRedirects(true)
            .setUserAgent("Live IPTV/1.0")
            .setConnectTimeoutMs(15000)
            .setReadTimeoutMs(20000)
        val p = ExoPlayer.Builder(app)
            .setMediaSourceFactory(DefaultMediaSourceFactory(DefaultDataSource.Factory(app, http)))
            .setLoadControl(lc)
            .setRenderersFactory(DefaultRenderersFactory(app).setEnableDecoderFallback(true))
            .build()
        p.setWakeMode(C.WAKE_MODE_NETWORK)
        player = p
        return p
    }

    fun release() {
        player?.release()
        player = null
        keepAlive = false
    }
}
