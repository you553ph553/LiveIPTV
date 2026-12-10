package com.liveiptv.app

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

class Channel(val name: String, val url: String, val group: String, val logo: String) {
    /** Identifiant de la liste d'origine (pour reprendre au bon endroit). */
    var pl: String? = null
    val isFile: Boolean get() = url.startsWith("file:")
}

/** url == null : liste importée depuis un fichier ; sinon adresse m3u. */
data class Playlist(val id: String, var name: String, val url: String?)

/** Liste de chaînes transmise au lecteur / multi-écran. */
object Session {
    var channels: List<Channel> = emptyList()
    var playlistId: String? = null
}

object Prefs {
    private lateinit var sp: SharedPreferences

    fun init(ctx: Context) {
        sp = ctx.getSharedPreferences("settings", Context.MODE_PRIVATE)
    }

    var resumeLast: Boolean
        get() = sp.getBoolean("resume_last", true)
        set(v) { sp.edit().putBoolean("resume_last", v).apply() }

    var pip: Boolean
        get() = sp.getBoolean("pip", true)
        set(v) { sp.edit().putBoolean("pip", v).apply() }

    var bgAudio: Boolean
        get() = sp.getBoolean("bg_audio", true)
        set(v) { sp.edit().putBoolean("bg_audio", v).apply() }

    var logos: Boolean
        get() = sp.getBoolean("logos", true)
        set(v) { sp.edit().putBoolean("logos", v).apply() }

    /** 0 faible, 1 normale, 2 élevée */
    var buffer: Int
        get() = sp.getInt("buffer", 1)
        set(v) { sp.edit().putInt("buffer", v).apply() }

    /** index dans RECORD_LIMITS */
    var recLimitIdx: Int
        get() = sp.getInt("rec_limit", 0)
        set(v) { sp.edit().putInt("rec_limit", v).apply() }

    val recLimitMin: Int get() = RECORD_LIMITS[recLimitIdx.coerceIn(0, RECORD_LIMITS.size - 1)]

    var multiCount: Int
        get() = sp.getInt("multi_count", 4)
        set(v) { sp.edit().putInt("multi_count", v).apply() }

    val RECORD_LIMITS = intArrayOf(0, 30, 60, 120, 180)
}

object M3uParser {
    private fun attr(line: String, key: String): String {
        var i = line.indexOf("$key=\"", ignoreCase = true)
        if (i < 0) return ""
        i += key.length + 2
        val j = line.indexOf('"', i)
        return if (j < 0) "" else line.substring(i, j)
    }

    fun parse(lines: Sequence<String>): List<Channel> {
        val out = ArrayList<Channel>()
        val groups = HashMap<String, String>()
        var name = ""
        var group = ""
        var logo = ""
        var first = true
        for (raw in lines) {
            var line = raw.trim()
            if (first) {
                line = line.removePrefix("\uFEFF")
                first = false
            }
            if (line.isEmpty()) continue
            if (line.startsWith("#EXTINF", ignoreCase = true)) {
                val q = line.lastIndexOf('"')
                val comma = line.indexOf(',', if (q >= 0) q else 0)
                name = if (comma >= 0) line.substring(comma + 1).trim() else ""
                group = attr(line, "group-title")
                logo = attr(line, "tvg-logo")
                if (name.isEmpty()) name = attr(line, "tvg-name")
            } else if (line.startsWith("#EXTGRP:", ignoreCase = true)) {
                group = line.substring(8).trim()
            } else if (line.startsWith("#")) {
                continue
            } else {
                val g = group.ifEmpty { "Sans groupe" }
                out.add(Channel(name.ifEmpty { line }, line, groups.getOrPut(g) { g }, logo))
                name = ""
                group = ""
                logo = ""
            }
        }
        return out
    }
}

object Repo {
    lateinit var app: Context
    private lateinit var sp: SharedPreferences
    val playlists = mutableListOf<Playlist>()
    val favorites = mutableListOf<Channel>()
    val recents = mutableListOf<Channel>()
    private val favSet = HashSet<String>()
    private var cachedId: String? = null
    private var cachedList: List<Channel> = emptyList()

    fun init(ctx: Context) {
        app = ctx.applicationContext
        sp = app.getSharedPreferences("playlists", Context.MODE_PRIVATE)
        loadPlaylists()
        favorites.clear()
        favorites.addAll(loadList("favorites"))
        favSet.clear()
        favorites.forEach { favSet.add(it.url) }
        recents.clear()
        recents.addAll(loadList("recents"))
    }

    // ---------- Listes ----------

    private fun loadPlaylists() {
        playlists.clear()
        try {
            val arr = JSONArray(sp.getString("items", "[]"))
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                playlists.add(Playlist(o.getString("id"), o.getString("name"), if (o.isNull("url")) null else o.getString("url")))
            }
        } catch (e: Exception) {
        }
    }

    fun savePlaylists() {
        val arr = JSONArray()
        for (p in playlists) {
            val o = JSONObject()
            o.put("id", p.id)
            o.put("name", p.name)
            o.put("url", p.url ?: JSONObject.NULL)
            arr.put(o)
        }
        sp.edit().putString("items", arr.toString()).apply()
    }

    fun file(p: Playlist): File = File(app.filesDir, "pl_${p.id}.m3u")

    /** À appeler hors du thread principal. Une seule liste est gardée en mémoire. */
    fun channels(p: Playlist): List<Channel> {
        synchronized(this) {
            if (cachedId == p.id) return cachedList
        }
        val f = file(p)
        if (!f.exists()) return emptyList()
        val list = f.useLines { M3uParser.parse(it) }
        for (c in list) c.pl = p.id
        synchronized(this) {
            cachedId = p.id
            cachedList = list
        }
        sp.edit().putInt("count_" + p.id, list.size).apply()
        return list
    }

    fun peekCount(p: Playlist): Int? {
        val n = sp.getInt("count_" + p.id, -1)
        return if (n >= 0) n else null
    }

    fun invalidate(p: Playlist) {
        synchronized(this) {
            if (cachedId == p.id) {
                cachedId = null
                cachedList = emptyList()
            }
        }
    }

    /** Libère la liste gardée en mémoire (appelé quand le système manque de RAM). */
    fun trim() {
        synchronized(this) {
            cachedId = null
            cachedList = emptyList()
        }
    }

    fun deletePlaylist(p: Playlist) {
        playlists.remove(p)
        file(p).delete()
        invalidate(p)
        savePlaylists()
    }

    fun setLast(c: Channel, plId: String?) {
        val copy = Channel(c.name, c.url, c.group, c.logo)
        copy.pl = plId ?: c.pl
        sp.edit().putString("last", toJson(copy).toString()).apply()
    }

    fun lastChannel(): Channel? {
        val s = sp.getString("last", null) ?: return recents.firstOrNull()
        return try {
            fromJson(JSONObject(s))
        } catch (e: Exception) {
            null
        }
    }

    fun lastPlaylist(): Playlist? {
        val id = lastChannel()?.pl
        return playlists.firstOrNull { it.id == id } ?: if (id == null) playlists.firstOrNull() else null
    }

    // ---------- Favoris / récents ----------

    private fun toJson(c: Channel): JSONObject {
        val o = JSONObject()
        o.put("n", c.name)
        o.put("u", c.url)
        o.put("g", c.group)
        o.put("l", c.logo)
        o.put("p", c.pl ?: JSONObject.NULL)
        return o
    }

    private fun fromJson(o: JSONObject): Channel {
        val c = Channel(o.optString("n"), o.optString("u"), o.optString("g"), o.optString("l"))
        c.pl = if (o.isNull("p")) null else o.optString("p")
        return c
    }

    private fun loadList(key: String): MutableList<Channel> {
        val out = mutableListOf<Channel>()
        try {
            val a = JSONArray(sp.getString(key, "[]"))
            for (i in 0 until a.length()) out.add(fromJson(a.getJSONObject(i)))
        } catch (e: Exception) {
        }
        return out
    }

    private fun saveList(key: String, list: List<Channel>) {
        val a = JSONArray()
        for (c in list) a.put(toJson(c))
        sp.edit().putString(key, a.toString()).apply()
    }

    fun isFav(url: String): Boolean = favSet.contains(url)

    /** Retourne true si la chaîne est maintenant en favori. */
    fun toggleFav(c: Channel, plId: String?): Boolean {
        val idx = favorites.indexOfFirst { it.url == c.url }
        return if (idx >= 0) {
            favorites.removeAt(idx)
            favSet.remove(c.url)
            saveList("favorites", favorites)
            false
        } else {
            val copy = Channel(c.name, c.url, c.group, c.logo)
            copy.pl = plId ?: c.pl
            favorites.add(copy)
            favSet.add(c.url)
            saveList("favorites", favorites)
            true
        }
    }

    fun addRecent(c: Channel, plId: String?) {
        val copy = Channel(c.name, c.url, c.group, c.logo)
        copy.pl = plId ?: c.pl
        recents.removeAll { it.url == c.url }
        recents.add(0, copy)
        while (recents.size > 24) recents.removeAt(recents.size - 1)
        saveList("recents", recents)
    }

    fun clearRecents() {
        recents.clear()
        saveList("recents", recents)
    }
}

object Net {
    fun open(url: String): HttpURLConnection {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = 15000
        conn.readTimeout = 30000
        conn.instanceFollowRedirects = true
        conn.setRequestProperty("User-Agent", "Live IPTV/1.0")
        val code = conn.responseCode
        if (code !in 200..299) {
            conn.disconnect()
            throw IOException("HTTP $code")
        }
        return conn
    }

    fun download(url: String, dest: File) {
        val conn = open(url)
        try {
            val tmp = File(dest.parentFile, dest.name + ".tmp")
            conn.inputStream.use { input -> tmp.outputStream().use { input.copyTo(it) } }
            if (dest.exists()) dest.delete()
            tmp.renameTo(dest)
        } finally {
            conn.disconnect()
        }
    }

    fun text(url: String): String {
        val conn = open(url)
        try {
            return conn.inputStream.bufferedReader().use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }
}
