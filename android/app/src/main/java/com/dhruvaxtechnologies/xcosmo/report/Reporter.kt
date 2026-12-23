package com.dhruvaxtechnologies.xcosmo.report

import android.content.Context
import android.os.Build
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.dhruvaxtechnologies.xcosmo.BuildConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.tasks.await
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.Instant
import java.util.concurrent.TimeUnit

/**
 * Sends crash and problem reports to the developer automatically, in the background.
 * Reports are written to a small outbox on the phone first (works even while the app is crashing,
 * and offline), then delivered to Firestore (collection xc_reports) as soon as there is internet.
 * Anonymous: app version, Android version, phone model and the technical text only.
 */
object Reporter {
    data class Delivery(
        val configured: Boolean,
        val pending: Int,
        val sentTotal: Int,
        val lastSentAt: Long,
        val lastAttemptAt: Long,
        val lastError: String?,
    )

    private const val MAX_QUEUE = 30
    private const val MAX_PER_DAY = 15
    private var dir: File? = null
    private var ctx: Context? = null
    private val _delivery = MutableStateFlow(Delivery(false, 0, 0, 0, 0, null))
    val delivery: StateFlow<Delivery> = _delivery

    fun init(context: Context) {
        ctx = context.applicationContext
        dir = File(context.filesDir, "diag").apply { mkdirs() }
        publish()
        if (pending() > 0) scheduleFlush()
    }

    private fun sp() = ctx!!.getSharedPreferences("xc_reports", Context.MODE_PRIVATE)
    private fun queueFile() = File(dir, "outbox.json")

    @Synchronized private fun read(): MutableList<JSONObject> = runCatching {
        val f = queueFile()
        if (!f.exists()) return@runCatching mutableListOf<JSONObject>()
        val a = JSONArray(f.readText())
        MutableList(a.length()) { a.getJSONObject(it) }
    }.getOrDefault(mutableListOf())

    @Synchronized private fun write(list: List<JSONObject>) {
        runCatching { queueFile().writeText(JSONArray(list.takeLast(MAX_QUEUE)).toString()) }
    }

    fun pending(): Int = read().size

    /** First lines of a stack trace: same problem, same signature. */
    fun signature(text: String): String = text.lineSequence()
        .map { it.trim() }
        .filter { it.isNotBlank() && !it.startsWith("XCosmo ") && !it.startsWith("Thread:") }
        .take(3).joinToString(" | ").take(300)

    /**
     * Queue a report. Safe to call from the crash handler (file I/O only, no network, no locks held long).
     * The same problem queued again just raises its count instead of adding a copy.
     */
    @Synchronized fun enqueue(code: String, message: String, severity: String = "error") {
        if (dir == null) return
        val day = java.time.LocalDate.now().toString()
        val sp = sp()
        val n = if (sp.getString("day", "") == day) sp.getInt("day_n", 0) else 0
        if (n >= MAX_PER_DAY) return
        sp.edit().putString("day", day).putInt("day_n", n + 1).apply()
        val sig = signature(message)
        val q = read()
        val same = q.firstOrNull { it.optString("code") == code && it.optString("sig") == sig }
        if (same != null) {
            same.put("count", same.optInt("count", 1) + 1)
            same.put("created_at", Instant.now().toString())
        } else {
            q += JSONObject()
                .put("code", code.take(40))
                .put("message", message.take(3900))
                .put("severity", severity)
                .put("sig", sig)
                .put("count", 1)
                .put("created_at", Instant.now().toString())
        }
        write(q)
        publish()
    }

    /** Deliver in the background as soon as the phone is online (retries with back-off). */
    fun scheduleFlush() {
        val c = ctx ?: return
        runCatching {
            val req = OneTimeWorkRequestBuilder<ReportWorker>()
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 1, TimeUnit.MINUTES)
                .build()
            WorkManager.getInstance(c).enqueueUniqueWork("xc_reports", ExistingWorkPolicy.KEEP, req)
        }
    }

    /** Sends everything queued. Returns true when nothing is left to send. */
    suspend fun flush(): Boolean {
        val c = ctx ?: return false
        val q = read()
        if (q.isEmpty()) { publish(); return true }
        if (!FirebaseBridge.init(c)) {
            note("Not set up yet: the Firebase App ID is missing in app-config.properties")
            return false
        }
        return try {
            val auth = FirebaseBridge.auth() ?: error("Firebase sign-in unavailable")
            val user = auth.currentUser ?: auth.signInAnonymously().await().user ?: error("anonymous sign-in failed")
            val db = FirebaseBridge.db() ?: error("Firestore unavailable")
            var sent = 0
            for (r in q) {
                val doc = hashMapOf<String, Any?>(
                    "code" to r.optString("code"),
                    "message" to r.optString("message"),
                    "severity" to r.optString("severity", "error"),
                    "count" to r.optInt("count", 1),
                    "app_version" to "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                    "build" to if (BuildConfig.DEV_UNLOCK) "dev" else BuildConfig.BUILD_TYPE,
                    "android" to "${Build.VERSION.RELEASE} / SDK ${Build.VERSION.SDK_INT}",
                    "device" to "${Build.MANUFACTURER} ${Build.MODEL}".take(80),
                    "created_at" to r.optString("created_at"),
                    "uid" to user.uid,
                    "resolved" to false,
                )
                db.collection("xc_reports").add(doc).await()
                sent++
                synchronized(this) { write(read().filterNot { it.optString("sig") == r.optString("sig") && it.optString("code") == r.optString("code") }) }
            }
            sp().edit().putInt("sent_total", sp().getInt("sent_total", 0) + sent).putLong("last_sent", System.currentTimeMillis()).apply()
            note(null)
            true
        } catch (e: Exception) {
            note((e.message ?: e.javaClass.simpleName).take(200))
            false
        }
    }

    private fun note(error: String?) {
        sp().edit().putLong("last_attempt", System.currentTimeMillis()).putString("last_error", error).apply()
        publish()
    }

    private fun publish() {
        if (ctx == null) return
        val sp = sp()
        _delivery.value = Delivery(FirebaseBridge.configured, pending(), sp.getInt("sent_total", 0),
            sp.getLong("last_sent", 0), sp.getLong("last_attempt", 0), sp.getString("last_error", null))
    }
}

class ReportWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        if (!FirebaseBridge.configured) return Result.success()      // nothing can be sent until set up
        return if (Reporter.flush()) Result.success() else if (runAttemptCount < 8) Result.retry() else Result.success()
    }
}
