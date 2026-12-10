package com.liveiptv.app

import android.app.Activity
import android.app.PictureInPictureParams
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.text.SpannableString
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.util.Rational
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import android.widget.TextView
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.ui.PlayerView
import java.util.Locale

/**
 * Lecteur plein écran.
 * Télécommande :
 *  - CH+ / CH- : changer de chaîne (les flèches NE changent PAS de chaîne)
 *  - flèches / OK : ouvrir le menu, gauche/droite pour choisir, OK pour valider
 *  - boutons colorés : rouge = favori, vert = enregistrer, jaune = multi-écran, bleu = liste
 *  - chiffres : saisir un numéro de chaîne ; touche « dernière chaîne » : retour à la précédente
 */
class PlayerActivity : Activity() {

    private lateinit var playerView: PlayerView
    private lateinit var info: View
    private lateinit var overlay: View
    private lateinit var tvName: TextView
    private lateinit var tvGroup: TextView
    private lateinit var tvRec: TextView
    private lateinit var btnFav: TextView
    private lateinit var btnRec: TextView
    private lateinit var btnPip: TextView
    private lateinit var btnMulti: TextView
    private lateinit var btnList: TextView

    private var index = 0
    private var prevIndex = -1
    private var overlayVisible = false
    private var overlayIdx = 0
    private var swallowBackUp = false
    private var retries = 0
    private var childOpen = false
    private var inPip = false
    private var ready = false
    private var lastZap = 0L
    private var digits = ""
    private var recShown: Boolean? = null
    private val h = Handler(Looper.getMainLooper())
    private val hideOverlay = Runnable { setOverlay(false) }
    private val hideInfo = Runnable { info.fadeOut() }
    private val applyDigits = Runnable {
        val n = digits.toIntOrNull()
        digits = ""
        if (n != null && n >= 1 && n <= Session.channels.size) goTo(n - 1) else showInfo(null, null)
    }
    private val tick = object : Runnable {
        override fun run() {
            updateRec()
            h.postDelayed(this, 1000)
        }
    }

    private val listener = object : Player.Listener {
        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_READY) retries = 0
        }

        override fun onPlayerError(error: PlaybackException) {
            val p = PlayerHolder.player ?: return
            if (retries < 3) {
                retries++
                showInfo("Reconnexion… ($retries/3)", null)
                h.postDelayed({
                    if (!isDestroyed && PlayerHolder.player === p) {
                        p.prepare()
                        p.playWhenReady = true
                    }
                }, 2000)
            } else {
                toast("Lecture impossible : ${error.errorCodeName}")
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Session.channels.isEmpty()) {
            finish()
            return
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContentView(R.layout.activity_player)
        playerView = findViewById(R.id.player)
        playerView.setKeepContentOnPlayerReset(true)
        info = findViewById(R.id.info)
        overlay = findViewById(R.id.overlay)
        tvName = findViewById(R.id.tvName)
        tvGroup = findViewById(R.id.tvGroup)
        tvRec = findViewById(R.id.tvRec)
        btnFav = findViewById(R.id.btnFav)
        btnRec = findViewById(R.id.btnRec)
        btnPip = findViewById(R.id.btnPip)
        btnMulti = findViewById(R.id.btnMulti)
        btnList = findViewById(R.id.btnList)
        index = intent.getIntExtra("index", 0).coerceIn(0, Session.channels.size - 1)

        btnFav.setOnClickListener { toggleFav() }
        btnRec.setOnClickListener { toggleRec() }
        btnPip.setOnClickListener {
            setOverlay(false)
            if (!enterPip()) toast("Picture-in-Picture non disponible sur cet appareil")
        }
        btnMulti.setOnClickListener { openMulti() }
        btnList.setOnClickListener { openList() }
        ready = true
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (!ready || Session.channels.isEmpty()) return
        index = intent.getIntExtra("index", 0).coerceIn(0, Session.channels.size - 1)
        playCurrent()
    }

    override fun onStart() {
        super.onStart()
        if (!ready) return
        childOpen = false
        val p = PlayerHolder.get(this)
        p.addListener(listener)
        playerView.player = p
        p.trackSelectionParameters = p.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, false)
            .build()
        val ch = Session.channels[index]
        val cur = p.currentMediaItem?.localConfiguration?.uri?.toString()
        if (cur != ch.url || p.playbackState == Player.STATE_IDLE || p.playbackState == Player.STATE_ENDED) {
            playCurrent()
        } else {
            p.playWhenReady = true
            showInfo(null, null)
            refreshButtons()
        }
        PlayerHolder.keepAlive = Prefs.bgAudio
        Keeper.update(this)
        h.post(tick)
    }

    override fun onStop() {
        super.onStop()
        h.removeCallbacks(tick)
        if (!ready) return
        playerView.player = null
        val p = PlayerHolder.player ?: return
        p.removeListener(listener)
        val pipDismissed = Build.VERSION.SDK_INT >= 26 && isInPictureInPictureMode
        when {
            pipDismissed -> {
                PlayerHolder.release()
                Keeper.stopIfIdle(this)
                finish()
            }
            childOpen -> p.pause()
            isFinishing -> {
                // libéré dans onDestroy
            }
            Prefs.bgAudio -> {
                // on garde seulement le son : le décodage vidéo est coupé (économie de RAM / CPU)
                p.trackSelectionParameters = p.trackSelectionParameters.buildUpon()
                    .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, true)
                    .build()
            }
            else -> {
                PlayerHolder.release()
                Keeper.stopIfIdle(this)
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        h.removeCallbacksAndMessages(null)
        if (isFinishing && ready) {
            PlayerHolder.release()
            Keeper.stopIfIdle(this)
        }
    }

    override fun finish() {
        super.finish()
        overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out)
    }

    // ---------- Lecture ----------

    private fun playCurrent() {
        val p = PlayerHolder.get(this)
        val ch = Session.channels[index]
        retries = 0
        p.setMediaItem(MediaItem.fromUri(ch.url))
        p.prepare()
        p.playWhenReady = true
        if (!ch.isFile) {
            Repo.addRecent(ch, Session.playlistId)
            Repo.setLast(ch, Session.playlistId)
        }
        showInfo(null, null)
        refreshButtons()
    }

    private fun goTo(i: Int) {
        val n = Session.channels.size
        if (n == 0) return
        val t = ((i % n) + n) % n
        if (t != index) {
            prevIndex = index
            index = t
        }
        playCurrent()
    }

    private fun zap(d: Int) {
        if (Session.channels.size < 2) return
        val now = SystemClock.uptimeMillis()
        if (now - lastZap < 220) return
        lastZap = now
        goTo(index + d)
    }

    private fun onDigit(d: Int) {
        if (Session.channels.size < 2) return
        if (digits.length >= 4) digits = ""
        digits += d.toString()
        val target = Session.channels.getOrNull(digits.toInt() - 1)
        showInfo("Chaîne $digits", target?.name ?: "Numéro inconnu")
        h.removeCallbacks(applyDigits)
        h.postDelayed(applyDigits, 1500)
    }

    private fun showInfo(text: String?, sub: String?) {
        val ch = Session.channels[index]
        tvName.text = text ?: "${index + 1}. ${ch.name}"
        tvGroup.text = sub ?: (if (text != null) ch.name else ch.group)
        if (info.visibility != View.VISIBLE) info.fadeIn() else info.alpha = 1f
        h.removeCallbacks(hideInfo)
        h.postDelayed(hideInfo, 4000)
    }

    // ---------- Boutons du menu ----------

    private fun label(btn: TextView, color: Int, text: String) {
        val s = SpannableString("● $text")
        s.setSpan(ForegroundColorSpan(color), 0, 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        btn.text = s
    }

    private fun refreshButtons() {
        val ch = Session.channels[index]
        val file = ch.isFile
        btnFav.visibility = if (file) View.GONE else View.VISIBLE
        btnRec.visibility = if (file) View.GONE else View.VISIBLE
        btnMulti.visibility = if (file) View.GONE else View.VISIBLE
        btnList.visibility = if (file) View.GONE else View.VISIBLE
        val fav = Repo.isFav(ch.url)
        label(btnFav, Color.parseColor("#F28B82"), if (fav) "Retirer" else "Favori")
        btnFav.setCompoundDrawablesWithIntrinsicBounds(0, if (fav) R.drawable.ic_star else R.drawable.ic_star_border, 0, 0)
        label(btnMulti, Color.parseColor("#FDD663"), "Multi-écran")
        label(btnList, Color.parseColor("#8AB4F8"), "Liste")
        btnPip.visibility = if (pipSupported()) View.VISIBLE else View.GONE
        recShown = null
        updateRec()
    }

    private fun overlayButtons(): List<TextView> =
        listOf(btnFav, btnRec, btnPip, btnMulti, btnList).filter { it.visibility == View.VISIBLE }

    private fun highlight() {
        val l = overlayButtons()
        if (l.isEmpty()) return
        overlayIdx = overlayIdx.coerceIn(0, l.size - 1)
        for (i in l.indices) l[i].isSelected = i == overlayIdx
        l[overlayIdx].requestFocus()
    }

    private fun moveOverlay(d: Int) {
        val l = overlayButtons()
        if (l.isEmpty()) return
        overlayIdx = (overlayIdx + d).coerceIn(0, l.size - 1)
        highlight()
        scheduleHideOverlay()
    }

    private fun toggleFav() {
        val ch = Session.channels[index]
        if (ch.isFile) return
        val now = Repo.toggleFav(ch, Session.playlistId)
        toast(if (now) "Ajoutée aux favoris" else "Retirée des favoris")
        refreshButtons()
        if (overlayVisible) scheduleHideOverlay()
    }

    private fun openMulti() {
        if (Session.channels[index].isFile) return
        setOverlay(false)
        MultiLauncher.ask(this, index) { childOpen = true }
    }

    private fun openList() {
        if (Session.channels[index].isFile) return
        setOverlay(false)
        Picker.show(this) { ch ->
            val i = Session.channels.indexOfFirst { it.url == ch.url }
            if (i >= 0) goTo(i)
        }
    }

    // ---------- Enregistrement ----------

    private fun toggleRec() {
        val ch = Session.channels[index]
        if (ch.isFile) return
        val r = Recorder.current
        if (r != null && r.running) {
            Recorder.stop()
            toast("Enregistrement arrêté — fichier conservé")
        } else {
            val rec = Recorder.start(this, ch)
            if (rec == null) {
                toast("Impossible de démarrer l'enregistrement")
            } else {
                Keeper.update(this)
                toast("Enregistrement démarré")
            }
        }
        updateRec()
        if (overlayVisible) scheduleHideOverlay()
    }

    private fun updateRec() {
        if (!::tvRec.isInitialized) return
        val r = Recorder.current
        val recording = r != null && r.running
        if (recording && r != null) {
            val s = (System.currentTimeMillis() - r.startedAt) / 1000
            tvRec.text = String.format(Locale.US, "REC %02d:%02d", s / 60, s % 60)
            tvRec.visibility = View.VISIBLE
        } else {
            tvRec.visibility = View.GONE
            if (r != null && !r.reported) {
                r.reported = true
                val e = r.error
                if (e != null) toast("Enregistrement interrompu : $e") else toast("Enregistrement terminé")
            }
        }
        if (recShown != recording) {
            recShown = recording
            label(btnRec, Color.parseColor("#81C995"), if (recording) "Arrêter" else "Enregistrer")
        }
    }

    // ---------- PIP ----------

    private fun pipSupported(): Boolean =
        Build.VERSION.SDK_INT >= 26 && packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)

    private fun enterPip(): Boolean {
        if (!pipSupported()) return false
        return try {
            val params = PictureInPictureParams.Builder().setAspectRatio(Rational(16, 9)).build()
            enterPictureInPictureMode(params)
        } catch (e: Exception) {
            false
        }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (Prefs.pip && !childOpen) {
            val p = PlayerHolder.player
            if (p != null && p.playWhenReady) enterPip()
        }
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        inPip = isInPictureInPictureMode
        if (inPip) {
            setOverlay(false)
            info.visibility = View.GONE
        }
    }

    // ---------- Menu de lecture ----------

    private fun setOverlay(show: Boolean) {
        if (show == overlayVisible && (!show || overlay.visibility == View.VISIBLE)) return
        overlayVisible = show
        h.removeCallbacks(hideOverlay)
        if (show) {
            refreshButtons()
            overlayIdx = 0
            overlay.fadeIn(180)
            highlight()
            scheduleHideOverlay()
        } else {
            for (b in listOf(btnFav, btnRec, btnPip, btnMulti, btnList)) b.isSelected = false
            overlay.fadeOut(150)
        }
    }

    private fun scheduleHideOverlay() {
        h.removeCallbacks(hideOverlay)
        h.postDelayed(hideOverlay, 7000)
    }

    override fun dispatchKeyEvent(e: KeyEvent): Boolean {
        if (e.keyCode == KeyEvent.KEYCODE_BACK && e.action == KeyEvent.ACTION_UP && swallowBackUp) {
            swallowBackUp = false
            return true
        }
        if (inPip || !ready) return super.dispatchKeyEvent(e)
        if (e.action != KeyEvent.ACTION_DOWN) return super.dispatchKeyEvent(e)
        val k = e.keyCode
        val first = e.repeatCount == 0

        // Touches de chaîne : les SEULES qui zappent
        when (k) {
            KeyEvent.KEYCODE_CHANNEL_UP -> {
                zap(1)
                return true
            }
            KeyEvent.KEYCODE_CHANNEL_DOWN -> {
                zap(-1)
                return true
            }
            KeyEvent.KEYCODE_LAST_CHANNEL -> {
                if (first && prevIndex >= 0) goTo(prevIndex)
                return true
            }
        }
        // Boutons colorés
        when (k) {
            KeyEvent.KEYCODE_PROG_RED -> {
                if (first) toggleFav()
                return true
            }
            KeyEvent.KEYCODE_PROG_GREEN -> {
                if (first) toggleRec()
                return true
            }
            KeyEvent.KEYCODE_PROG_YELLOW -> {
                if (first) openMulti()
                return true
            }
            KeyEvent.KEYCODE_PROG_BLUE -> {
                if (first) openList()
                return true
            }
        }
        // Chiffres : saisie d'un numéro de chaîne
        if (k >= KeyEvent.KEYCODE_0 && k <= KeyEvent.KEYCODE_9) {
            if (first) onDigit(k - KeyEvent.KEYCODE_0)
            return true
        }
        // Pause / lecture
        if (k == KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE || k == KeyEvent.KEYCODE_MEDIA_PLAY || k == KeyEvent.KEYCODE_MEDIA_PAUSE) {
            val p = PlayerHolder.player
            if (p != null && first) {
                val play = if (k == KeyEvent.KEYCODE_MEDIA_PLAY) true else if (k == KeyEvent.KEYCODE_MEDIA_PAUSE) false else !p.playWhenReady
                p.playWhenReady = play
                showInfo(if (play) "Lecture" else "Pause", null)
            }
            return true
        }

        if (!overlayVisible) {
            when (k) {
                KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER,
                KeyEvent.KEYCODE_MENU, KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT,
                KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN -> {
                    if (first) setOverlay(true)
                    return true
                }
            }
        } else {
            when (k) {
                KeyEvent.KEYCODE_DPAD_LEFT -> {
                    moveOverlay(-1)
                    return true
                }
                KeyEvent.KEYCODE_DPAD_RIGHT -> {
                    moveOverlay(1)
                    return true
                }
                KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN -> {
                    scheduleHideOverlay()
                    return true
                }
                KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER -> {
                    if (first) {
                        val l = overlayButtons()
                        if (l.isNotEmpty()) l[overlayIdx.coerceIn(0, l.size - 1)].performClick()
                    }
                    return true
                }
                KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_MENU -> {
                    setOverlay(false)
                    swallowBackUp = k == KeyEvent.KEYCODE_BACK
                    return true
                }
            }
        }
        return super.dispatchKeyEvent(e)
    }
}
