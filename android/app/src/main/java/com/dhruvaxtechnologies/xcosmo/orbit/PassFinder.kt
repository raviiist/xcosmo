package com.dhruvaxtechnologies.xcosmo.orbit

import kotlin.math.max
import kotlin.math.min

/** One pass of an object over an observer. Times are UTC Julian dates. */
data class Pass(
    val noradId: Int,
    val name: String,
    val aosJd: Double,
    val tcaJd: Double,
    val losJd: Double,
    val maxElDeg: Double,
    val aosAz: Double,
    val tcaAz: Double,
    val losAz: Double,
    val minRangeKm: Double,
    val altKmAtMax: Double,
    /** Sunlit object in a dark sky (Sun below −6°) at some point of the pass. */
    val visible: Boolean,
    /** Start/end of the naked-eye-visible part, when [visible]. */
    val visStartJd: Double = 0.0,
    val visEndJd: Double = 0.0,
    /** Object stays above the horizon for the whole window (GEO, some MEO): no rise/set. */
    val stationary: Boolean = false,
    /** AOS / LOS lie outside the search window (pass already in progress / not finished). */
    val startsBeforeWindow: Boolean = false,
    val endsAfterWindow: Boolean = false,
) {
    val durationMin: Double get() = (losJd - aosJd) * 1440.0
}

/** A sampled point of a pass for the sky plot. */
data class SkyPoint(val jd: Double, val az: Double, val el: Double, val sunlit: Boolean)

object PassFinder {
    private const val SEC = 1.0 / 86400.0

    /**
     * Finds all passes of [el] above [minElDeg] for observer [obs] between [startJd] and [endJd].
     * Uses look-ahead skipping so a whole day costs roughly 150–400 propagations per LEO object.
     */
    fun passes(el: OrbitalElements, obs: Observer, startJd: Double, endJd: Double,
               minElDeg: Double = 0.0, sgpIn: Sgp4? = null, maxPasses: Int = 200): List<Pass> {
        val sgp = sgpIn ?: runCatching { Sgp4(el) }.getOrNull() ?: return emptyList()
        if (sgp.error != 0) return emptyList()
        val period = sgp.periodMinutes
        val r = DoubleArray(3); val v = DoubleArray(3); val e = DoubleArray(3)
        fun look(jd: Double): DoubleArray? {
            if (!sgp.propagateJd(jd, r, v)) return null
            Astro.temeToEcef(r, jd, e)
            return Astro.lookAngles(obs, e)
        }

        // High orbits (period > 10 h): sample coarsely; treat as stationary if never sets.
        if (period > 600.0) return highOrbitPasses(el, sgp, obs, startJd, endJd, minElDeg, ::look)

        val out = ArrayList<Pass>()
        val rate = 360.0 / period + 0.30          // ° per minute the sub-point can move towards us
        var jd = startJd
        var prevJd = startJd
        var first = true
        var guard = 0
        while (jd <= endJd && out.size < maxPasses && guard++ < 20000) {
            val la = look(jd) ?: return out
            if (la[1] >= minElDeg) {
                // In a pass: find AOS (bisection back to prevJd) unless the window began mid-pass.
                val aos = if (first) jd else bisect(prevJd, jd, minElDeg, ::look, rising = true)
                val pass = tracePass(el, sgp, obs, aos, endJd, minElDeg, startsBefore = first, look = ::look)
                if (pass != null) {
                    out.add(pass)
                    jd = pass.losJd + 60 * SEC
                    prevJd = jd
                    first = false
                    continue
                } else return out
            }
            first = false
            // Not visible: skip ahead conservatively.
            Astro.temeToEcef(r, jd, e)
            val geo = Astro.ecefToGeodetic(e)
            val dist = Astro.centralAngle(geo[0], geo[1], obs.latDeg, obs.lonDeg)
            val vis = Astro.visibilityRadiusDeg(max(geo[2], 100.0), minElDeg)
            val stepMin = if (dist > vis) max(0.25, (dist - vis) / rate * 0.85) else 0.33
            prevJd = jd
            jd += min(stepMin, period / 4.0) / 1440.0
        }
        return out
    }

    private inline fun bisect(lo0: Double, hi0: Double, minEl: Double, look: (Double) -> DoubleArray?, rising: Boolean): Double {
        var lo = lo0; var hi = hi0
        repeat(22) {
            if (hi - lo < 0.5 * SEC) return if (rising) hi else lo
            val mid = (lo + hi) / 2
            val up = (look(mid)?.get(1) ?: -90.0) >= minEl
            if (rising) { if (up) hi = mid else lo = mid } else { if (up) lo = mid else hi = mid }
        }
        return if (rising) hi else lo
    }

    private fun tracePass(el: OrbitalElements, sgp: Sgp4, obs: Observer, aos: Double, endJd: Double,
                          minEl: Double, startsBefore: Boolean, look: (Double) -> DoubleArray?): Pass? {
        val step = 20 * SEC
        var jd = aos
        var maxEl = -90.0; var tca = aos; var tcaAz = 0.0; var minRange = 1e12
        val aosLa = look(aos) ?: return null
        var last = aos
        var endsAfter = false
        val maxLen = (sgp.periodMinutes / 1440.0) * 0.6
        while (true) {
            val la = look(jd) ?: break
            if (la[1] < minEl) break
            if (la[1] > maxEl) { maxEl = la[1]; tca = jd; tcaAz = la[0] }
            if (la[2] < minRange) minRange = la[2]
            last = jd
            jd += step
            if (jd > endJd) { endsAfter = true; break }
            if (jd - aos > maxLen) { endsAfter = true; break }
        }
        val los = if (endsAfter) last else bisectDown(last, jd, minEl, look)
        // refine culmination with a ternary search around the coarse maximum
        var lo = max(aos, tca - step); var hi = min(los, tca + step)
        repeat(30) {
            val m1 = lo + (hi - lo) / 3; val m2 = hi - (hi - lo) / 3
            val e1 = look(m1)?.get(1) ?: -90.0; val e2 = look(m2)?.get(1) ?: -90.0
            if (e1 < e2) lo = m1 else hi = m2
        }
        val tcaRef = (lo + hi) / 2
        val laT = look(tcaRef)
        if (laT != null && laT[1] >= maxEl) { maxEl = laT[1]; tca = tcaRef; tcaAz = laT[0] }
        val losLa = look(los) ?: aosLa

        // naked-eye visibility: sample the pass every 30 s
        var visStart = 0.0; var visEnd = 0.0; var visible = false
        val r = DoubleArray(3); val v = DoubleArray(3)
        var t = aos
        while (t <= los + 1e-9) {
            if (sgp.propagateJd(t, r, v) && Astro.isSunlit(r, t) && Astro.sunElevation(obs, t) < -6.0) {
                if (!visible) { visible = true; visStart = t }
                visEnd = t
            }
            t += 30 * SEC
        }
        val altAtMax = run {
            if (sgp.propagateJd(tca, r, v)) {
                val e = Astro.temeToEcef(r, tca)
                Astro.ecefToGeodetic(e)[2]
            } else 0.0
        }
        return Pass(el.noradId, el.name, aos, tca, los, maxEl, aosLa[0], tcaAz, losLa[0], minRange,
            altAtMax, visible, visStart, visEnd, stationary = false,
            startsBeforeWindow = startsBefore, endsAfterWindow = endsAfter)
    }

    private inline fun bisectDown(lo0: Double, hi0: Double, minEl: Double, look: (Double) -> DoubleArray?): Double {
        var lo = lo0; var hi = hi0
        repeat(22) {
            if (hi - lo < 0.5 * SEC) return lo
            val mid = (lo + hi) / 2
            val up = (look(mid)?.get(1) ?: -90.0) >= minEl
            if (up) lo = mid else hi = mid
        }
        return lo
    }

    private fun highOrbitPasses(el: OrbitalElements, sgp: Sgp4, obs: Observer, startJd: Double, endJd: Double,
                                minEl: Double, look: (Double) -> DoubleArray?): List<Pass> {
        val step = 10.0 / 1440.0
        val out = ArrayList<Pass>()
        var inPass = false
        var aos = 0.0; var aosAz = 0.0; var maxEl = -90.0; var tca = 0.0; var tcaAz = 0.0; var minR = 1e12
        var startsBefore = false
        var jd = startJd
        var lastLa: DoubleArray? = null
        var lastJd = startJd
        while (jd <= endJd + 1e-9) {
            val la = look(jd) ?: break
            if (la[1] >= minEl) {
                if (!inPass) {
                    inPass = true
                    startsBefore = jd == startJd
                    aos = if (startsBefore) jd else bisect(lastJd, jd, minEl, look, rising = true)
                    aosAz = la[0]; maxEl = -90.0; minR = 1e12
                }
                if (la[1] > maxEl) { maxEl = la[1]; tca = jd; tcaAz = la[0] }
                if (la[2] < minR) minR = la[2]
            } else if (inPass) {
                inPass = false
                val los = bisectDown(lastJd, jd, minEl, look)
                out.add(Pass(el.noradId, el.name, aos, tca, los, maxEl, aosAz, tcaAz, lastLa?.get(0) ?: la[0],
                    minR, sgp.perigeeKm, false, stationary = false, startsBeforeWindow = startsBefore))
            }
            lastLa = la; lastJd = jd
            jd += step
        }
        if (inPass) {
            val stationary = startsBefore
            out.add(Pass(el.noradId, el.name, aos, tca, endJd, maxEl, aosAz, tcaAz, lastLa?.get(0) ?: aosAz,
                minR, sgp.perigeeKm, false, stationary = stationary,
                startsBeforeWindow = startsBefore, endsAfterWindow = true))
        }
        return out
    }

    /** Az/El samples across a pass, for the polar sky plot. */
    fun skyTrack(el: OrbitalElements, obs: Observer, fromJd: Double, toJd: Double, points: Int = 60): List<SkyPoint> {
        val sgp = runCatching { Sgp4(el) }.getOrNull() ?: return emptyList()
        val r = DoubleArray(3); val v = DoubleArray(3); val e = DoubleArray(3)
        val out = ArrayList<SkyPoint>(points + 1)
        for (i in 0..points) {
            val jd = fromJd + (toJd - fromJd) * i / points
            if (!sgp.propagateJd(jd, r, v)) continue
            Astro.temeToEcef(r, jd, e)
            val la = Astro.lookAngles(obs, e)
            out.add(SkyPoint(jd, la[0], la[1], Astro.isSunlit(r, jd)))
        }
        return out
    }
}

/** Live state of one object at an instant. */
data class LiveState(
    val latDeg: Double, val lonDeg: Double, val altKm: Double, val speedKmS: Double,
    val sunlit: Boolean, val az: Double? = null, val el: Double? = null, val rangeKm: Double? = null,
)

object Live {
    fun state(sgp: Sgp4, jd: Double, obs: Observer?): LiveState? {
        val r = DoubleArray(3); val v = DoubleArray(3)
        if (!sgp.propagateJd(jd, r, v)) return null
        val e = Astro.temeToEcef(r, jd)
        val g = Astro.ecefToGeodetic(e)
        val speed = kotlin.math.sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2])
        val la = obs?.let { Astro.lookAngles(it, e) }
        return LiveState(g[0], g[1], g[2], speed, Astro.isSunlit(r, jd), la?.get(0), la?.get(1), la?.get(2))
    }
}
