package com.dhruvaxtechnologies.xcosmo.data

import com.dhruvaxtechnologies.xcosmo.orbit.Astro
import com.dhruvaxtechnologies.xcosmo.orbit.ObjectKind
import com.dhruvaxtechnologies.xcosmo.orbit.Observer
import com.dhruvaxtechnologies.xcosmo.orbit.OrbitClass
import com.dhruvaxtechnologies.xcosmo.orbit.Pass
import com.dhruvaxtechnologies.xcosmo.orbit.PassFinder
import com.dhruvaxtechnologies.xcosmo.orbit.Sgp4
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicInteger

/** A pass plus what we know about the object (for filters / colours). */
data class PassItem(val pass: Pass, val kind: ObjectKind, val cls: OrbitClass, val groups: Set<String>)

data class PassQuery(val lat: Double, val lon: Double, val altM: Double, val placeName: String,
                     val refMs: Long, val beforeH: Double, val afterH: Double, val minEl: Int, val catalogVersion: Int)

data class PassState(
    val query: PassQuery? = null,
    val items: List<PassItem> = emptyList(),
    val running: Boolean = false,
    val progress: Float = 0f,
    val computedMs: Long = 0,
    val objectsScanned: Int = 0,
)

data class AboveNow(val count: Int, val leo: Int, val meo: Int, val geo: Int, val debris: Int, val visibleNow: Int,
                    val brightest: List<Pair<CatalogEntry, Double>>, val atMs: Long)

/** Runs pass predictions for the whole catalogue on all CPU cores. */
class PassService(private val catalog: CatalogRepo) {
    val state = MutableStateFlow(PassState())
    val above = MutableStateFlow<AboveNow?>(null)
    @Volatile private var current: Job? = null

    suspend fun compute(q: PassQuery, ids: Collection<Int>? = null): List<PassItem> = withContext(Dispatchers.Default) {
        val s = state.value
        if (ids == null && s.query == q && !s.running && s.items.isNotEmpty()) return@withContext s.items
        val entries = (ids?.mapNotNull { catalog.get(it) } ?: catalog.all().toList())
        if (ids == null) state.value = PassState(query = q, running = true, progress = 0f)
        val obs = Observer(q.lat, q.lon, q.altM / 1000.0)
        val start = Astro.jdFromMillis(q.refMs - (q.beforeH * 3600_000).toLong())
        val end = Astro.jdFromMillis(q.refMs + (q.afterH * 3600_000).toLong())
        val cores = Runtime.getRuntime().availableProcessors().coerceIn(2, 8)
        val chunks = entries.chunked(((entries.size + cores - 1) / cores).coerceAtLeast(1))
        val done = AtomicInteger(0)
        val total = entries.size.coerceAtLeast(1)
        val results = coroutineScope {
            chunks.map { chunk ->
                async {
                    val out = ArrayList<PassItem>()
                    for (e in chunk) {
                        ensureActive()
                        val sgp = runCatching { Sgp4(e.el) }.getOrNull()
                        if (sgp != null && sgp.error == 0) {
                            // skip objects whose elements are too old to trust (> 30 days)
                            if (e.epochAgeDays < 30) {
                                for (p in PassFinder.passes(e.el, obs, start, end, q.minEl.toDouble(), sgp)) {
                                    out += PassItem(p, e.kind, e.cls, e.groups)
                                }
                            }
                        }
                        val d = done.incrementAndGet()
                        if (ids == null && d % 400 == 0) state.value = state.value.copy(progress = d.toFloat() / total, objectsScanned = d)
                    }
                    out
                }
            }.awaitAll()
        }
        val all = results.flatten().sortedBy { it.pass.tcaJd }
        if (ids == null) state.value = PassState(query = q, items = all, running = false, progress = 1f,
            computedMs = System.currentTimeMillis(), objectsScanned = total)
        all
    }

    /** How many objects are above the horizon right now at [obs] (one SGP4 call per object). */
    suspend fun aboveNow(obs: Observer): AboveNow = withContext(Dispatchers.Default) {
        val nowMs = System.currentTimeMillis()
        val jd = Astro.jdFromMillis(nowMs)
        val sunEl = Astro.sunElevation(obs, jd)
        val all = catalog.all().toList()
        val cores = Runtime.getRuntime().availableProcessors().coerceIn(2, 8)
        val parts = coroutineScope {
            all.chunked(((all.size + cores - 1) / cores).coerceAtLeast(1)).map { chunk ->
                async {
                    val r = DoubleArray(3); val v = DoubleArray(3); val ecef = DoubleArray(3)
                    val hits = ArrayList<Triple<CatalogEntry, Double, Boolean>>()
                    for (e in chunk) {
                        if (e.epochAgeDays > 30) continue
                        val sgp = runCatching { Sgp4(e.el) }.getOrNull() ?: continue
                        if (!sgp.propagateJd(jd, r, v)) continue
                        Astro.temeToEcef(r, jd, ecef)
                        val la = Astro.lookAngles(obs, ecef)
                        if (la[1] > 0) hits += Triple(e, la[1], Astro.isSunlit(r, jd))
                    }
                    hits
                }
            }.awaitAll()
        }.flatten()
        val res = AboveNow(
            count = parts.size,
            leo = parts.count { it.first.cls == OrbitClass.LEO },
            meo = parts.count { it.first.cls == OrbitClass.MEO },
            geo = parts.count { it.first.cls == OrbitClass.GEO },
            debris = parts.count { it.first.kind == ObjectKind.DEBRIS },
            visibleNow = if (sunEl < -6) parts.count { it.third && it.first.cls == OrbitClass.LEO } else 0,
            brightest = parts.filter { it.first.kind == ObjectKind.STATION || "visual" in it.first.groups }
                .sortedByDescending { it.second }.take(5).map { it.first to it.second },
            atMs = nowMs,
        )
        above.value = res
        res
    }
}
