package com.liveiptv.app

import android.content.Context
import android.os.Environment
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.OutputStream
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class Rec(val channel: Channel, val file: File, val limitMs: Long) {
    val startedAt: Long = System.currentTimeMillis()
    @Volatile var running = true
    @Volatile var bytes = 0L
    @Volatile var error: String? = null
    var reported = false
}

/**
 * Enregistre un flux IPTV dans un fichier .ts :
 * - flux direct (TS/HTTP) : copie des octets ;
 * - HLS (.m3u8) : téléchargement et assemblage des segments.
 */
object Recorder {
    @Volatile var current: Rec? = null

    val isActive: Boolean get() = current?.running == true

    fun dir(ctx: Context): File {
        val base = ctx.getExternalFilesDir(Environment.DIRECTORY_MOVIES) ?: ctx.filesDir
        val d = File(base, "Enregistrements")
        d.mkdirs()
        return d
    }

    fun start(ctx: Context, ch: Channel): Rec? {
        if (isActive) return null
        val safe = ch.name.replace(Regex("[^A-Za-z0-9._-]+"), "_").take(40).ifEmpty { "chaine" }
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val file = File(dir(ctx), "${safe}_$stamp.ts")
        val rec = Rec(ch, file, Prefs.recLimitMin * 60_000L)
        current = rec
        val app = ctx.applicationContext
        Thread {
            try {
                FileOutputStream(rec.file).use { out ->
                    if (isHlsUrl(rec.channel.url)) hls(rec, out) else raw(rec, out)
                }
            } catch (e: Exception) {
                rec.error = e.message ?: e.javaClass.simpleName
            }
            rec.running = false
            Keeper.stopIfIdle(app)
        }.start()
        return rec
    }

    fun stop() {
        current?.running = false
    }

    private fun isHlsUrl(u: String): Boolean = u.substringBefore('?').lowercase().endsWith(".m3u8")

    private fun overLimit(r: Rec): Boolean = r.limitMs > 0 && System.currentTimeMillis() - r.startedAt >= r.limitMs

    private fun raw(r: Rec, out: OutputStream) {
        val conn = Net.open(r.channel.url)
        try {
            val input = BufferedInputStream(conn.inputStream, 64 * 1024)
            val buf = ByteArray(32 * 1024)
            var n = input.read(buf)
            if (n >= 7 && String(buf, 0, 7, Charsets.ISO_8859_1) == "#EXTM3U") {
                conn.disconnect()
                hls(r, out)
                return
            }
            while (n >= 0 && r.running && !overLimit(r)) {
                if (n > 0) {
                    out.write(buf, 0, n)
                    r.bytes += n
                }
                n = input.read(buf)
            }
        } finally {
            conn.disconnect()
        }
    }

    private fun resolve(base: String, ref: String): String = URL(URL(base), ref).toString()

    private fun hls(r: Rec, out: OutputStream) {
        var playlistUrl = r.channel.url
        val seen = LinkedHashSet<String>()
        val bwRegex = Regex("BANDWIDTH=(\\d+)")
        while (r.running && !overLimit(r)) {
            val lines = Net.text(playlistUrl).lines().map { it.trim() }
            if (lines.any { it.startsWith("#EXT-X-STREAM-INF") }) {
                var best = -1L
                var bestUri: String? = null
                for (i in lines.indices) {
                    if (lines[i].startsWith("#EXT-X-STREAM-INF")) {
                        val bw = bwRegex.find(lines[i])?.groupValues?.get(1)?.toLongOrNull() ?: 0L
                        var j = i + 1
                        while (j < lines.size && (lines[j].isEmpty() || lines[j].startsWith("#"))) j++
                        if (j < lines.size && bw > best) {
                            best = bw
                            bestUri = lines[j]
                        }
                    }
                }
                playlistUrl = resolve(playlistUrl, bestUri ?: throw IOException("Playlist HLS vide"))
                continue
            }
            if (lines.any { it.startsWith("#EXT-X-KEY") && !it.contains("METHOD=NONE") }) {
                throw IOException("Flux HLS chiffré non pris en charge")
            }
            if (lines.any { it.startsWith("#EXT-X-MAP") }) {
                throw IOException("HLS fMP4 non pris en charge")
            }
            var target = 6
            for (l in lines) {
                if (l.startsWith("#EXT-X-TARGETDURATION:")) {
                    target = l.substringAfter(':').trim().toIntOrNull() ?: 6
                }
            }
            for (l in lines) {
                if (!r.running || overLimit(r)) break
                if (l.isNotEmpty() && !l.startsWith("#")) {
                    val seg = resolve(playlistUrl, l)
                    if (seen.add(seg)) downloadSegment(seg, out, r)
                }
            }
            while (seen.size > 400) {
                val it = seen.iterator()
                it.next()
                it.remove()
            }
            if (lines.any { it == "#EXT-X-ENDLIST" }) break
            var waited = 0L
            val wait = (target * 500L).coerceIn(1000L, 5000L)
            while (waited < wait && r.running) {
                Thread.sleep(200)
                waited += 200
            }
        }
    }

    private fun downloadSegment(url: String, out: OutputStream, r: Rec) {
        val conn = Net.open(url)
        try {
            val input = conn.inputStream
            val buf = ByteArray(32 * 1024)
            var n = input.read(buf)
            while (n >= 0 && r.running) {
                if (n > 0) {
                    out.write(buf, 0, n)
                    r.bytes += n
                }
                n = input.read(buf)
            }
        } finally {
            conn.disconnect()
        }
    }
}
