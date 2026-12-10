package com.liveiptv.app

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.media3.common.MediaItem
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView

/** Une fenêtre du multi-écran : un lecteur indépendant. */
class Cell(ctx: Context, private val maxW: Int, private val maxH: Int) : FrameLayout(ctx) {
    var channel: Channel? = null
    var index = -1
    var player: ExoPlayer? = null
    private val pv = PlayerView(ctx)
    private val label = TextView(ctx)
    private val hint = TextView(ctx)
    private val border = GradientDrawable()

    init {
        setBackgroundColor(Color.parseColor("#101216"))
        isFocusable = true
        isClickable = true

        pv.useController = false
        pv.resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
        addView(pv, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))

        hint.text = "OK : choisir une chaîne"
        hint.setTextColor(Color.parseColor("#9AA0A6"))
        hint.textSize = 18f
        hint.gravity = Gravity.CENTER
        addView(hint, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))

        label.setTextColor(Color.WHITE)
        label.textSize = 15f
        label.setBackgroundColor(Color.parseColor("#99000000"))
        label.setPadding(context.dp(10), context.dp(4), context.dp(10), context.dp(4))
        label.visibility = View.GONE
        val lp = FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT)
        lp.gravity = Gravity.BOTTOM or Gravity.START
        lp.setMargins(context.dp(8), context.dp(8), context.dp(8), context.dp(8))
        addView(label, lp)

        border.setStroke(context.dp(4), Color.WHITE)
        border.setColor(Color.TRANSPARENT)
    }

    fun setFocusedLook(f: Boolean) {
        foreground = if (f) border else null
    }

    private fun create(): ExoPlayer {
        val http = DefaultHttpDataSource.Factory()
            .setAllowCrossProtocolRedirects(true)
            .setUserAgent("Live IPTV/1.0")
        val lc = DefaultLoadControl.Builder()
            .setBufferDurationsMs(1500, 5000, 700, 1200)
            .setTargetBufferBytes(6 * 1024 * 1024)
            .setPrioritizeTimeOverSizeThresholds(false)
            .setBackBuffer(0, false)
            .build()
        val p = ExoPlayer.Builder(context)
            .setMediaSourceFactory(DefaultMediaSourceFactory(DefaultDataSource.Factory(context, http)))
            .setLoadControl(lc)
            .setRenderersFactory(DefaultRenderersFactory(context).setEnableDecoderFallback(true))
            .build()
        // qualité limitée (moins de RAM / CPU) pour que plusieurs flux restent fluides
        p.trackSelectionParameters = p.trackSelectionParameters.buildUpon().setMaxVideoSize(maxW, maxH).build()
        return p
    }

    fun play(ch: Channel) {
        channel = ch
        hint.visibility = View.GONE
        label.text = ch.name
        label.visibility = View.VISIBLE
        var p = player
        if (p == null) {
            p = create()
            player = p
            pv.player = p
        }
        p.setMediaItem(MediaItem.fromUri(ch.url))
        p.prepare()
        p.playWhenReady = true
    }

    fun clear() {
        release()
        channel = null
        hint.visibility = View.VISIBLE
        label.visibility = View.GONE
    }

    fun release() {
        pv.player = null
        player?.release()
        player = null
    }

    fun setAudio(on: Boolean) {
        player?.volume = if (on) 1f else 0f
    }
}

class MultiViewActivity : Activity() {

    private val cells = ArrayList<Cell>()
    private var audioCell: Cell? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val count = intent.getIntExtra("count", 2).coerceIn(2, 4)

        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.setBackgroundColor(Color.BLACK)

        val layout: IntArray = when (count) {
            2 -> intArrayOf(2)
            3 -> intArrayOf(2, 1)
            else -> intArrayOf(2, 2)
        }
        for (n in layout) {
            val row = LinearLayout(this)
            row.orientation = LinearLayout.HORIZONTAL
            for (k in 0 until n) {
                val cell = if (count >= 3) Cell(this, 640, 360) else Cell(this, 960, 540)
                cell.setOnFocusChangeListener { _, has ->
                    cell.setFocusedLook(has)
                    if (has) {
                        audioCell = cell
                        applyAudio()
                    }
                }
                cell.setOnClickListener { choose(cell) }
                cell.setOnLongClickListener {
                    options(cell)
                    true
                }
                val lp = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f)
                lp.setMargins(dp(2), dp(2), dp(2), dp(2))
                row.addView(cell, lp)
                cells.add(cell)
            }
            root.addView(row, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        }
        setContentView(root)

        val first = intent.getIntExtra("first", -1)
        if (first >= 0 && first < Session.channels.size) {
            cells[0].channel = Session.channels[first]
            cells[0].index = first
        }
        audioCell = cells[0]
        cells[0].requestFocus()
        toast("OK : choisir une chaîne • appui long : options • le son suit la fenêtre sélectionnée")
    }

    override fun onStart() {
        super.onStart()
        for (c in cells) {
            val ch = c.channel
            if (ch != null) c.play(ch)
        }
        applyAudio()
    }

    override fun onStop() {
        super.onStop()
        for (c in cells) c.release()
    }

    /** CH+ / CH- changent la chaîne de la fenêtre sélectionnée. */
    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if (keyCode == KeyEvent.KEYCODE_CHANNEL_UP || keyCode == KeyEvent.KEYCODE_CHANNEL_DOWN) {
            val cell = audioCell
            val list = Session.channels
            if (cell != null && list.isNotEmpty()) {
                val d = if (keyCode == KeyEvent.KEYCODE_CHANNEL_UP) 1 else -1
                val n = (((cell.index + d) % list.size) + list.size) % list.size
                cell.index = n
                cell.play(list[n])
                applyAudio()
            }
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    private fun applyAudio() {
        for (c in cells) c.setAudio(c === audioCell)
    }

    private fun choose(cell: Cell) {
        Picker.show(this) { ch ->
            cell.index = Session.channels.indexOfFirst { it.url == ch.url }
            cell.play(ch)
            audioCell = cell
            applyAudio()
        }
    }

    private fun options(cell: Cell) {
        val ch = cell.channel
        val items = arrayOf("Choisir une chaîne", "Activer le son", "Retirer la chaîne", "Plein écran")
        AlertDialog.Builder(this)
            .setTitle(ch?.name ?: "Fenêtre vide")
            .setItems(items) { _, i ->
                when (i) {
                    0 -> choose(cell)
                    1 -> {
                        audioCell = cell
                        applyAudio()
                    }
                    2 -> cell.clear()
                    3 -> if (ch != null) {
                        Session.channels = listOf(ch)
                        Session.playlistId = ch.pl
                        playChannels(Session.channels, 0, ch.pl)
                        finish()
                    }
                }
            }
            .show()
    }
}
