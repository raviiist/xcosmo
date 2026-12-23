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
 * Small on-phone diagnostics: the last crash (if the app ever closes unexpectedly) and a short log.
 * Crash reports are also queued for automatic, anonymous delivery to the developer (see report/Reporter).
 */
object Diagnostics {
    private var dir: File? = null
    private val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)

    fun install(ctx: Context) {
        dir = File(ctx.filesDir, "diag").apply { mkdirs() }
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            val sw = StringWriter(); runCatching { e.printStackTrace(PrintWriter(sw)) }
            val text = header() + "Thread: ${t.name}\n" + sw.toString()
            if (isPlayBillingGlitch(t, e)) {
                // A known fault inside Google's Play Billing library on its own background thread
                // ("This stopwatch is already running" after the Play Store service disconnects).
                // It does not touch XCosmo's data, so the app keeps running: report it, reconnect billing.
                runCatching { log("play billing glitch survived: $e") }
                runCatching { com.dhruvaxtechnologies.xcosmo.report.Reporter.enqueue("BILLING_GLITCH", text, "warning") }
                runCatching { com.dhruvaxtechnologies.xcosmo.report.Reporter.scheduleFlush() }
                runCatching { if (Graph.isReady) Graph.billing.recover() }
                return@setDefaultUncaughtExceptionHandler
            }
            runCatching { File(dir, "crash.txt").writeText(text + "\nRecent log:\n" + recent()) }
            runCatching {
                com.dhruvaxtechnologies.xcosmo.report.Reporter.enqueue("CRASH", text + "\nRecent log:\n" + recent().takeLast(1500), "error")
                File(dir, "crash.queued").writeText("1")
            }
            previous?.uncaughtException(t, e)
        }
    }

    /** Exceptions thrown inside the Play Billing library's own worker threads (never XCosmo code). */
    internal fun isPlayBillingGlitch(t: Thread, e: Throwable): Boolean {
        if (!t.name.startsWith("PlayBillingLibrary")) return false
        if (t == android.os.Looper.getMainLooper().thread) return false
        // our own code at the top of the trace = a real XCosmo bug, let it be a normal crash
        return e.stackTrace.take(3).none { it.className.startsWith("com.dhruvaxtechnologies") }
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

    /** Time of the crash file (0 if none). */
    fun lastCrashAt(): Long = dir?.let { File(it, "crash.txt") }?.takeIf { it.exists() }?.lastModified() ?: 0L

    /** Crash report from the previous run, or null. */
    fun pendingCrash(): String? = dir?.let { File(it, "crash.txt") }?.takeIf { it.exists() }?.readText()
    fun clearCrash() { dir?.let { File(it, "crash.txt").delete(); File(it, "crash.queued").delete() } }

    /** A crash saved by an older version (before automatic reports) is queued once, at the next start. */
    fun queueOldCrash() {
        val d = dir ?: return
        val c = File(d, "crash.txt")
        val q = File(d, "crash.queued")
        if (!c.exists() || q.exists()) return
        runCatching {
            com.dhruvaxtechnologies.xcosmo.report.Reporter.enqueue("CRASH", c.readText().take(3900), "error")
            q.writeText("1")
            com.dhruvaxtechnologies.xcosmo.report.Reporter.scheduleFlush()
        }
    }

    /** Full report for "Send diagnostics" in Settings. */
    fun report(): String = header() + (pendingCrash()?.let { "\nLast crash:\n$it\n" } ?: "") + "\nRecent log:\n" + recent()
}
