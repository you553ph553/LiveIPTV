package com.liveiptv.app

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.ImageView
import android.widget.Toast
import coil.dispose
import coil.load
import coil.request.CachePolicy

fun Context.dp(v: Int): Int = (v * resources.displayMetrics.density + 0.5f).toInt()

fun Context.toast(msg: String) {
    Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
}

/** Zoom léger quand l'élément prend le focus (style Android TV). À appeler une seule fois par vue. */
fun View.focusAnim(scale: Float = 1.06f) {
    val prev = onFocusChangeListener
    onFocusChangeListener = View.OnFocusChangeListener { v, has ->
        val s = if (has) scale else 1f
        v.animate().scaleX(s).scaleY(s).setDuration(110).start()
        prev?.onFocusChange(v, has)
    }
}

/** cacheOnly = true : pendant le défilement, on n'utilise que le cache (aucun téléchargement). */
fun bindLogo(img: ImageView, url: String?, cacheOnly: Boolean = false) {
    if (Prefs.logos && !url.isNullOrEmpty()) {
        img.load(url) {
            placeholder(R.drawable.ph_logo)
            error(R.drawable.ph_logo)
            size(160, 90)
            if (cacheOnly) networkCachePolicy(CachePolicy.DISABLED)
        }
    } else {
        img.dispose()
        img.setImageResource(R.drawable.ph_logo)
    }
}

fun Activity.playChannels(list: List<Channel>, index: Int, playlistId: String?) {
    if (index < 0 || index >= list.size) return
    Session.channels = list
    Session.playlistId = playlistId
    val i = Intent(this, PlayerActivity::class.java)
    i.putExtra("index", index)
    startActivity(i)
    overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out)
}

fun View.fadeIn(ms: Long = 180) {
    animate().cancel()
    alpha = 0f
    visibility = View.VISIBLE
    animate().alpha(1f).setDuration(ms).start()
}

fun View.fadeOut(ms: Long = 160) {
    animate().cancel()
    animate().alpha(0f).setDuration(ms).withEndAction {
        visibility = View.GONE
        alpha = 1f
    }.start()
}
