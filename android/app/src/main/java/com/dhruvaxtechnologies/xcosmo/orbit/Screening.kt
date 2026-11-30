package com.dhruvaxtechnologies.xcosmo.orbit

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * On-phone conjunction screening of a few "primary" objects (the user's own) against the whole loaded
 * catalogue with SGP4 — the same idea as CelesTrak SOCRATES, which only knows public objects.
 *
 *  1. Apogee/perigee filter: only pairs whose altitude bands overlap (± threshold + margin) are kept.
 *  2. Time grid (60 s): positions & velocities of all candidates; for each primary/candidate pair the
 *     linear closest approach inside ±½ step is estimated (exact for straight-line relative motion).
 *  3. Pairs that come within threshold + 30 km are refined with a golden-section search on true SGP4.
 *
 * Pc is a rough estimate with an isotropic combined position error σ and a hard-body radius R
 * (Pc ≈ R²/(2σ²) · exp(−d²/(2σ²)), valid for R ≪ σ) — real operators use full covariances.
 */
object Screening {
    class Primary(val id: Int, val name: String, val el: OrbitalElements, val perigeeKm: Double, val apogeeKm: Double)
    class Secondary(val id: Int, val name: String, val el: OrbitalElements, val perigeeKm: Double, val apogeeKm: Double)

    data class Event(
        val primaryId: Int, val primaryName: String,
        val otherId: Int, val otherName: String,
        val tcaMs: Long, val missKm: Double, val relSpeedKmS: Double, val pc: Double,
    )

    fun pcEstimate(missKm: Double, sigmaKm: Double, hardBodyM: Double): Double {
        val r = hardBodyM / 1000.0
        val s2 = sigmaKm * sigmaKm
        return min(1.0, r * r / (2 * s2) * exp(-missKm * missKm / (2 * s2)))
    }

    /**
     * @param threads number of worker threads for propagation.
     * @param progress called with 0..1.
     */
    fun run(
        primaries: List<Primary>, catalog: List<Secondary>, startMs: Long, hours: Double,
        thresholdKm: Double, sigmaKm: Double, hardBodyM: Double, threads: Int,
        progress: (Double) -> Unit = {}, cancelled: () -> Boolean = { false },
    ): List<Event> {
        if (primaries.isEmpty()) return emptyList()
        val margin = thresholdKm + 25.0
        // candidates per primary (other primaries are candidates too)
        val all = LinkedHashMap<Int, Secondary>()
        for (s in catalog) all[s.id] = s
        for (p in primaries) all[p.id] = Secondary(p.id, p.name, p.el, p.perigeeKm, p.apogeeKm)
        val pool = all.values.toList()
        val candIdx = primaries.map { p ->
            pool.indices.filter { k ->
                val s = pool[k]
                s.id != p.id && s.apogeeKm + margin >= p.perigeeKm && s.perigeeKm - margin <= p.apogeeKm
            }.toIntArray()
        }
        val used = candIdx.flatMap { it.toList() }.toSortedSet().toIntArray()
        val usedPos = HashMap<Int, Int>(used.size * 2).also { m -> used.forEachIndexed { i, k -> m[k] = i } }
        val sgps = arrayOfNulls<Sgp4>(pool.size)
        for (k in used) sgps[k] = runCatching { Sgp4(pool[k].el) }.getOrNull()
        val prim = primaries.map { runCatching { Sgp4(it.el) }.getOrNull() }

        val step = 60.0
        val nSteps = (hours * 3600 / step).toInt()
        val jd0 = Astro.jdFromMillis(startMs)
        val pos = Array(used.size) { DoubleArray(6) }
        val ok = BooleanArray(used.size)
        val pp = Array(primaries.size) { DoubleArray(6) }
        val pok = BooleanArray(primaries.size)
        // flagged (primary, candidate, approx time s)
        val flagged = HashMap<Long, Double>()
        val flagMinD = HashMap<Long, Double>()
        val nThreads = threads.coerceIn(1, 16)
        val exec = java.util.concurrent.Executors.newFixedThreadPool(nThreads)
        try {
            for (si in 0..nSteps) {
                if (cancelled()) throw InterruptedException()
                val t = si * step
                val jd = jd0 + t / 86400.0
                // propagate candidates in parallel chunks
                val chunk = (used.size + nThreads - 1) / nThreads
                val futures = (0 until nThreads).map { th ->
                    exec.submit {
                        val r = DoubleArray(3); val v = DoubleArray(3)
                        val from = th * chunk; val to = min(used.size, from + chunk)
                        for (u in from until to) {
                            val s = sgps[used[u]]
                            if (s != null && s.propagateJd(jd, r, v)) {
                                val o = pos[u]; o[0] = r[0]; o[1] = r[1]; o[2] = r[2]; o[3] = v[0]; o[4] = v[1]; o[5] = v[2]; ok[u] = true
                            } else ok[u] = false
                        }
                    }
                }
                futures.forEach { it.get() }
                run {
                    val r = DoubleArray(3); val v = DoubleArray(3)
                    for ((i, s) in prim.withIndex()) {
                        if (s != null && s.propagateJd(jd, r, v)) { val o = pp[i]; o[0] = r[0]; o[1] = r[1]; o[2] = r[2]; o[3] = v[0]; o[4] = v[1]; o[5] = v[2]; pok[i] = true }
                        else pok[i] = false
                    }
                }
                for (i in primaries.indices) {
                    if (!pok[i]) continue
                    val a = pp[i]
                    for (k in candIdx[i]) {
                        val u = usedPos[k] ?: continue
                        if (!ok[u]) continue
                        val b = pos[u]
                        val dx = b[0] - a[0]; val dy = b[1] - a[1]; val dz = b[2] - a[2]
                        // quick reject: cannot get within margin during ±½ step at ≤ 16 km/s
                        val d2 = dx * dx + dy * dy + dz * dz
                        if (d2 > (margin + 8.0 * step) * (margin + 8.0 * step)) continue
                        val vx = b[3] - a[3]; val vy = b[4] - a[4]; val vz = b[5] - a[5]
                        val vv = vx * vx + vy * vy + vz * vz
                        var ts = if (vv > 0) -(dx * vx + dy * vy + dz * vz) / vv else 0.0
                        ts = ts.coerceIn(-step / 2 - 1, step / 2 + 1)
                        val ex = dx + vx * ts; val ey = dy + vy * ts; val ez = dz + vz * ts
                        val dmin = sqrt(ex * ex + ey * ey + ez * ez)
                        if (dmin < margin) {
                            val tc = t + ts
                            val key = ((i.toLong() * 10_000_000L + k) * 100_000L) + (tc / 600.0).toLong()
                            val prev = flagMinD[key]
                            if (prev == null || dmin < prev) { flagMinD[key] = dmin; flagged[key] = tc }
                        }
                    }
                }
                if (si % 20 == 0) progress(si.toDouble() / max(1, nSteps))
            }
        } finally { exec.shutdownNow() }

        // refine with golden-section search on true SGP4
        val events = ArrayList<Event>()
        val r1 = DoubleArray(3); val v1 = DoubleArray(3); val r2 = DoubleArray(3); val v2 = DoubleArray(3)
        for ((key, tc) in flagged) {
            val pair = key / 100_000L
            val i = (pair / 10_000_000L).toInt(); val k = (pair % 10_000_000L).toInt()
            val sa = prim[i] ?: continue; val sb = sgps[k] ?: continue
            fun dist(t: Double): Double {
                val jd = jd0 + t / 86400.0
                if (!sa.propagateJd(jd, r1, v1) || !sb.propagateJd(jd, r2, v2)) return Double.MAX_VALUE
                return sqrt((r1[0] - r2[0]).let { it * it } + (r1[1] - r2[1]).let { it * it } + (r1[2] - r2[2]).let { it * it })
            }
            var lo = tc - step; var hi = tc + step
            val g = 0.6180339887
            var x1 = hi - g * (hi - lo); var x2 = lo + g * (hi - lo)
            var f1 = dist(x1); var f2 = dist(x2)
            repeat(60) {
                if (f1 < f2) { hi = x2; x2 = x1; f2 = f1; x1 = hi - g * (hi - lo); f1 = dist(x1) }
                else { lo = x1; x1 = x2; f1 = f2; x2 = lo + g * (hi - lo); f2 = dist(x2) }
            }
            val tBest = (lo + hi) / 2
            if (tBest < 0 || tBest > hours * 3600) continue
            val d = dist(tBest)
            if (d > thresholdKm) continue
            val rel = sqrt((v1[0] - v2[0]).let { it * it } + (v1[1] - v2[1]).let { it * it } + (v1[2] - v2[2]).let { it * it })
            val p = primaries[i]; val o = pool[k]
            events += Event(p.id, p.name, o.id, o.name, startMs + (tBest * 1000).toLong(), d, rel, pcEstimate(d, sigmaKm, hardBodyM))
        }
        progress(1.0)
        // drop duplicates (same pair within 5 min), keep the closest
        return events.sortedBy { it.missKm }
            .fold(ArrayList<Event>()) { acc, e ->
                if (acc.none { it.primaryId == e.primaryId && it.otherId == e.otherId && abs(it.tcaMs - e.tcaMs) < 300_000 }) acc += e
                acc
            }.sortedBy { it.tcaMs }
    }
}
