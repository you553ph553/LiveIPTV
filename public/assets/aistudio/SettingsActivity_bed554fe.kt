package com.liveiptv.app

import android.app.Activity
import android.app.AlertDialog
import android.os.Bundle
import android.view.View
import android.widget.LinearLayout
import android.widget.Switch
import android.widget.TextView

class SettingsActivity : Activity() {

    private lateinit var list: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings)
        list = findViewById(R.id.settingsList)

        addSwitch(
            "Reprendre la dernière chaîne",
            "Au lancement, l'application s'ouvre directement sur la dernière chaîne regardée.",
            { Prefs.resumeLast }, { Prefs.resumeLast = it }
        )
        addSwitch(
            "Picture-in-Picture (PIP)",
            "Quand vous quittez l'application (bouton Accueil), la chaîne continue dans une petite fenêtre.",
            { Prefs.pip }, { Prefs.pip = it }
        )
        addSwitch(
            "Audio en arrière-plan",
            "Le son continue quand vous allez dans les menus d'Android TV (sans PIP).",
            { Prefs.bgAudio }, { Prefs.bgAudio = it }
        )
        addSwitch(
            "Afficher les logos des chaînes",
            "Désactivez pour accélérer les très grandes listes.",
            { Prefs.logos }, { Prefs.logos = it }
        )
        addChoice(
            "Mémoire tampon (buffer)",
            "Plus élevée = lecture plus stable, mais démarrage plus lent.",
            arrayOf("Faible", "Normale", "Élevée"),
            { Prefs.buffer }, {
                Prefs.buffer = it
                PlayerHolder.release()
                Keeper.stopIfIdle(this)
            }
        )
        addChoice(
            "Fenêtres du multi-écran",
            "Nombre de chaînes affichées en même temps (2 à 4).",
            arrayOf("2 fenêtres", "3 fenêtres", "4 fenêtres"),
            { Prefs.multiCount - 2 }, { Prefs.multiCount = it + 2 }
        )
        addChoice(
            "Durée maximale d'un enregistrement",
            "L'enregistrement s'arrête tout seul passé ce délai.",
            arrayOf("Illimitée", "30 minutes", "1 heure", "2 heures", "3 heures"),
            { Prefs.recLimitIdx }, { Prefs.recLimitIdx = it }
        )
        addInfo("Dossier des enregistrements", Recorder.dir(this).absolutePath, "")
        addAction("Effacer l'historique « Récemment regardées »", "Supprime aussi la reprise automatique de la dernière chaîne.") {
            AlertDialog.Builder(this)
                .setTitle("Effacer l'historique ?")
                .setPositiveButton("Effacer") { _, _ ->
                    Repo.clearRecents()
                    toast("Historique effacé")
                }
                .setNegativeButton("Annuler", null)
                .show()
        }
        addInfo("Version", "Live IPTV 2.0", "")
        list.getChildAt(0)?.requestFocus()
    }

    private fun row(title: String, desc: String): View {
        val v = layoutInflater.inflate(R.layout.item_setting, list, false)
        v.findViewById<TextView>(R.id.stTitle).text = title
        val d = v.findViewById<TextView>(R.id.stDesc)
        d.text = desc
        d.visibility = if (desc.isEmpty()) View.GONE else View.VISIBLE
        v.findViewById<TextView>(R.id.stValue).visibility = View.GONE
        list.addView(v)
        return v
    }

    private fun addSwitch(title: String, desc: String, get: () -> Boolean, set: (Boolean) -> Unit) {
        val v = row(title, desc)
        val sw = v.findViewById<Switch>(R.id.stSwitch)
        sw.visibility = View.VISIBLE
        sw.isChecked = get()
        v.setOnClickListener {
            val n = !get()
            set(n)
            sw.isChecked = n
        }
    }

    private fun addChoice(title: String, desc: String, options: Array<String>, get: () -> Int, set: (Int) -> Unit) {
        val v = row(title, desc)
        val value = v.findViewById<TextView>(R.id.stValue)
        value.visibility = View.VISIBLE
        value.text = options[get().coerceIn(0, options.size - 1)]
        v.setOnClickListener {
            AlertDialog.Builder(this)
                .setTitle(title)
                .setSingleChoiceItems(options, get().coerceIn(0, options.size - 1)) { d, which ->
                    set(which)
                    value.text = options[which]
                    d.dismiss()
                }
                .show()
        }
    }

    private fun addInfo(title: String, desc: String, value: String) {
        val v = row(title, desc)
        if (value.isNotEmpty()) {
            val t = v.findViewById<TextView>(R.id.stValue)
            t.visibility = View.VISIBLE
            t.text = value
        }
    }

    private fun addAction(title: String, desc: String, action: () -> Unit) {
        val v = row(title, desc)
        v.setOnClickListener { action() }
    }
}
