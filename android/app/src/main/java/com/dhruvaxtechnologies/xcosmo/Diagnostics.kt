package com.dhruvaxtechnologies.xcosmo

import android.content.Context
import android.os.Build
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Small on-phone diagnostics: the last crash (if the app ever closes unexpectedly) and recent globe
 * problems. Nothing is sent anywhere automatically — the user can share the report from the app.
 */
object Diagnostics {
    private var dir: File? = null
    private val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)

    fun install(ctx: Context) {
        dir = File(ctx.filesDir, "diag").apply { mkdirs() }
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            runCatching {
                val sw = StringWriter(); e.printStackTrace(PrintWriter(sw))
                File(dir, "crash.txt").writeText(header() + "Thread: ${t.name}\n" + sw.toString() + "\nRecent log:\n" + recent())
            }
            previous?.uncaughtException(t, e)
        }
    }

    private fun header() = "XCosmo ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) · Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}) · " +
        "${Build.MANUFACTURER} ${Build.MODEL} · ${fmt.format(Date())}\n"

    @Synchronized fun log(msg: String) {
        val d = dir ?: return
        runCatching {
            val f = File(d, "log.txt")
            if (f.length() > 64_000) f.writeText(f.readText().takeLast(32_000))
            f.appendText(fmt.format(Date()) + "  " + msg + "\n")
        }
    }

    private fun recent(): String = runCatching { File(dir, "log.txt").readText().takeLast(6000) }.getOrDefault("")

    /** Crash report from the previous run, or null. */
    fun pendingCrash(): String? = dir?.let { File(it, "crash.txt") }?.takeIf { it.exists() }?.readText()
    fun clearCrash() { dir?.let { File(it, "crash.txt").delete() } }

    /** Full report for "Send diagnostics" in Settings. */
    fun report(): String = header() + (pendingCrash()?.let { "\nLast crash:\n$it\n" } ?: "") + "\nRecent log:\n" + recent()
}
