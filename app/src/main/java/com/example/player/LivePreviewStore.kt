package com.example.player

import android.app.Activity
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Rect
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.util.Log
import android.view.PixelCopy
import android.view.SurfaceView
import android.view.TextureView
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Captures and persists real still-frame JPEG previews directly from live video playback.
 *
 * Primary path: synchronous [TextureView.getBitmap] (instant, immune to release/stop races
 * and hardware overlay restrictions on TV boxes & emulators), encoding JPEG off the main thread.
 * Fallback path: [PixelCopy.request] on [SurfaceView] (API 24+) with window-level retry.
 */
object LivePreviewStore {

    private const val TAG = "LivePreviewStore"
    private const val DIR_NAME = "live_previews"
    private const val PREFS_NAME = "live_preview_prefs"
    private const val KEY_LAST_CHANNEL_ID = "last_preview_channel_id"
    private const val KEY_LAST_CHANNEL_NAME = "last_preview_channel_name"
    private const val KEY_LAST_UPDATED_AT = "last_preview_updated_at"
    private const val LAST_FILE_NAME = "last_preview.jpg"

    private const val MAX_WIDTH = 960
    private const val MAX_HEIGHT = 540
    private const val JPEG_QUALITY = 85
    private const val MIN_FILE_BYTES = 1_536L
    private const val MIN_CAPTURE_INTERVAL_MS = 1_000L

    private val _previewVersion = MutableStateFlow(0L)
    val previewVersion: StateFlow<Long> = _previewVersion.asStateFlow()

    private val lastCaptureTimeByKey = ConcurrentHashMap<String, Long>()
    private val previewFileCache = ConcurrentHashMap<String, File>()
    private val previewMissingKeys = ConcurrentHashMap.newKeySet<String>()
    private val captureInFlight = AtomicBoolean(false)
    private val PAREN_BRACKET_REGEX = Regex("""\[[^\]]*]|\([^)]*\)""")
    private val QUALITY_TAG_REGEX = Regex("""\b(hd|fhd|uhd|4k|sd|hevc|vip|live|ar|fr|en)\b""")

    @Volatile
    private var workerThread: HandlerThread? = null

    @Volatile
    private var workerHandler: Handler? = null

    private fun getWorkerHandler(): Handler {
        workerHandler?.let { return it }
        return synchronized(this) {
            workerHandler?.let { return@synchronized it }
            val thread = HandlerThread("LivePreviewCapture").apply { start() }
            val handler = Handler(thread.looper)
            workerThread = thread
            workerHandler = handler
            handler
        }
    }

    private fun previewDir(context: Context): File =
        File(context.applicationContext.filesDir, DIR_NAME).apply {
            if (!exists()) mkdirs()
        }

    fun normalizeNameKey(channelName: String?): String? {
        if (channelName.isNullOrBlank()) return null
        val slug = channelName
            .lowercase(Locale.ROOT)
            .replace(PAREN_BRACKET_REGEX, " ")
            .replace(QUALITY_TAG_REGEX, " ")
            .filter { it.isLetterOrDigit() }
        return slug.takeIf { it.isNotEmpty() }
    }

    private fun channelFile(context: Context, channelId: Long): File =
        File(previewDir(context), "ch_$channelId.jpg")

    private fun nameFile(context: Context, nameKey: String): File =
        File(previewDir(context), "name_$nameKey.jpg")

    private fun lastFile(context: Context): File =
        File(previewDir(context), LAST_FILE_NAME)

    fun getLastPreviewChannelId(context: Context): Long? {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val id = prefs.getLong(KEY_LAST_CHANNEL_ID, -1L)
        return id.takeIf { it > 0L }
    }

    fun getLastPreviewChannelName(context: Context): String? {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getString(KEY_LAST_CHANNEL_NAME, null)?.takeIf { it.isNotBlank() }
    }

    fun getPreviewFile(
        context: Context,
        channelId: Long? = null,
        channelName: String? = null
    ): File? {
        val cacheKey = "${channelId ?: -1L}:${channelName.orEmpty()}"
        previewFileCache[cacheKey]?.let { return it }
        if (previewMissingKeys.contains(cacheKey)) return null
        if (channelId != null && channelId > 0L) {
            val f = channelFile(context, channelId)
            if (f.exists() && f.length() >= MIN_FILE_BYTES) {
                previewFileCache[cacheKey] = f
                return f
            }
        }
        val key = normalizeNameKey(channelName)
        if (key != null) {
            val f = nameFile(context, key)
            if (f.exists() && f.length() >= MIN_FILE_BYTES) {
                previewFileCache[cacheKey] = f
                return f
            }
        }
        previewMissingKeys.add(cacheKey)
        return null
    }

    suspend fun getPreviewFileAsync(
        context: Context,
        channelId: Long? = null,
        channelName: String? = null
    ): File? = withContext(Dispatchers.IO) {
        getPreviewFile(context, channelId, channelName)
    }

    fun getLastPreviewFile(context: Context): File? {
        val cacheKey = "__last__"
        previewFileCache[cacheKey]?.let { return it }
        if (previewMissingKeys.contains(cacheKey)) return null
        val f = lastFile(context)
        return if (f.exists() && f.length() >= MIN_FILE_BYTES) {
            previewFileCache[cacheKey] = f
            f
        } else {
            previewMissingKeys.add(cacheKey)
            null
        }
    }

    suspend fun getLastPreviewFileAsync(context: Context): File? = withContext(Dispatchers.IO) {
        getLastPreviewFile(context)
    }

    /**
     * Captures the currently displayed video frame from [playerView].
     * For [TextureView] (preferred), the bitmap is grabbed synchronously before the player
     * can release or swap surfaces, then compressed & persisted asynchronously.
     */
    fun captureFromPlayerView(
        context: Context,
        playerView: PlayerView?,
        channelId: Long? = null,
        channelName: String? = null,
        videoWidth: Int = 0,
        videoHeight: Int = 0,
        force: Boolean = false,
        onSaved: ((File) -> Unit)? = null
    ) {
        val view = playerView ?: return
        val appContext = context.applicationContext
        val surfaceView = view.videoSurfaceView ?: run {
            Log.d(TAG, "No videoSurfaceView on PlayerView for $channelName")
            return
        }

        val throttleKey = buildString {
            append(channelId ?: -1L)
            append(':')
            append(normalizeNameKey(channelName).orEmpty())
        }
        val now = System.currentTimeMillis()
        val prev = lastCaptureTimeByKey[throttleKey] ?: 0L
        if (!force && now - prev < MIN_CAPTURE_INTERVAL_MS) return

        val srcW = when {
            videoWidth > 0 -> videoWidth
            surfaceView.width > 0 -> surfaceView.width
            view.width > 0 -> view.width
            else -> 0
        }
        val srcH = when {
            videoHeight > 0 -> videoHeight
            surfaceView.height > 0 -> surfaceView.height
            view.height > 0 -> view.height
            else -> 0
        }
        if (srcW < 64 || srcH < 64) {
            Log.d(TAG, "Skipping capture due to tiny video size ${srcW}x$srcH for $channelName")
            return
        }

        val scale = minOf(
            1f,
            MAX_WIDTH.toFloat() / srcW.toFloat(),
            MAX_HEIGHT.toFloat() / srcH.toFloat()
        )
        val targetW = max(160, (srcW * scale).roundToInt())
        val targetH = max(90, (srcH * scale).roundToInt())

        when (surfaceView) {
            is TextureView -> {
                if (!surfaceView.isAttachedToWindow || !surfaceView.isAvailable) {
                    Log.d(TAG, "TextureView not available for $channelName")
                    return
                }
                // Never pile up concurrent 2MB+ GPU bitmap readbacks during rapid zapping.
                if (!captureInFlight.compareAndSet(false, true)) {
                    return
                }
                val bitmap = runCatching { surfaceView.getBitmap(targetW, targetH) }.getOrNull()
                if (bitmap == null || bitmap.isRecycled) {
                    captureInFlight.set(false)
                    Log.w(TAG, "TextureView.getBitmap returned null for $channelName")
                    return
                }
                val posted = runCatching {
                    getWorkerHandler().post {
                        try {
                            saveBitmapIfValid(
                                context = appContext,
                                bitmap = bitmap,
                                channelId = channelId,
                                channelName = channelName,
                                throttleKey = throttleKey,
                                onSaved = onSaved
                            )
                        } catch (t: Throwable) {
                            Log.w(TAG, "Preview save error for $channelName: ${t.message}")
                        } finally {
                            if (!bitmap.isRecycled) bitmap.recycle()
                            captureInFlight.set(false)
                        }
                    }
                }.getOrDefault(false)
                if (!posted) {
                    if (!bitmap.isRecycled) bitmap.recycle()
                    captureInFlight.set(false)
                }
            }
            is SurfaceView -> {
                if (!surfaceView.isAttachedToWindow) return
                if (!captureInFlight.compareAndSet(false, true)) return
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N || !surfaceView.holder.surface.isValid) {
                    captureInFlight.set(false)
                    return
                }
                val bitmap = runCatching {
                    Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
                }.getOrNull()
                if (bitmap == null) {
                    captureInFlight.set(false)
                    return
                }
                val handler = getWorkerHandler()
                val requested = runCatching {
                    PixelCopy.request(
                        surfaceView,
                        bitmap,
                        { copyResult ->
                            if (copyResult == PixelCopy.SUCCESS && !isMostlyBlankFrame(bitmap)) {
                                try {
                                    saveBitmapIfValid(
                                        context = appContext,
                                        bitmap = bitmap,
                                        channelId = channelId,
                                        channelName = channelName,
                                        throttleKey = throttleKey,
                                        onSaved = onSaved
                                    )
                                } finally {
                                    if (!bitmap.isRecycled) bitmap.recycle()
                                    captureInFlight.set(false)
                                }
                            } else {
                                Log.d(TAG, "SurfaceView PixelCopy status=$copyResult, trying window fallback for $channelName")
                                tryWindowFallback(
                                    activity = context as? Activity,
                                    appContext = appContext,
                                    view = surfaceView,
                                    bitmap = bitmap,
                                    channelId = channelId,
                                    channelName = channelName,
                                    throttleKey = throttleKey,
                                    handler = handler,
                                    onSaved = onSaved
                                )
                            }
                        },
                        handler
                    )
                    true
                }.getOrDefault(false)
                if (!requested) {
                    if (!bitmap.isRecycled) bitmap.recycle()
                    captureInFlight.set(false)
                }
            }
            else -> {
                Log.d(TAG, "Unsupported videoSurfaceView type: ${surfaceView.javaClass.simpleName}")
            }
        }
    }

    private fun tryWindowFallback(
        activity: Activity?,
        appContext: Context,
        view: android.view.View,
        bitmap: Bitmap,
        channelId: Long?,
        channelName: String?,
        throttleKey: String,
        handler: Handler,
        onSaved: ((File) -> Unit)?
    ) {
        val window = activity?.window
        if (window == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            if (!bitmap.isRecycled) bitmap.recycle()
            captureInFlight.set(false)
            return
        }
        val location = IntArray(2)
        view.getLocationInWindow(location)
        val rect = Rect(location[0], location[1], location[0] + view.width, location[1] + view.height)
        if (rect.width() < 64 || rect.height() < 64) {
            if (!bitmap.isRecycled) bitmap.recycle()
            captureInFlight.set(false)
            return
        }
        val requested = runCatching {
            PixelCopy.request(
                window,
                rect,
                bitmap,
                { res ->
                    try {
                        if (res == PixelCopy.SUCCESS) {
                            saveBitmapIfValid(
                                context = appContext,
                                bitmap = bitmap,
                                channelId = channelId,
                                channelName = channelName,
                                throttleKey = throttleKey,
                                onSaved = onSaved
                            )
                        } else {
                            Log.w(TAG, "Window PixelCopy fallback failed status=$res for $channelName")
                        }
                    } finally {
                        if (!bitmap.isRecycled) bitmap.recycle()
                        captureInFlight.set(false)
                    }
                },
                handler
            )
            true
        }.getOrDefault(false)
        if (!requested) {
            if (!bitmap.isRecycled) bitmap.recycle()
            captureInFlight.set(false)
        }
    }

    private fun saveBitmapIfValid(
        context: Context,
        bitmap: Bitmap,
        channelId: Long?,
        channelName: String?,
        throttleKey: String,
        onSaved: ((File) -> Unit)?
    ) {
        if (isMostlyBlankFrame(bitmap)) {
            Log.d(TAG, "Skipping solid/blank frame for $channelName")
            return
        }

        val dir = previewDir(context)
        val tmpFile = File(dir, "tmp_${System.nanoTime()}.jpg")
        val wroteOk = runCatching {
            FileOutputStream(tmpFile).use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)
                out.flush()
            }
            tmpFile.exists() && tmpFile.length() >= MIN_FILE_BYTES
        }.getOrDefault(false)

        if (!wroteOk) {
            tmpFile.delete()
            return
        }

        val now = System.currentTimeMillis()
        var primarySaved: File? = null

        val lastTarget = lastFile(context)
        runCatching {
            tmpFile.copyTo(lastTarget, overwrite = true)
            primarySaved = lastTarget
        }

        if (channelId != null && channelId > 0L) {
            val chTarget = channelFile(context, channelId)
            runCatching {
                tmpFile.copyTo(chTarget, overwrite = true)
                primarySaved = chTarget
            }
        }

        val nameKey = normalizeNameKey(channelName)
        if (nameKey != null) {
            val nameTarget = nameFile(context, nameKey)
            runCatching {
                tmpFile.copyTo(nameTarget, overwrite = true)
                if (primarySaved == null) primarySaved = nameTarget
            }
        }

        tmpFile.delete()

        val saved = primarySaved ?: return
        lastCaptureTimeByKey[throttleKey] = now

        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .apply {
                if (channelId != null && channelId > 0L) {
                    putLong(KEY_LAST_CHANNEL_ID, channelId)
                }
                if (!channelName.isNullOrBlank()) {
                    putString(KEY_LAST_CHANNEL_NAME, channelName)
                }
                putLong(KEY_LAST_UPDATED_AT, now)
            }
            .apply()

        Log.i(TAG, "Saved live preview (${saved.length()}B) for $channelName (id=$channelId)")
        previewFileCache.clear()
        previewMissingKeys.clear()
        _previewVersion.value = now
        onSaved?.invoke(saved)
    }

    private fun isMostlyBlankFrame(bitmap: Bitmap): Boolean {
        val w = bitmap.width
        val h = bitmap.height
        if (w < 16 || h < 16) return true
        val steps = 6
        var sum = 0.0
        var minLum = 255.0
        var maxLum = 0.0
        var count = 0
        for (ix in 0 until steps) {
            val x = ((ix + 0.5f) * w / steps).toInt().coerceIn(0, w - 1)
            for (iy in 0 until steps) {
                val y = ((iy + 0.5f) * h / steps).toInt().coerceIn(0, h - 1)
                val px = bitmap.getPixel(x, y)
                val lum = 0.299 * Color.red(px) + 0.587 * Color.green(px) + 0.114 * Color.blue(px)
                sum += lum
                if (lum < minLum) minLum = lum
                if (lum > maxLum) maxLum = lum
                count++
            }
        }
        val avg = sum / count.coerceAtLeast(1)
        val range = maxLum - minLum
        // Discard only truly dead solid-black or pure-white flash frames
        return (avg < 3.5 && range < 6.0) || (avg > 250.0 && range < 3.0)
    }
}
