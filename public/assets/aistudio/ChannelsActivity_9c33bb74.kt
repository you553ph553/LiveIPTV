package com.liveiptv.app

import android.app.Activity
import android.app.AlertDialog
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.TextView
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import java.util.concurrent.Executors

/** Liste des chaînes d'une playlist (catégories à gauche) ou des favoris. */
class ChannelsActivity : Activity() {

    private var mode = "playlist"
    private var playlist: Playlist? = null
    private var all: List<Channel> = emptyList()
    private var shown: List<Channel> = emptyList()
    private var cats: List<Cat> = emptyList()
    private var catIndex = 0
    private var query = ""
    private var initialFocusDone = false
    private lateinit var adapter: ChannelAdapter
    private lateinit var catAdapter: CatAdapter
    private lateinit var titleView: TextView
    private lateinit var count: TextView
    private lateinit var list: RecyclerView
    private val io = Executors.newSingleThreadExecutor()
    private val ui = Handler(Looper.getMainLooper())
    private val filterRun = Runnable { applyFilter() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_channels)
        mode = intent.getStringExtra("mode") ?: "playlist"
        if (mode == "playlist") {
            val id = intent.getStringExtra("id")
            playlist = Repo.playlists.firstOrNull { it.id == id }
            if (playlist == null) {
                finish()
                return
            }
        }
        findViewById<FrameLayout>(R.id.topContainer).addView(TopBar.build(this, if (mode == "favorites") 1 else -1))
        titleView = findViewById(R.id.title)
        count = findViewById(R.id.count)
        list = findViewById(R.id.list)

        titleView.text = when (mode) {
            "favorites" -> "Favoris"
            else -> playlist?.name ?: ""
        }

        adapter = ChannelAdapter(
            onClick = { pos, _ -> play(pos) },
            onLong = { c -> options(c) }
        )
        list.layoutManager = LinearLayoutManager(this)
        list.adapter = adapter
        list.setHasFixedSize(true)
        list.itemAnimator = null
        list.setItemViewCacheSize(10)
        list.addOnScrollListener(object : RecyclerView.OnScrollListener() {
            override fun onScrollStateChanged(rv: RecyclerView, newState: Int) {
                val s = newState != RecyclerView.SCROLL_STATE_IDLE
                if (adapter.scrolling != s) {
                    adapter.scrolling = s
                    if (!s) {
                        val lm = rv.layoutManager as LinearLayoutManager
                        val f = lm.findFirstVisibleItemPosition()
                        val l = lm.findLastVisibleItemPosition()
                        if (f >= 0 && l >= f) adapter.notifyItemRangeChanged(f, l - f + 1)
                    }
                }
            }
        })

        val catsView = findViewById<RecyclerView>(R.id.cats)
        if (mode == "playlist") {
            catAdapter = CatAdapter { idx ->
                catIndex = idx
                applyFilter()
            }
            catsView.layoutManager = LinearLayoutManager(this)
            catsView.adapter = catAdapter
            catsView.setHasFixedSize(true)
            catsView.itemAnimator = null
        } else {
            catsView.visibility = View.GONE
        }

        findViewById<EditText>(R.id.search).addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, c: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, c: Int) {}
            override fun afterTextChanged(s: Editable?) {
                query = s?.toString()?.trim()?.lowercase() ?: ""
                ui.removeCallbacks(filterRun)
                ui.postDelayed(filterRun, 220)
            }
        })

        load()
    }

    override fun onResume() {
        super.onResume()
        // les favoris ont pu changer pendant la lecture
        if (mode == "favorites" && ::adapter.isInitialized) {
            all = Repo.favorites.toList()
            applyFilter()
        } else if (::adapter.isInitialized) {
            adapter.notifyDataSetChanged()
        }
    }

    private fun load() {
        count.text = "Chargement…"
        io.execute {
            try {
                val pl = playlist
                val result: List<Channel> = when {
                    mode == "favorites" -> Repo.favorites.toList()
                    pl != null -> {
                        val f = Repo.file(pl)
                        val url = pl.url
                        if (url != null && !f.exists()) {
                            runOnUiThread { count.text = "Téléchargement…" }
                            Net.download(url, f)
                            Repo.invalidate(pl)
                        }
                        Repo.channels(pl)
                    }
                    else -> emptyList()
                }
                runOnUiThread {
                    if (!isDestroyed) {
                        all = result
                        buildCats()
                        applyFilter()
                    }
                }
            } catch (e: Exception) {
                runOnUiThread {
                    count.text = "Échec : ${e.message}"
                }
            }
        }
    }

    private fun buildCats() {
        if (mode != "playlist") return
        val groups = all.groupingBy { it.group }.eachCount().toSortedMap()
        val out = ArrayList<Cat>()
        out.add(Cat("Toutes les chaînes", all.size, 0, null))
        out.add(Cat("Favoris", all.count { Repo.isFav(it.url) }, 1, null))
        for ((g, n) in groups) out.add(Cat(g, n, 2, g))
        cats = out
        catIndex = 0
        catAdapter.selected = 0
        catAdapter.submit(out)
    }

    private fun applyFilter() {
        val q = query
        val cat: Cat? = if (mode == "playlist" && catIndex in cats.indices) cats[catIndex] else null
        val res = ArrayList<Channel>()
        for (c in all) {
            if (cat != null) {
                if (cat.kind == 2 && c.group != cat.group) continue
                if (cat.kind == 1 && !Repo.isFav(c.url)) continue
            }
            if (q.isNotEmpty() && !c.name.contains(q, ignoreCase = true)) continue
            res.add(c)
        }
        shown = res
        adapter.submit(res)
        count.text = if (res.size == all.size) "${res.size} chaînes" else "${res.size} sur ${all.size} chaînes"
        if (!initialFocusDone && res.isNotEmpty()) {
            initialFocusDone = true
            val lastUrl = Repo.lastChannel()?.url
            val pos = if (lastUrl == null) -1 else res.indexOfFirst { it.url == lastUrl }
            val target = if (pos >= 0) pos else 0
            (list.layoutManager as LinearLayoutManager).scrollToPositionWithOffset(target, dp(140))
            list.post { list.findViewHolderForAdapterPosition(target)?.itemView?.requestFocus() }
        }
    }

    private fun play(position: Int) {
        playChannels(shown, position, playlist?.id)
    }

    private fun options(c: Channel) {
        val fav = Repo.isFav(c.url)
        val items = arrayOf("Lire", if (fav) "Retirer des favoris" else "Ajouter aux favoris", "Enregistrer")
        AlertDialog.Builder(this)
            .setTitle(c.name)
            .setItems(items) { _, i ->
                when (i) {
                    0 -> play(shown.indexOf(c))
                    1 -> {
                        val now = Repo.toggleFav(c, playlist?.id)
                        toast(if (now) "Ajoutée aux favoris" else "Retirée des favoris")
                        if (mode == "favorites") {
                            all = Repo.favorites.toList()
                            applyFilter()
                        } else {
                            adapter.notifyDataSetChanged()
                            if (cats.isNotEmpty()) buildCatsKeepSelection()
                        }
                    }
                    2 -> {
                        if (Recorder.isActive) {
                            toast("Un enregistrement est déjà en cours")
                        } else {
                            val r = Recorder.start(this, c)
                            if (r != null) {
                                Keeper.update(this)
                                toast("Enregistrement de « ${c.name} » démarré")
                            }
                        }
                    }
                }
            }
            .show()
    }

    private fun buildCatsKeepSelection() {
        val keep = catIndex
        buildCats()
        if (keep in cats.indices) {
            catIndex = keep
            catAdapter.selected = keep
            catAdapter.notifyDataSetChanged()
        }
    }
}
