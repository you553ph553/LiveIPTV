package com.liveiptv.app

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.graphics.Typeface
import android.view.Gravity
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextClock
import android.widget.TextView
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView

/** Barre de navigation supérieure façon Android TV. */
object TopBar {
    private val tabs = arrayOf("Accueil", "Favoris", "Multi-écran", "Enregistrements", "Réglages")

    fun build(a: Activity, current: Int): View {
        val bar = LinearLayout(a)
        bar.orientation = LinearLayout.HORIZONTAL
        bar.gravity = Gravity.CENTER_VERTICAL
        bar.clipChildren = false
        bar.setPadding(a.dp(48), a.dp(20), a.dp(48), a.dp(12))

        val icon = ImageView(a)
        icon.setImageResource(R.mipmap.ic_launcher)
        bar.addView(icon, LinearLayout.LayoutParams(a.dp(38), a.dp(38)))

        val title = TextView(a)
        title.text = "Live IPTV"
        title.textSize = 20f
        title.setTextColor(0xFFE8EAED.toInt())
        title.typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        val tlp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        tlp.marginStart = a.dp(12)
        bar.addView(title, tlp)

        bar.addView(View(a), LinearLayout.LayoutParams(0, 1, 1f))

        for (i in tabs.indices) {
            val t = TextView(a)
            t.text = tabs[i]
            t.textSize = 17f
            t.setTextColor(a.getColorStateList(R.color.on_fill))
            t.setBackgroundResource(R.drawable.pill_bg)
            t.setPadding(a.dp(20), a.dp(9), a.dp(20), a.dp(9))
            t.isFocusable = true
            t.isClickable = true
            t.isSelected = i == current
            t.setOnClickListener { go(a, i, current) }
            t.focusAnim(1.05f)
            val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            lp.marginStart = a.dp(6)
            bar.addView(t, lp)
        }

        bar.addView(View(a), LinearLayout.LayoutParams(0, 1, 1f))

        val clock = TextClock(a)
        clock.format24Hour = "HH:mm"
        clock.format12Hour = "HH:mm"
        clock.textSize = 20f
        clock.setTextColor(0xFFE8EAED.toInt())
        bar.addView(clock)
        return bar
    }

    private fun go(a: Activity, idx: Int, current: Int) {
        if (idx == current) return
        val isHome = a is MainActivity
        when (idx) {
            0 -> {
                if (!isHome) a.finish()
            }
            1 -> {
                val i = Intent(a, ChannelsActivity::class.java)
                i.putExtra("mode", "favorites")
                a.startActivity(i)
                if (!isHome) a.finish()
            }
            2 -> MultiLauncher.ask(a, -1)
            3 -> {
                a.startActivity(Intent(a, RecordingsActivity::class.java))
                if (!isHome) a.finish()
            }
            4 -> {
                a.startActivity(Intent(a, SettingsActivity::class.java))
                if (!isHome) a.finish()
            }
        }
    }
}

object MultiLauncher {
    fun ask(a: Activity, first: Int, before: () -> Unit = {}) {
        ensureSource(a) {
            val opts = arrayOf("2 fenêtres (côte à côte)", "3 fenêtres", "4 fenêtres (2 × 2)")
            AlertDialog.Builder(a)
                .setTitle("Multi-écran")
                .setItems(opts) { _, i ->
                    val intent = Intent(a, MultiViewActivity::class.java)
                    intent.putExtra("count", i + 2)
                    intent.putExtra("first", first)
                    Prefs.multiCount = i + 2
                    before()
                    a.startActivity(intent)
                }
                .show()
        }
    }

    private fun ensureSource(a: Activity, then: () -> Unit) {
        if (Session.channels.isNotEmpty()) {
            then()
            return
        }
        Thread {
            val pl = Repo.lastPlaylist()
            val list = if (pl != null) Repo.channels(pl) else Repo.favorites.toList()
            a.runOnUiThread {
                if (list.isEmpty()) {
                    a.toast("Ajoutez d'abord une liste ou des favoris")
                } else {
                    Session.channels = list
                    Session.playlistId = pl?.id
                    then()
                }
            }
        }.start()
    }
}

/** Fenêtre de choix d'une chaîne avec recherche. */
object Picker {
    fun show(a: Activity, onPick: (Channel) -> Unit) {
        val source: List<Channel> = when {
            Session.channels.isNotEmpty() -> Session.channels
            Repo.favorites.isNotEmpty() -> Repo.favorites.toList()
            else -> Repo.recents.toList()
        }
        if (source.isEmpty()) {
            a.toast("Aucune chaîne disponible")
            return
        }
        val box = LinearLayout(a)
        box.orientation = LinearLayout.VERTICAL
        box.setPadding(a.dp(20), a.dp(16), a.dp(20), a.dp(8))

        val search = android.widget.EditText(a)
        search.hint = "Rechercher une chaîne"
        search.setSingleLine()
        search.setTextColor(0xFFFFFFFF.toInt())
        search.setHintTextColor(0xFF80868B.toInt())
        box.addView(search)

        lateinit var dlg: AlertDialog
        val adapter = ChannelAdapter({ _, c ->
            dlg.dismiss()
            onPick(c)
        })
        val list = RecyclerView(a)
        list.layoutManager = LinearLayoutManager(a)
        list.adapter = adapter
        list.itemAnimator = null
        box.addView(list, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, a.dp(380)))
        adapter.submit(source)

        search.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, st: Int, c: Int, af: Int) {}
            override fun onTextChanged(s: CharSequence?, st: Int, b: Int, c: Int) {}
            override fun afterTextChanged(s: android.text.Editable?) {
                val q = s?.toString()?.trim()?.lowercase() ?: ""
                adapter.submit(if (q.isEmpty()) source else source.filter { it.name.contains(q, ignoreCase = true) })
            }
        })

        dlg = AlertDialog.Builder(a).setTitle("Choisir une chaîne").setView(box).create()
        dlg.show()
        dlg.window?.setLayout(a.dp(760), android.view.ViewGroup.LayoutParams.WRAP_CONTENT)
    }
}
