package com.example.data

import android.content.Context
import android.util.Log
import java.io.BufferedReader
import java.io.File
import java.io.Reader
import java.io.Writer

/**
 * Stores raw M3U playlist content on disk under `filesDir/playlists/<id>.m3u`
 * instead of inside SQLite to prevent `SQLiteBlobTooBigException` / CursorWindow crashes.
 */
object PlaylistCacheStorage {

    private const val TAG = "LiveIPTV"
    private const val DIR_NAME = "playlists"
    private const val COPY_BUFFER_SIZE = 16 * 1024

    fun dir(context: Context): File =
        File(context.applicationContext.filesDir, DIR_NAME).apply {
            if (!exists()) mkdirs()
        }

    fun fileFor(context: Context, playlistId: Long): File =
        File(dir(context), "$playlistId.m3u")

    private fun tempFileFor(context: Context, playlistId: Long): File =
        File(dir(context), "$playlistId.m3u.tmp")

    fun exists(context: Context, playlistId: Long): Boolean {
        val f = fileFor(context, playlistId)
        return f.exists() && f.length() > 0L
    }

    fun write(context: Context, playlistId: Long, content: String): Boolean {
        if (playlistId <= 0L) return false
        val tmp = tempFileFor(context, playlistId)
        val target = fileFor(context, playlistId)
        return try {
            tmp.bufferedWriter(Charsets.UTF_8, COPY_BUFFER_SIZE).use { it.write(content) }
            replaceAtomically(tmp, target)
        } catch (t: Throwable) {
            Log.e(TAG, "Failed writing playlist cache for id=$playlistId", t)
            runCatching { tmp.delete() }
            false
        }
    }

    /**
     * Streams a Reader directly into `<id>.m3u` using a fixed buffer so huge M3U files
     * are never loaded completely into memory.
     */
    fun writeFromReader(context: Context, playlistId: Long, reader: Reader): File? {
        if (playlistId <= 0L) return null
        val tmp = tempFileFor(context, playlistId)
        val target = fileFor(context, playlistId)
        return try {
            tmp.bufferedWriter(Charsets.UTF_8, COPY_BUFFER_SIZE).use { writer: Writer ->
                val buf = CharArray(COPY_BUFFER_SIZE)
                while (true) {
                    val read = reader.read(buf)
                    if (read <= 0) break
                    writer.write(buf, 0, read)
                }
                writer.flush()
            }
            if (replaceAtomically(tmp, target)) target else null
        } catch (t: Throwable) {
            Log.e(TAG, "Failed streaming playlist cache for id=$playlistId", t)
            runCatching { tmp.delete() }
            null
        }
    }

    fun openReader(context: Context, playlistId: Long): BufferedReader? {
        val target = fileFor(context, playlistId)
        if (!target.exists() || target.length() <= 0L) return null
        return runCatching { target.bufferedReader(Charsets.UTF_8, COPY_BUFFER_SIZE) }
            .onFailure { Log.e(TAG, "Failed opening playlist cache for id=$playlistId", it) }
            .getOrNull()
    }

    /**
     * Streams line-by-line checking if any line contains one of the needles,
     * avoiding reading an entire multi-MB M3U file into RAM.
     */
    fun containsAnyIgnoreCase(context: Context, playlistId: Long, vararg needles: String): Boolean {
        if (needles.isEmpty()) return false
        val reader = openReader(context, playlistId) ?: return false
        return try {
            reader.use { br ->
                while (true) {
                    val line = br.readLine() ?: break
                    for (needle in needles) {
                        if (line.contains(needle, ignoreCase = true)) return@use true
                    }
                }
                false
            }
        } catch (t: Throwable) {
            Log.w(TAG, "Failed scanning playlist cache for id=$playlistId", t)
            false
        }
    }

    fun delete(context: Context, playlistId: Long) {
        if (playlistId <= 0L) return
        runCatching { fileFor(context, playlistId).delete() }
        runCatching { tempFileFor(context, playlistId).delete() }
    }

    fun cleanupTempFiles(context: Context) {
        runCatching {
            val d = File(context.applicationContext.filesDir, DIR_NAME)
            if (!d.exists()) return
            d.listFiles()?.forEach { file ->
                if (file.name.endsWith(".tmp")) {
                    runCatching { file.delete() }
                }
            }
        }
    }

    private fun replaceAtomically(tmp: File, target: File): Boolean {
        if (tmp.renameTo(target)) return true
        return try {
            tmp.copyTo(target, overwrite = true)
            tmp.delete()
            true
        } catch (t: Throwable) {
            Log.e(TAG, "Failed finalizing playlist cache file ${target.name}", t)
            runCatching { tmp.delete() }
            false
        }
    }
}
