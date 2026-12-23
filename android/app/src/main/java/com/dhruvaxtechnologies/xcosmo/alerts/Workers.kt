package com.dhruvaxtechnologies.xcosmo.alerts

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.dhruvaxtechnologies.xcosmo.Graph
import com.dhruvaxtechnologies.xcosmo.data.SkyEvents
import com.dhruvaxtechnologies.xcosmo.i18n.T
import com.dhruvaxtechnologies.xcosmo.orbit.Astro
import com.dhruvaxtechnologies.xcosmo.orbit.Observer
import com.dhruvaxtechnologies.xcosmo.orbit.PassFinder
import com.dhruvaxtechnologies.xcosmo.ui.Fmt
import org.json.JSONArray
import java.util.concurrent.TimeUnit

object Workers {
    fun schedulePeriodic(ctx: Context) {
        val req = PeriodicWorkRequestBuilder<RefreshWorker>(6, TimeUnit.HOURS, 1, TimeUnit.HOURS)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        WorkManager.getInstance(ctx).enqueueUniquePeriodicWork("refresh", ExistingPeriodicWorkPolicy.KEEP, req)
    }

    /** Re-plan alerts soon (e.g. after pins / location / settings changed). */
    fun replanSoon(ctx: Context) {
        val req = OneTimeWorkRequestBuilder<PlanWorker>().setInitialDelay(5, TimeUnit.SECONDS).build()
        WorkManager.getInstance(ctx).enqueueUniqueWork("plan", ExistingWorkPolicy.REPLACE, req)
    }
}

/** Every ~6 h: refresh data, check collision watch, plan the next 36 h of alerts. */
class RefreshWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val p = Graph.prefs
        p.putLong("bg_run_at", System.currentTimeMillis())        // shown in System health
        val anyAlerts = p.passAlerts.value || p.launchAlerts.value || p.collisionAlerts.value || p.eventAlerts.value || p.issAlerts.value
        if (!anyAlerts) return Result.success()
        if (Graph.catalog.size == 0) Graph.catalog.loadFromDisk()
        runCatching { Graph.catalog.refresh() }
        runCatching { Graph.launches.load() }
        runCatching { Graph.feed.refresh() }
        if (Graph.fullAccess && p.collisionAlerts.value && p.pins.value.isNotEmpty()) {
            runCatching { CollisionAlerts.check(applicationContext) }
        }
        AlertPlanner.plan(applicationContext)
        p.putLong("bg_refresh_at", System.currentTimeMillis())   // shown in System health
        return Result.success()
    }
}

class PlanWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        if (Graph.catalog.size == 0) Graph.catalog.loadFromDisk()
        AlertPlanner.plan(applicationContext)
        return Result.success()
    }
}

object CollisionAlerts {
    suspend fun check(ctx: Context) {
        val p = Graph.prefs
        val lang = p.language.value.ifBlank { "en" }
        val fresh = Graph.watch.refresh(force = false)
        val seen = (p.getString("coll_seen") ?: "").split('|').toMutableSet()
        val thr = p.collisionKmThreshold.value.toDouble()
        for (c in fresh) {
            if (c.key in seen) continue
            if (c.rangeKm > thr && c.maxProb < 1e-4) continue
            seen += c.key
            val mine = if (c.id1 in p.pins.value) c.id1 else c.id2
            val me = if (mine == c.id1) c.name1 else c.name2
            val (_, other) = c.other(mine)
            Notifier.show(ctx, ("c" + c.key).hashCode(), Notifier.CH_COLLISION,
                T.tr(lang, "notif_coll_title", me),
                T.tr(lang, "notif_coll_text", other, Fmt.km(c.rangeKm, p.miles.value), Fmt.dateTime(c.tcaMs), Fmt.prob(c.maxProb)),
                open = "sat:$mine")
        }
        p.putString("coll_seen", seen.toList().takeLast(400).joinToString("|"))
        for (n in Graph.watch.checkOrbitChanges(Graph.catalog)) {
            Notifier.show(ctx, ("n${n.id}${n.kind}${n.text}").hashCode(), Notifier.CH_COLLISION, n.name, n.text, open = "sat:${n.id}")
        }
    }
}

/** Schedules local alarms 30 min (configurable) before passes, launches and sky events. */
object AlertPlanner {
    private const val MAX_ALARMS = 40

    fun plan(ctx: Context) {
        val p = Graph.prefs
        val am = ctx.getSystemService(AlarmManager::class.java) ?: return
        val lang = p.language.value.ifBlank { "en" }
        // cancel what we scheduled last time
        val old = runCatching { JSONArray(p.getString("alarm_ids") ?: "[]") }.getOrDefault(JSONArray())
        for (i in 0 until old.length()) {
            val id = old.getInt(i)
            val pi = PendingIntent.getBroadcast(ctx, id, Intent(ctx, AlarmReceiver::class.java),
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE)
            if (pi != null) { am.cancel(pi); pi.cancel() }
        }
        val now = System.currentTimeMillis()
        val lead = p.alertLeadMin.value * 60_000L
        val horizon = now + 36 * 3600_000L
        data class A(val at: Long, val ch: String, val title: String, val text: String, val open: String?)
        val list = ArrayList<A>()
        val full = Graph.fullAccess
        val place = p.place.value
        if (place != null) {
            val obs = Observer(place.lat, place.lon, place.altM / 1000)
            val start = Astro.jdFromMillis(now); val end = Astro.jdFromMillis(horizon)
            val minEl = p.minElevation.value.toDouble().coerceAtLeast(10.0)
            if (p.issAlerts.value) {
                for (sid in listOf(25544, 48274)) {   // ISS, Tiangong (CSS)
                    val e = Graph.catalog.get(sid) ?: continue
                    PassFinder.passes(e.el, obs, start, end, minEl).filter { it.visible || it.maxElDeg >= 45 }.forEach { ps ->
                        val t = Astro.millisFromJd(if (ps.visible) ps.visStartJd else ps.aosJd)
                        list += A(t - lead, Notifier.CH_PASS, T.tr(lang, "notif_pass_title", e.name, p.alertLeadMin.value.toString()),
                            T.tr(lang, "notif_pass_text", Fmt.time(t), Astro.compass(ps.aosAz), Math.round(ps.maxElDeg).toString(),
                                Astro.compass(ps.losAz)) + if (ps.visible) " · " + T.tr(lang, "visible_naked_eye") else "",
                            "sat:$sid")
                    }
                }
            }
            if (p.passAlerts.value && full) {
                for (id in p.pins.value.take(15)) {
                    if (id == 25544 || id == 48274) continue
                    val e = Graph.catalog.get(id) ?: continue
                    PassFinder.passes(e.el, obs, start, end, minEl).take(6).forEach { ps ->
                        val t = Astro.millisFromJd(ps.aosJd)
                        list += A(t - lead, Notifier.CH_PASS, T.tr(lang, "notif_pass_title", e.name, p.alertLeadMin.value.toString()),
                            T.tr(lang, "notif_pass_text", Fmt.time(t), Astro.compass(ps.aosAz), Math.round(ps.maxElDeg).toString(),
                                Astro.compass(ps.losAz)), "sat:$id")
                    }
                }
            }
            if (p.eventAlerts.value) {
                SkyEvents.upcoming(now, 2, obs).forEach { ev ->
                    val at = ev.timeMs - 12 * 3600_000L
                    if (at > now) list += A(at, Notifier.CH_EVENT, ev.title, ev.detail, "events")
                }
            }
        }
        if (p.launchAlerts.value) {
            Graph.launches.state.value.upcoming.filter { it.netMs in now..horizon && it.netPrecision.let { pr -> pr.isBlank() || pr.contains("Second", true) || pr.contains("Minute", true) } }
                .forEach { l ->
                    list += A(l.netMs - lead, Notifier.CH_LAUNCH, T.tr(lang, "notif_launch_title", l.name, p.alertLeadMin.value.toString()),
                        listOf(l.provider, l.location).filter { it.isNotBlank() }.joinToString(" · "), "launch:${l.id}")
                }
        }
        val chosen = list.filter { it.at > now + 30_000 }.sortedBy { it.at }.take(MAX_ALARMS)
        val ids = JSONArray()
        chosen.forEachIndexed { i, a ->
            val id = 7000 + i
            val intent = Intent(ctx, AlarmReceiver::class.java)
                .putExtra("ch", a.ch).putExtra("title", a.title).putExtra("text", a.text).putExtra("open", a.open)
                .putExtra("nid", (a.title + a.at).hashCode())
            val pi = PendingIntent.getBroadcast(ctx, id, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            val exact = Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()
            try {
                if (exact) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, a.at, pi)
                else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, a.at, pi)
            } catch (_: SecurityException) {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, a.at, pi)
            }
            ids.put(id)
        }
        p.putString("alarm_ids", ids.toString())
    }
}

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        Notifier.show(ctx, intent.getIntExtra("nid", 1), intent.getStringExtra("ch") ?: Notifier.CH_PASS,
            intent.getStringExtra("title") ?: "XCosmo", intent.getStringExtra("text") ?: "", intent.getStringExtra("open"))
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        Workers.replanSoon(ctx)
    }
}
