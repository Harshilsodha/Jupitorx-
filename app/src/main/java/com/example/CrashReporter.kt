package com.example

import android.content.Context
import android.os.Build
import android.util.Log
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object CrashReporter {
    private const val CRASH_FILE_NAME = "last_crash.txt"

    private const val MAX_CRASH_BYTES = 32 * 1024

    fun crashFile(context: Context): File = File(context.filesDir, CRASH_FILE_NAME)

    private fun scrubSensitiveDetails(raw: String, appContext: Context): String {
        val scrubbed = raw
            .replace(appContext.filesDir.absolutePath, "<files>")
            .replace(appContext.cacheDir.absolutePath, "<cache>")
            .replace(Regex("""content://[^\s'")\]]+"""), "content://<redacted>")
            .replace(Regex("""file:///[^\s'")\]]+"""), "file://<redacted>")
        return if (scrubbed.length > MAX_CRASH_BYTES) {
            scrubbed.take(MAX_CRASH_BYTES) + "\n… (truncated)"
        } else {
            scrubbed
        }
    }

    fun install(context: Context) {
        val appContext = context.applicationContext
        val previousHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            try {
                val timestamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS Z", Locale.US)
                    .format(Date())
                val rawTrace = Log.getStackTraceString(throwable)
                val report = buildString {
                    append("Time: ").append(timestamp).append('\n')
                    append("Android: ").append(Build.VERSION.RELEASE)
                        .append(" (API ").append(Build.VERSION.SDK_INT).append(")\n")
                    append("Device: ").append(Build.MANUFACTURER)
                        .append(' ').append(Build.MODEL).append('\n')
                    append("Thread: ").append(thread.name).append('\n')
                    append('\n')
                    append(rawTrace)
                }
                crashFile(appContext).writeText(scrubSensitiveDetails(report, appContext), Charsets.UTF_8)
            } catch (_: Throwable) {
                // Never throw while recording a crash
            } finally {
                previousHandler?.uncaughtException(thread, throwable)
            }
        }
    }

    fun readLastCrash(context: Context): String? {
        return try {
            val file = crashFile(context)
            if (file.exists() && file.length() > 0L) {
                file.readText(Charsets.UTF_8).takeIf { it.isNotBlank() }
            } else {
                null
            }
        } catch (_: Throwable) {
            null
        }
    }

    fun clearLastCrash(context: Context) {
        try {
            val file = crashFile(context)
            if (file.exists()) {
                file.delete()
            }
        } catch (_: Throwable) {
            // Ignore cleanup failure
        }
    }
}
