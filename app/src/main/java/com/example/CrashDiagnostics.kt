package com.example

import android.app.ActivityManager
import android.app.Application
import android.content.Context
import android.os.Build
import android.os.Debug
import android.util.Log
import java.io.File
import java.io.FileOutputStream
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class DiagnosticReport(
    val hasCrashFile: Boolean,
    val hasTraceFailure: Boolean,
    val crashContent: String?,
    val traceContent: String?
)

object CrashDiagnostics {
    private const val TAG = "LiveIPTV"
    private const val CRASH_FILE_NAME = "last_crash.txt"
    private const val TRACE_FILE_NAME = "trace.txt"
    private const val MAX_READ_BYTES = 180_000
    private const val MAX_TRACE_BYTES = 64_000
    private const val TRACE_OPEN_START = "[OPEN_START]"
    private const val TRACE_OPEN_DONE = "[OPEN_DONE]"
    private const val TRACE_OPEN_ABORTED = "[OPEN_ABORTED]"
    private const val TRACE_CRASH_UNCAUGHT = "[CRASH_UNCAUGHT]"
    private const val TRACE_ERROR = "[ERROR]"

    private val lock = Any()
    @Volatile
    private var handlerInstalled = false
    @Volatile
    private var isTraceOpen = false

    private val urlRegex = Regex(
        """(?i)\b(https?|rtmps?|rtsp|mmsh?|ftp|udp|rtp|file|content)://[^\s"'<>)\],;]+"""
    )
    private val credentialParamRegex = Regex(
        """(?i)\b(password|passwd|pwd|username|user|token|auth|api[_-]?key|secret|mac)\s*([=:])\s*[^\s&;,)'"\]]+"""
    )
    private val authHeaderRegex = Regex(
        """(?i)\b(authorization\s*:\s*)(?:bearer|basic|digest)?\s*[^\s,;]+"""
    )

    fun crashFile(context: Context): File = File(context.filesDir, CRASH_FILE_NAME)

    fun traceFile(context: Context): File = File(context.filesDir, TRACE_FILE_NAME)

    fun installUncaughtExceptionHandler(application: Application) {
        synchronized(lock) {
            if (handlerInstalled) return
            handlerInstalled = true
            val appContext = application.applicationContext
            val previousHandler = Thread.getDefaultUncaughtExceptionHandler()
            Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
                try {
                    writeCrashReport(appContext, thread, throwable)
                } catch (_: Throwable) {
                    // Never block propagation to the default handler.
                } finally {
                    previousHandler?.uncaughtException(thread, throwable)
                }
            }
        }
    }

    fun redactSensitiveData(input: String): String {
        if (input.isEmpty()) return input
        var out = urlRegex.replace(input) { match ->
            val scheme = match.groupValues[1].lowercase(Locale.US)
            "$scheme://[MASQUÉ]"
        }
        out = credentialParamRegex.replace(out) { match ->
            "${match.groupValues[1]}${match.groupValues[2]}[MASQUÉ]"
        }
        out = authHeaderRegex.replace(out) { match ->
            "${match.groupValues[1]}[MASQUÉ]"
        }
        return out
    }

    private fun nowTimestamp(): String {
        return SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS Z", Locale.US).format(Date())
    }

    private fun formatMemorySnapshot(context: Context?): String {
        val runtime = Runtime.getRuntime()
        val maxMb = runtime.maxMemory() / (1024.0 * 1024.0)
        val totalMb = runtime.totalMemory() / (1024.0 * 1024.0)
        val freeMb = runtime.freeMemory() / (1024.0 * 1024.0)
        val usedMb = (runtime.totalMemory() - runtime.freeMemory()) / (1024.0 * 1024.0)
        val nativeMb = runCatching { Debug.getNativeHeapAllocatedSize() / (1024.0 * 1024.0) }.getOrNull()

        val sb = StringBuilder()
        sb.append(
            String.format(
                Locale.US,
                "heap_used=%.1fMB heap_max=%.1fMB heap_total=%.1fMB heap_free=%.1fMB",
                usedMb,
                maxMb,
                totalMb,
                freeMb
            )
        )
        if (nativeMb != null) {
            sb.append(String.format(Locale.US, " native_used=%.1fMB", nativeMb))
        }
        if (context != null) {
            runCatching {
                val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
                if (am != null) {
                    val info = ActivityManager.MemoryInfo()
                    am.getMemoryInfo(info)
                    val availMb = info.availMem / (1024.0 * 1024.0)
                    val sysTotalMb = info.totalMem / (1024.0 * 1024.0)
                    sb.append(
                        String.format(
                            Locale.US,
                            " sys_avail=%.1fMB sys_total=%.1fMB lowMem=%s",
                            availMb,
                            sysTotalMb,
                            info.lowMemory
                        )
                    )
                }
            }
        }
        return sb.toString()
    }

    private fun fullStackTrace(throwable: Throwable): String {
        val sw = StringWriter(2048)
        val pw = PrintWriter(sw)
        throwable.printStackTrace(pw)
        pw.flush()
        return sw.toString()
    }

    private fun writeCrashReport(context: Context, thread: Thread, throwable: Throwable) {
        val report = buildString {
            appendLine("=== CRASH REPORT ===")
            appendLine("Date: ${nowTimestamp()}")
            appendLine("Version: ${BuildConfig.VERSION_NAME} (code ${BuildConfig.VERSION_CODE})")
            appendLine("Package: ${context.packageName}")
            appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL}")
            appendLine("Android: ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
            appendLine("Thread: ${thread.name} (id=${thread.id})")
            appendLine("Memory: ${formatMemorySnapshot(context)}")
            appendLine()
            appendLine("StackTrace:")
            append(fullStackTrace(throwable))
        }
        val safeReport = redactSensitiveData(report)
        synchronized(lock) {
            writeSync(crashFile(context), safeReport, append = false)
            val traceLine = "${nowTimestamp()} $TRACE_CRASH_UNCAUGHT thread=${thread.name} " +
                "type=${throwable::class.java.name} msg=${redactSensitiveData(throwable.message.orEmpty())} " +
                "| ${formatMemorySnapshot(context)}\n"
            writeSync(traceFile(context), traceLine, append = true)
            isTraceOpen = false
        }
    }

    fun startChannelsTrace(
        context: Context,
        playlistId: Long,
        favoritesOnly: Boolean,
        source: String
    ) {
        val appContext = context.applicationContext
        val header = buildString {
            appendLine("=== CHANNELS TRACE ===")
            appendLine("Date: ${nowTimestamp()}")
            appendLine("Version: ${BuildConfig.VERSION_NAME} (code ${BuildConfig.VERSION_CODE})")
            appendLine("Package: ${appContext.packageName}")
            appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL} | API ${Build.VERSION.SDK_INT}")
            appendLine(
                "${nowTimestamp()} $TRACE_OPEN_START source=$source favoritesOnly=$favoritesOnly " +
                    "playlistId=$playlistId | ${formatMemorySnapshot(appContext)}"
            )
        }
        val safeHeader = redactSensitiveData(header)
        synchronized(lock) {
            isTraceOpen = true
            writeSync(traceFile(appContext), safeHeader, append = false)
        }
    }

    fun ensureChannelsTraceStarted(
        context: Context,
        playlistId: Long,
        favoritesOnly: Boolean,
        source: String
    ) {
        if (!isTraceOpen) {
            startChannelsTrace(context, playlistId, favoritesOnly, source)
        } else {
            logChannelsStep(
                context = context,
                step = "attach source=$source favoritesOnly=$favoritesOnly playlistId=$playlistId"
            )
        }
    }

    fun logChannelsStep(
        context: Context,
        step: String,
        channelCount: Int? = null,
        groupCount: Int? = null,
        error: Throwable? = null,
        isFailure: Boolean = false
    ) {
        val appContext = context.applicationContext
        val line = buildString {
            append(nowTimestamp())
            if (isFailure || error != null) {
                append(' ')
                append(TRACE_ERROR)
            }
            append(' ')
            append(step)
            if (channelCount != null) {
                append(" channels=")
                append(channelCount)
            }
            if (groupCount != null) {
                append(" groups=")
                append(groupCount)
            }
            append(" | ")
            append(formatMemorySnapshot(appContext))
            if (error != null) {
                appendLine()
                append(fullStackTrace(error))
            }
            appendLine()
        }
        val safeLine = redactSensitiveData(line)
        synchronized(lock) {
            val file = traceFile(appContext)
            if (file.exists() && file.length() > MAX_TRACE_BYTES) {
                // Keep header lines + note truncation to avoid unbounded disk growth.
                val head = runCatching { file.readText().take(4_096) }.getOrDefault("")
                writeSync(file, "$head\n... [TRACE TRONQUÉE]\n", append = false)
            }
            writeSync(file, safeLine, append = true)
        }
    }

    fun markChannelsTraceDone(
        context: Context,
        channelCount: Int,
        groupCount: Int
    ) {
        if (!isTraceOpen) return
        val appContext = context.applicationContext
        val line = "${nowTimestamp()} $TRACE_OPEN_DONE channels=$channelCount groups=$groupCount | " +
            "${formatMemorySnapshot(appContext)}\n"
        synchronized(lock) {
            writeSync(traceFile(appContext), redactSensitiveData(line), append = true)
            isTraceOpen = false
        }
    }

    fun markChannelsTraceAborted(
        context: Context,
        reason: String
    ) {
        if (!isTraceOpen) return
        val appContext = context.applicationContext
        val line = "${nowTimestamp()} $TRACE_OPEN_ABORTED reason=${redactSensitiveData(reason)} | " +
            "${formatMemorySnapshot(appContext)}\n"
        synchronized(lock) {
            writeSync(traceFile(appContext), line, append = true)
            isTraceOpen = false
        }
    }

    fun loadPendingFailureReport(context: Context): DiagnosticReport? {
        return try {
            val appContext = context.applicationContext
            val cFile = crashFile(appContext)
            val tFile = traceFile(appContext)

            val crashRaw = if (cFile.exists() && cFile.length() > 0L) {
                readBounded(cFile, MAX_READ_BYTES)
            } else {
                null
            }
            val traceRaw = if (tFile.exists() && tFile.length() > 0L) {
                readBounded(tFile, MAX_READ_BYTES)
            } else {
                null
            }

            val hasCrash = !crashRaw.isNullOrBlank()
            val hasTraceFailure = !traceRaw.isNullOrBlank() && detectTraceFailure(traceRaw)

            if (!hasCrash && !hasTraceFailure) {
                null
            } else {
                DiagnosticReport(
                    hasCrashFile = hasCrash,
                    hasTraceFailure = hasTraceFailure,
                    crashContent = crashRaw?.let { redactSensitiveData(it) },
                    traceContent = traceRaw?.let { redactSensitiveData(it) }
                )
            }
        } catch (t: Throwable) {
            Log.e(TAG, "Failed reading diagnostic reports", t)
            null
        }
    }

    internal fun detectTraceFailure(traceText: String): Boolean {
        if (traceText.contains(TRACE_ERROR) ||
            traceText.contains(TRACE_CRASH_UNCAUGHT) ||
            traceText.contains("[FAIL]")
        ) {
            return true
        }
        val lastStart = traceText.lastIndexOf(TRACE_OPEN_START)
        if (lastStart >= 0) {
            val lastDone = traceText.lastIndexOf(TRACE_OPEN_DONE)
            val lastAborted = traceText.lastIndexOf(TRACE_OPEN_ABORTED)
            if (lastDone < lastStart && lastAborted < lastStart) {
                return true
            }
        }
        return false
    }

    fun clearReports(context: Context) {
        synchronized(lock) {
            isTraceOpen = false
            runCatching { crashFile(context.applicationContext).delete() }
            runCatching { traceFile(context.applicationContext).delete() }
        }
    }

    private fun writeSync(file: File, content: String, append: Boolean) {
        try {
            file.parentFile?.mkdirs()
            FileOutputStream(file, append).use { fos ->
                fos.write(content.toByteArray(Charsets.UTF_8))
                fos.flush()
                runCatching { fos.fd.sync() }
            }
        } catch (t: Throwable) {
            Log.e(TAG, "Failed writing diagnostic file ${file.name}", t)
        }
    }

    private fun readBounded(file: File, maxBytes: Int): String {
        val text = file.readText(Charsets.UTF_8)
        if (text.length <= maxBytes) return text
        val headSize = maxBytes / 3
        val tailSize = maxBytes - headSize
        return text.take(headSize) + "\n\n... [CONTENU TRONQUÉ POUR L'AFFICHAGE] ...\n\n" + text.takeLast(tailSize)
    }
}
