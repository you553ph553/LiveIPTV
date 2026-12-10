package com.liveiptv.app

import android.app.Activity
import android.app.AlertDialog
import android.net.Uri
import android.os.Bundle
import android.text.format.DateFormat
import android.text.format.Formatter
import android.view.View
import android.widget.FrameLayout
import android.widget.TextView
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import java.io.File
import java.util.Date

class RecordingsActivity : Activity() {

    private lateinit var adapter: RowAdapter<File>
    private lateinit var empty: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_recordings)
        findViewById<FrameLayout>(R.id.topContainer).addView(TopBar.build(this, 3))
        empty = findViewById(R.id.recEmpty)
        findViewById<TextView>(R.id.recPath).text = Recorder.dir(this).absolutePath

        adapter = RowAdapter(
            title = { it.name },
            subtitle = { f ->
                val size = Formatter.formatFileSize(this, f.length())
                val date = DateFormat.format("dd/MM/yyyy HH:mm", Date(f.lastModified()))
                val live = Recorder.current?.let { it.running && it.file == f } == true
                if (live) "$size • $date • en cours…" else "$size • $date"
            },
            onClick = { f -> playFile(f) },
            onLong = { f -> confirmDelete(f) }
        )
        val list = findViewById<RecyclerView>(R.id.list)
        list.layoutManager = LinearLayoutManager(this)
        list.adapter = adapter
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    private fun refresh() {
        val files = (Recorder.dir(this).listFiles() ?: emptyArray())
            .filter { it.isFile && it.name.endsWith(".ts") }
            .sortedByDescending { it.lastModified() }
        adapter.submit(files)
        empty.visibility = if (files.isEmpty()) View.VISIBLE else View.GONE
    }

    private fun playFile(f: File) {
        val ch = Channel(f.nameWithoutExtension, Uri.fromFile(f).toString(), "Enregistrement", "")
        playChannels(listOf(ch), 0, null)
    }

    private fun confirmDelete(f: File) {
        AlertDialog.Builder(this)
            .setTitle("Supprimer cet enregistrement ?")
            .setMessage(f.name)
            .setPositiveButton("Supprimer") { _, _ ->
                f.delete()
                refresh()
            }
            .setNegativeButton("Annuler", null)
            .show()
    }
}
