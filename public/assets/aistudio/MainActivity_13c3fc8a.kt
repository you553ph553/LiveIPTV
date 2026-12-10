package com.liveiptv.app

import android.app.Activity
import android.app.AlertDialog
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.text.InputType
import android.view.View
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import java.util.UUID
import java.util.concurrent.Executors

class MainActivity : Activity() {

    private lateinit var rows: LinearLayout
    private lateinit var heroLogo: ImageView
    private lateinit var heroKicker: TextView
    private lateinit var heroTitle: TextView
    private lateinit var heroSub: TextView
    private lateinit var heroBtn: TextView
    private val io = Executors.newSingleThreadExecutor()
    private var childLaunched = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        findViewById<FrameLayout>(R.id.topContainer).addView(TopBar.build(this, 0))
        rows = findViewById(R.id.rows)
        heroLogo = findViewById(R.id.heroLogo)
        heroKicker = findViewById(R.id.heroKicker)
        heroTitle = findViewById(R.id.heroTitle)
        heroSub = findViewById(R.id.heroSub)
        heroBtn = findViewById(R.id.heroBtn)
        heroBtn.focusAnim(1.05f)

        // Lancement depuis le lanceur Android TV : on reprend la dernière chaîne.
        if (savedInstanceState == null && intent?.action == Intent.ACTION_MAIN) resumeLast()
    }

    /** Retour dans l'application depuis l'extérieur (bouton Accueil puis réouverture). */
    override fun onRestart() {
        super.onRestart()
        val fromChild = childLaunched
        childLaunched = false
        if (!fromChild) resumeLast()
    }

    override fun startActivityForResult(intent: Intent, requestCode: Int, options: Bundle?) {
        childLaunched = true
        super.startActivityForResult(intent, requestCode, options)
    }

    private fun resumeLast() {
        if (!Prefs.resumeLast) return
        val last = Repo.lastChannel() ?: return
        toast("Reprise : ${last.name}")
        startChannel(last)
    }

    override fun onResume() {
        super.onResume()
        buildHome()
    }

    // ---------- Accueil ----------

    private fun buildHome() {
        rows.removeAllViews()

        val last = Repo.lastChannel()
        if (last != null) {
            heroKicker.text = "REPRENDRE LA LECTURE"
            heroTitle.text = last.name
            heroSub.text = last.group
            heroBtn.text = "Lire"
            bindLogo(heroLogo, last.logo)
            heroBtn.setOnClickListener { startChannel(last) }
        } else {
            heroKicker.text = "BIENVENUE"
            heroTitle.text = "Ajoutez votre première liste m3u"
            heroSub.text = "Par adresse (URL) ou depuis un fichier"
            heroBtn.text = "Ajouter"
            heroLogo.setImageResource(R.drawable.ph_logo)
            heroBtn.setOnClickListener { askUrl() }
        }

        if (Repo.favorites.isNotEmpty()) {
            val adapter = CardAdapter({ item ->
                val c = item.payload as Channel
                val list = Repo.favorites.toList()
                playChannels(list, list.indexOfFirst { it.url == c.url }, c.pl)
            })
            adapter.submit(Repo.favorites.map { CardItem(it.name, it.group, it.logo, R.drawable.ph_logo, it) })
            addRow("Favoris", adapter)
        }

        if (Repo.recents.isNotEmpty()) {
            val adapter = CardAdapter({ item ->
                val c = item.payload as Channel
                startChannel(c)
            })
            adapter.submit(Repo.recents.map { CardItem(it.name, it.group, it.logo, R.drawable.ph_logo, it) })
            addRow("Récemment regardées", adapter)
        }

        val listAdapter = CardAdapter(
            onClick = { item ->
                when (val p = item.payload) {
                    is Playlist -> openPlaylist(p)
                    "add_url" -> askUrl()
                    "add_file" -> pickFile()
                    else -> {}
                }
            },
            onLong = { item ->
                val p = item.payload
                if (p is Playlist) showOptions(p)
            }
        )
        val cards = ArrayList<CardItem>()
        for (p in Repo.playlists) {
            val n = Repo.peekCount(p)
            val kind = if (p.url != null) "Adresse" else "Fichier"
            cards.add(CardItem(p.name, if (n != null) "$kind • $n chaînes" else kind, null, R.drawable.ic_tv, p))
        }
        cards.add(CardItem("Ajouter une adresse", "URL m3u", null, R.drawable.ic_add, "add_url"))
        cards.add(CardItem("Ajouter un fichier", "Fichier .m3u", null, R.drawable.ic_folder, "add_file"))
        listAdapter.submit(cards)
        addRow("Mes listes", listAdapter)

        heroBtn.post { if (currentFocus == null) heroBtn.requestFocus() }
    }

    private fun addRow(label: String, adapter: CardAdapter) {
        val v = layoutInflater.inflate(R.layout.view_row, rows, false)
        v.findViewById<TextView>(R.id.rowLabel).text = label
        val rv = v.findViewById<RecyclerView>(R.id.rowList)
        rv.layoutManager = LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false)
        rv.adapter = adapter
        rows.addView(v)
    }

    private fun openPlaylist(p: Playlist) {
        val i = Intent(this, ChannelsActivity::class.java)
        i.putExtra("mode", "playlist")
        i.putExtra("id", p.id)
        startActivity(i)
    }

    /** Lance une chaîne en retrouvant sa liste d'origine pour pouvoir zapper. */
    private fun startChannel(ch: Channel) {
        io.execute {
            val pl = Repo.playlists.firstOrNull { it.id == ch.pl }
            var list: List<Channel> = if (pl != null) Repo.channels(pl) else emptyList()
            var idx = list.indexOfFirst { it.url == ch.url }
            if (idx < 0) {
                list = listOf(ch)
                idx = 0
            }
            val finalList = list
            val finalIdx = idx
            runOnUiThread {
                if (!isDestroyed) playChannels(finalList, finalIdx, pl?.id)
            }
        }
    }

    // ---------- Ajout par adresse ----------

    private fun askUrl() {
        val box = LinearLayout(this)
        box.orientation = LinearLayout.VERTICAL
        box.setPadding(dp(24), dp(12), dp(24), 0)
        val name = EditText(this)
        name.hint = "Nom de la liste"
        name.setSingleLine()
        val url = EditText(this)
        url.hint = "http://exemple.com/liste.m3u"
        url.setSingleLine()
        url.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
        box.addView(name)
        box.addView(url)

        AlertDialog.Builder(this)
            .setTitle("Ajouter une adresse m3u")
            .setView(box)
            .setPositiveButton("Ajouter") { _, _ ->
                val u = url.text.toString().trim()
                if (!u.startsWith("http", ignoreCase = true)) {
                    toast("Adresse invalide (doit commencer par http)")
                } else {
                    val n = name.text.toString().trim().ifEmpty { "Liste ${Repo.playlists.size + 1}" }
                    val p = Playlist(UUID.randomUUID().toString(), n, u)
                    Repo.playlists.add(p)
                    Repo.savePlaylists()
                    buildHome()
                    download(p)
                }
            }
            .setNegativeButton("Annuler", null)
            .show()
    }

    private fun download(p: Playlist) {
        val url = p.url ?: return
        toast("Téléchargement…")
        io.execute {
            try {
                Net.download(url, Repo.file(p))
                Repo.invalidate(p)
                val n = Repo.channels(p).size
                runOnUiThread {
                    toast("$n chaînes chargées")
                    buildHome()
                }
            } catch (e: Exception) {
                runOnUiThread { toast("Échec : ${e.message}") }
            }
        }
    }

    // ---------- Ajout par fichier ----------

    private fun pickFile() {
        val i = Intent(Intent.ACTION_OPEN_DOCUMENT)
        i.addCategory(Intent.CATEGORY_OPENABLE)
        i.type = "*/*"
        try {
            startActivityForResult(i, REQ_FILE)
        } catch (e: ActivityNotFoundException) {
            toast("Aucun explorateur de fichiers sur cet appareil. Utilisez une adresse (URL).")
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQ_FILE && resultCode == RESULT_OK) {
            val uri = data?.data
            if (uri != null) importFile(uri)
        }
    }

    private fun importFile(uri: Uri) {
        var display = "Liste importée"
        contentResolver.query(uri, null, null, null, null)?.use { c ->
            val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0 && c.moveToFirst()) display = c.getString(idx).substringBeforeLast('.')
        }
        val p = Playlist(UUID.randomUUID().toString(), display, null)
        io.execute {
            try {
                val input = contentResolver.openInputStream(uri) ?: throw java.io.IOException("Lecture impossible")
                input.use { ins -> Repo.file(p).outputStream().use { ins.copyTo(it) } }
                val n = Repo.channels(p).size
                runOnUiThread {
                    Repo.playlists.add(p)
                    Repo.savePlaylists()
                    buildHome()
                    toast("$n chaînes importées")
                }
            } catch (e: Exception) {
                runOnUiThread { toast("Échec : ${e.message}") }
            }
        }
    }

    // ---------- Options d'une liste (appui long) ----------

    private fun showOptions(p: Playlist) {
        val labels = mutableListOf("Ouvrir")
        if (p.url != null) labels.add("Actualiser")
        labels.add("Renommer")
        labels.add("Supprimer")
        AlertDialog.Builder(this)
            .setTitle(p.name)
            .setItems(labels.toTypedArray()) { _, i ->
                when (labels[i]) {
                    "Ouvrir" -> openPlaylist(p)
                    "Actualiser" -> download(p)
                    "Renommer" -> rename(p)
                    "Supprimer" -> confirmDelete(p)
                }
            }
            .show()
    }

    private fun rename(p: Playlist) {
        val e = EditText(this)
        e.setText(p.name)
        e.setSingleLine()
        AlertDialog.Builder(this)
            .setTitle("Renommer")
            .setView(e)
            .setPositiveButton("OK") { _, _ ->
                val n = e.text.toString().trim()
                if (n.isNotEmpty()) {
                    p.name = n
                    Repo.savePlaylists()
                    buildHome()
                }
            }
            .setNegativeButton("Annuler", null)
            .show()
    }

    private fun confirmDelete(p: Playlist) {
        AlertDialog.Builder(this)
            .setTitle("Supprimer « ${p.name} » ?")
            .setPositiveButton("Supprimer") { _, _ ->
                Repo.deletePlaylist(p)
                buildHome()
            }
            .setNegativeButton("Annuler", null)
            .show()
    }

    companion object {
        private const val REQ_FILE = 1001
    }
}
