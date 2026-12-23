package com.dhruvaxtechnologies.xcosmo.data

import com.dhruvaxtechnologies.xcosmo.BuildConfig
import com.dhruvaxtechnologies.xcosmo.Diagnostics
import com.dhruvaxtechnologies.xcosmo.Graph
import com.dhruvaxtechnologies.xcosmo.report.Reporter
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import org.json.JSONObject
import java.time.Instant

enum class Level { OK, WARN, FAIL, INFO }

/** One line of System health: a part of the app, how it is doing, and a plain-words detail. */
data class Check(val part: String, val level: Level, val detail: String, val ms: Long = -1)

/** What the GitHub feed job last reported (feed/v1/status.json). */
data class ServerStatus(
    val generatedMs: Long,
    val lastFullMs: Long,
    val gpFresh: Int,
    val gpTotal: Int,
    val objects: Int,
    val satcatRows: Int,
    val explainers: Int,
    val errors: List<String>,
)

/**
 * Checks every part XCosmo depends on: what is stored on this phone, the GitHub feed (mirror and
 * explainers, filled by the "feed" workflow), and a small live request to each outside data provider.
 */
object Health {
    private const val H = 3_600_000L

    private fun age(ms: Long): String {
        if (ms <= 0) return "never"
        val m = (System.currentTimeMillis() - ms) / 60_000
        return when {
            m < 1 -> "just now"
            m < 60 -> "$m min ago"
            m < 48 * 60 -> "${m / 60} h ago"
            else -> "${m / 1440} days ago"
        }
    }

    // ------------------------------------------------------------------ on this phone (no network)
    fun phone(): List<Check> {
        val p = Graph.prefs
        val out = mutableListOf<Check>()
        val catAt = p.getLong("cat_updated")
        val n = Graph.catalog.size
        val src = when (p.getString("cat_source")) { "mirror" -> "XCosmo mirror (CelesTrak was unavailable)"; "celestrak" -> "CelesTrak"; else -> "—" }
        val catAge = System.currentTimeMillis() - catAt
        out += Check("Satellite catalogue",
            when { n == 0 -> Level.FAIL; catAge > 24 * H -> Level.WARN; else -> Level.OK },
            "$n objects · updated ${age(catAt)} · from $src" +
                (p.getString("cat_last_error")?.let { "\nLast problem: $it" } ?: ""))
        val blocked = p.getLong("celestrak_block_until")
        if (blocked > System.currentTimeMillis())
            out += Check("CelesTrak pause", Level.INFO,
                "CelesTrak answered with an error earlier, so the app waits until ${com.dhruvaxtechnologies.xcosmo.ui.Fmt.time(blocked)} before asking again (their rule). The mirror is used meanwhile.")
        val launches = Graph.launches.state.value
        out += Check("Launches", if (launches.upcoming.isEmpty()) Level.WARN else Level.OK,
            "${launches.upcoming.size} upcoming in the list")
        val cfg = Graph.feed.config.value
        val ex = Graph.feed.explainers.value.size
        out += Check("Explainers (AI texts)", if (ex == 0) Level.WARN else Level.OK,
            "$ex texts on the phone · feed made ${cfg.generatedAt?.let { runCatching { age(Instant.parse(it).toEpochMilli()) }.getOrNull() } ?: "—"}")
        val anyAlerts = p.passAlerts.value || p.launchAlerts.value || p.collisionAlerts.value || p.eventAlerts.value || p.issAlerts.value
        val bg = p.getLong("bg_run_at")
        out += Check("Background refresh & alerts",
            when { !anyAlerts -> Level.INFO; bg == 0L -> Level.INFO; System.currentTimeMillis() - bg > 30 * H -> Level.WARN; else -> Level.OK },
            if (!anyAlerts) "Not needed: every alert is switched off" else
                "Last ran ${age(bg)} (planned every ~6 h when online; the phone's battery saver can delay it)")
        out += Check("Google Play store connection",
            if (Graph.billing.devEdition || Graph.billing.state.value == "connected") Level.OK else Level.INFO,
            Graph.billing.state.value)
        val crashAt = Diagnostics.lastCrashAt()
        out += Check("App crashes on this phone", if (crashAt > 0 && System.currentTimeMillis() - crashAt < 7 * 24 * H) Level.WARN else Level.OK,
            if (crashAt > 0) "Last crash ${age(crashAt)}" else "None recorded")
        val d = Reporter.delivery.value
        out += Check("Reports to the developer",
            when { !d.configured -> Level.WARN; d.lastError != null && d.pending > 0 -> Level.FAIL; else -> Level.OK },
            when {
                !d.configured -> "Automatic sending is not set up yet (${d.pending} waiting on this phone)"
                d.pending > 0 && d.lastError != null -> "${d.pending} waiting · last try ${age(d.lastAttemptAt)} failed: ${d.lastError}"
                d.pending > 0 -> "${d.pending} waiting for internet"
                else -> "All sent (${d.sentTotal} so far, last ${age(d.lastSentAt)})"
            })
        return out
    }

    // ------------------------------------------------------------------ GitHub feed (server side)
    suspend fun server(): Pair<Check, ServerStatus?> {
        val t0 = System.currentTimeMillis()
        return try {
            val r = Net.get(BuildConfig.FEED_BASE_URL + "status.json", timeoutMs = 20000)
            val ms = System.currentTimeMillis() - t0
            if (!r.ok) return Check("XCosmo feed (GitHub)", Level.FAIL, "HTTP ${r.code}", ms) to null
            val o = JSONObject(r.body)
            val gen = runCatching { Instant.parse(o.optString("generated").replace("+00:00", "Z")).toEpochMilli() }.getOrDefault(0L)
            val notes = o.optJSONArray("notes")?.let { a -> List(a.length()) { a.optString(it) } }.orEmpty()
            val errors = o.optJSONArray("errors")?.let { a -> List(a.length()) { a.optString(it) } }.orEmpty()
            val gp = notes.firstOrNull { it.startsWith("gp mirror:") }
            val m = gp?.let { Regex("""(\d+)/(\d+) groups fresh, (\d+) objects""").find(it) }
            val sat = notes.firstOrNull { it.startsWith("satcat-min:") }?.let { Regex("""(\d+)""").find(it)?.value?.toIntOrNull() } ?: 0
            val exN = notes.firstOrNull { it.startsWith("explainers:") }?.let { Regex("""(\d+) items""").find(it)?.groupValues?.get(1)?.toIntOrNull() } ?: -1
            val full = o.optString("last_full").takeIf { it.isNotBlank() }
                ?.let { runCatching { Instant.parse(it.replace("+00:00", "Z")).toEpochMilli() }.getOrNull() } ?: 0L
            val st = ServerStatus(gen, full, m?.groupValues?.get(1)?.toIntOrNull() ?: 0, m?.groupValues?.get(2)?.toIntOrNull() ?: 0,
                m?.groupValues?.get(3)?.toIntOrNull() ?: 0, sat, exN, errors)
            val old = System.currentTimeMillis() - gen
            val lvl = when { gen == 0L || old > 36 * H -> Level.FAIL; old > 14 * H || st.gpFresh < st.gpTotal -> Level.WARN; else -> Level.OK }
            Check("XCosmo feed (GitHub)", lvl, "Last run ${age(gen)} · ${errors.size} problem(s) reported", ms) to st
        } catch (e: Exception) {
            Check("XCosmo feed (GitHub)", Level.FAIL, e.message ?: e.javaClass.simpleName) to null
        }
    }

    // ------------------------------------------------------------------ live outside providers
    private suspend fun probe(part: String, url: String, expect: (String) -> Boolean): Check {
        val t0 = System.currentTimeMillis()
        return try {
            val r = Net.get(url, timeoutMs = 20000, maxBytes = 4 * 1024 * 1024)
            val ms = System.currentTimeMillis() - t0
            when {
                r.code == 200 && expect(r.body) -> Check(part, if (ms > 8000) Level.WARN else Level.OK, if (ms > 8000) "Answering, but slowly" else "Answering", ms)
                r.code == 200 -> Check(part, Level.WARN, "Answered, but not with the expected data", ms)
                r.code == 429 -> Check(part, Level.WARN, "Busy: too many requests right now (HTTP 429)", ms)
                else -> Check(part, Level.FAIL, "HTTP ${r.code}", ms)
            }
        } catch (e: Exception) {
            Check(part, Level.FAIL, e.message ?: e.javaClass.simpleName, System.currentTimeMillis() - t0)
        }
    }

    suspend fun live(): List<Check> = coroutineScope {
        val p = Graph.prefs
        val list = mutableListOf(
            async {
                if (System.currentTimeMillis() < p.getLong("celestrak_block_until"))
                    Check("CelesTrak (orbits)", Level.INFO, "Not asked now: the app is respecting CelesTrak's wait time")
                else probe("CelesTrak (orbits)", "https://celestrak.org/NORAD/elements/gp.php?CATNR=25544&FORMAT=json") { it.contains("OBJECT_NAME") }
            },
            async { probe("Launch Library 2 (launches)", "https://ll.thespacedevs.com/2.3.0/launches/upcoming/?limit=1&mode=list") { it.contains("\"results\"") } },
            async { probe("NOAA (space weather)", "https://services.swpc.noaa.gov/json/planetary_k_index_1m.json") { it.trimStart().startsWith("[") } },
            async { probe("NASA/JPL (asteroids)", "https://ssd-api.jpl.nasa.gov/cad.api?dist-max=0.05&limit=1") { it.contains("\"signature\"") } },
            async { probe("Open-Meteo (place search)", "https://geocoding-api.open-meteo.com/v1/search?name=Delhi&count=1") { it.contains("results") } },
            async { probe("Wikidata (payload info)", "https://www.wikidata.org/w/api.php?action=wbgetentities&format=json&props=labels&ids=Q2&languages=en") { it.contains("entities") } },
        )
        list.awaitAll()
    }
}
