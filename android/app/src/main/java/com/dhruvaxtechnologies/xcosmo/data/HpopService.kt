package com.dhruvaxtechnologies.xcosmo.data

import android.content.Context
import com.dhruvaxtechnologies.xcosmo.Graph
import com.dhruvaxtechnologies.xcosmo.orbit.Astro
import com.dhruvaxtechnologies.xcosmo.orbit.Classical
import com.dhruvaxtechnologies.xcosmo.orbit.ForceModel
import com.dhruvaxtechnologies.xcosmo.orbit.Hpop
import com.dhruvaxtechnologies.xcosmo.orbit.HpopData
import com.dhruvaxtechnologies.xcosmo.orbit.HpopResult
import com.dhruvaxtechnologies.xcosmo.orbit.HpopTime
import com.dhruvaxtechnologies.xcosmo.orbit.Kepler
import com.dhruvaxtechnologies.xcosmo.orbit.Observer
import com.dhruvaxtechnologies.xcosmo.orbit.OrbitClass
import com.dhruvaxtechnologies.xcosmo.orbit.StateFrame
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Locale
import kotlin.coroutines.coroutineContext

/** What the user typed on the "Orbit from state vector" screen. */
data class HpopInput(
    val name: String = "My object",
    val epochMs: Long = System.currentTimeMillis(),
    val frame: StateFrame = StateFrame.J2000,
    /** true: x y z vx vy vz (km, km/s); false: a e i Ω ω anomaly (km, -, degrees). */
    val cartesian: Boolean = true,
    val values: List<Double> = listOf(6778.137, 0.0, 0.0, 0.0, 4.7848, 6.0412),
    /** For classical input: anomaly is mean (true) or true (false). */
    val meanAnomaly: Boolean = false,
    val fm: ForceModel = ForceModel(),
    val backH: Double = 12.0,
    val fwdH: Double = 12.0,
) {
    fun toJson(): JSONObject = JSONObject().put("name", name).put("epoch", epochMs).put("frame", frame.name)
        .put("cart", cartesian).put("vals", JSONArray(values)).put("mean", meanAnomaly).put("back", backH).put("fwd", fwdH)
        .put("deg", fm.degree).put("sm", fm.sunMoon).put("drag", fm.drag).put("srp", fm.srp).put("mass", fm.massKg)
        .put("ad", fm.dragAreaM2).put("cd", fm.cd).put("as", fm.srpAreaM2).put("cr", fm.cr)

    companion object {
        fun fromJson(o: JSONObject) = HpopInput(
            o.optString("name", "My object"), o.optLong("epoch", System.currentTimeMillis()),
            runCatching { StateFrame.valueOf(o.optString("frame")) }.getOrDefault(StateFrame.J2000),
            o.optBoolean("cart", true),
            o.optJSONArray("vals")?.let { a -> (0 until a.length()).map { a.optDouble(it) } } ?: HpopInput().values,
            o.optBoolean("mean", false),
            ForceModel(o.optInt("deg", 20), o.optBoolean("sm", true), o.optBoolean("drag", true), o.optBoolean("srp", true),
                o.optDouble("mass", 1000.0), o.optDouble("ad", 10.0), o.optDouble("cd", 2.2), o.optDouble("as", 10.0), o.optDouble("cr", 1.3)),
            o.optDouble("back", 12.0), o.optDouble("fwd", 12.0),
        )
    }
}

data class HpopPass(val aosMs: Long, val tcaMs: Long, val losMs: Long, val maxEl: Double, val aosAz: Double, val losAz: Double,
                    val aosAtStart: Boolean, val losAtEnd: Boolean)

class HpopOutput(
    val input: HpopInput,
    /** Osculating elements at epoch, EME2000/J2000 frame. */
    val elements: Classical,
    /** J2000 state at epoch (km, km/s). */
    val stateJ2000: DoubleArray,
    val cls: OrbitClass,
    val startMs: Long, val endMs: Long,
    val minAltKm: Double, val maxAltKm: Double,
    val reentryMs: Long?,
    /** J2000 state at the end of the forward span. */
    val endState: DoubleArray,
    val endElements: Classical,
    val passes: List<HpopPass>,
    val observer: String,
    val steps: Int, val evals: Int, val computeMs: Long,
    val result: HpopResult,
    val version: Int,
)

sealed class HpopState {
    data object Idle : HpopState()
    data class Running(val progress: String) : HpopState()
    data class Error(val message: String) : HpopState()
    data class Done(val out: HpopOutput) : HpopState()
}

/** Runs HPOP off the main thread and publishes the result for the screen and the globe. */
object HpopService {
    val state = MutableStateFlow<HpopState>(HpopState.Idle)
    /** The object currently drawn on the globe (null = none). */
    val onGlobe = MutableStateFlow<HpopOutput?>(null)
    /** "Hide the catalogue" toggle on the globe while the custom object is shown. */
    val onlyCustom = MutableStateFlow(false)
    /** Absolute time (ms) the globe's time machine should jump to (object's span does not include "now"). */
    val jump = MutableStateFlow<Long?>(null)
    private var job: Job? = null
    private var version = 0

    fun lastInput(ctx: Context): HpopInput = runCatching {
        HpopInput.fromJson(JSONObject(ctx.getSharedPreferences("hpop", Context.MODE_PRIVATE).getString("last", null)!!))
    }.getOrElse { HpopInput() }

    private fun saveInput(ctx: Context, i: HpopInput) {
        ctx.getSharedPreferences("hpop", Context.MODE_PRIVATE).edit().putString("last", i.toJson().toString()).apply()
    }

    fun ensureData(ctx: Context) {
        if (HpopData.ready) return
        val am = ctx.assets
        HpopData.load(am.open("hpop/egm96_70.txt").bufferedReader().readText(), am.open("hpop/nut80.txt").bufferedReader().readText())
    }

    fun cancel() { job?.cancel(); job = null; state.value = HpopState.Idle }

    fun run(ctx: Context, input: HpopInput) {
        job?.cancel()
        saveInput(ctx, input)
        state.value = HpopState.Running("")
        job = Graph.scope.launch(Dispatchers.Default) {
            try {
                val out = compute(ctx, input)
                if (isActive) state.value = HpopState.Done(out)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: InterruptedException) {
                state.value = HpopState.Idle
            } catch (e: Throwable) {
                com.dhruvaxtechnologies.xcosmo.Diagnostics.log("hpop: $e")
                state.value = HpopState.Error(e.message ?: e.toString())
            }
        }
    }

    private suspend fun compute(ctx: Context, input: HpopInput): HpopOutput {
        val t0 = System.currentTimeMillis()
        ensureData(ctx)
        val v = input.values
        require(v.size == 6 && v.all { it.isFinite() }) { "Enter all six numbers" }
        val (r, vel) = if (input.cartesian) {
            doubleArrayOf(v[0], v[1], v[2]) to doubleArrayOf(v[3], v[4], v[5])
        } else {
            require(input.frame != StateFrame.ECEF) { "Classical elements need an inertial frame (J2000 or TEME)" }
            val nu = if (input.meanAnomaly) Kepler.meanToTrue(v[5], v[1]) else v[5]
            Kepler.toCartesian(v[0], v[1], v[2], v[3], v[4], nu)
        }
        val rm = Kepler.norm(r)
        require(rm > HpopData.RE + 80) { "Position is inside the Earth / atmosphere (|r| = ${"%.1f".format(Locale.US, rm)} km)" }
        require(Kepler.norm(vel) in 0.05..15.0) { "Velocity looks wrong — use km/s" }
        val hp = Hpop(input.fm)
        val y0 = hp.toJ2000(input.epochMs, input.frame, r, vel)
        val elements = Kepler.fromCartesian(doubleArrayOf(y0[0], y0[1], y0[2]), doubleArrayOf(y0[3], y0[4], y0[5]))
        require(elements.e < 1.0) { "This state is not a closed orbit (escape trajectory, e = ${"%.3f".format(Locale.US, elements.e)})" }
        state.value = HpopState.Running("integrating")
        val ctxJob = coroutineContext[Job]
        val res = hp.propagate(input.epochMs, y0, -input.backH * 3600, input.fwdH * 3600, cancel = { ctxJob?.isActive == false })

        // altitude range + re-entry
        var minAlt = Double.MAX_VALUE; var maxAlt = 0.0
        for (n in res.nodes) {
            val a = Kepler.norm(n.y) - Astro.EARTH_RADIUS_KM
            if (a < minAlt) minAlt = a; if (a > maxAlt) maxAlt = a
        }
        val endY = res.nodes.last().y
        val endEl = Kepler.fromCartesian(doubleArrayOf(endY[0], endY[1], endY[2]), doubleArrayOf(endY[3], endY[4], endY[5]))
        val cls = when {
            elements.e > 0.25 -> OrbitClass.HEO
            elements.periodMin < 128.0 -> OrbitClass.LEO
            elements.periodMin > 1300.0 && elements.periodMin < 1580.0 -> OrbitClass.GEO
            elements.periodMin >= 1580.0 -> OrbitClass.HEO
            else -> OrbitClass.MEO
        }

        // passes over the user's location
        state.value = HpopState.Running("passes")
        val place = Graph.prefs.place.value
        val passes = if (place != null) findPasses(res, Observer(place.lat, place.lon, 0.0, place.name), Graph.prefs.minElevation.value.toDouble(), elements.periodMin) else emptyList()

        version++
        writeGlobeFile(ctx, input.name, res, elements.periodMin, version)
        return HpopOutput(input, elements, y0, cls, input.epochMs + (res.startS * 1000).toLong(), input.epochMs + (res.endS * 1000).toLong(),
            minAlt, maxAlt, res.reentryS?.let { input.epochMs + (it * 1000).toLong() }, endY, endEl, passes, place?.name ?: "",
            res.steps, res.evals, System.currentTimeMillis() - t0, res, version)
    }

    private fun look(res: HpopResult, obs: Observer, t: Double): DoubleArray? {
        val s = res.stateTeme(t) ?: return null
        val jd = HpopTime.jdUtc(res.epochMs + t * 1000.0)
        val e = Astro.temeToEcef(doubleArrayOf(s[0], s[1], s[2]), jd)
        return Astro.lookAngles(obs, e)
    }

    private fun findPasses(res: HpopResult, obs: Observer, minEl: Double, periodMin: Double): List<HpopPass> {
        val dt = if (periodMin < 200) 20.0 else 120.0
        val out = ArrayList<HpopPass>()
        var t = res.startS
        var prev = look(res, obs, t) ?: return out
        var inPass = prev[1] >= minEl
        var aosT = t; var aosAz = prev[0]; var best = prev[1]; var bestT = t
        val aosAtStart0 = inPass
        var aosAtStart = aosAtStart0
        while (t < res.endS) {
            val tn = minOf(t + dt, res.endS)
            val cur = look(res, obs, tn) ?: break
            if (!inPass && cur[1] >= minEl) {
                var lo = t; var hi = tn
                repeat(12) { val m = (lo + hi) / 2; if ((look(res, obs, m)?.get(1) ?: -90.0) >= minEl) hi = m else lo = m }
                inPass = true; aosT = hi; aosAz = look(res, obs, hi)?.get(0) ?: cur[0]; best = cur[1]; bestT = tn; aosAtStart = false
            } else if (inPass && cur[1] < minEl) {
                var lo = t; var hi = tn
                repeat(12) { val m = (lo + hi) / 2; if ((look(res, obs, m)?.get(1) ?: -90.0) >= minEl) lo = m else hi = m }
                // refine the culmination
                var a = maxOf(aosT, bestT - dt); var b = minOf(lo, bestT + dt)
                repeat(30) {
                    val m1 = a + (b - a) / 3; val m2 = b - (b - a) / 3
                    if ((look(res, obs, m1)?.get(1) ?: -90.0) < (look(res, obs, m2)?.get(1) ?: -90.0)) a = m1 else b = m2
                }
                val tc = (a + b) / 2
                out.add(HpopPass(ms(res, aosT), ms(res, tc), ms(res, lo), look(res, obs, tc)?.get(1) ?: best, aosAz,
                    look(res, obs, lo)?.get(0) ?: cur[0], aosAtStart, false))
                inPass = false
                if (out.size >= 60) return out
            } else if (inPass && cur[1] > best) { best = cur[1]; bestT = tn }
            prev = cur; t = tn
        }
        if (inPass) out.add(HpopPass(ms(res, aosT), ms(res, bestT), ms(res, res.endS), best, aosAz, prev[0], aosAtStart, true))
        return out
    }

    private fun ms(res: HpopResult, t: Double) = res.epochMs + Math.round(t * 1000.0)

    /** TEME positions on an even time grid for the WebGL globe (files/globe/custom.json). */
    private fun writeGlobeFile(ctx: Context, name: String, res: HpopResult, periodMin: Double, v: Int) {
        val span = res.endS - res.startS
        var dt = (periodMin * 60 / 180).coerceIn(15.0, 600.0)
        if (span / dt > 8000) dt = span / 8000
        val sb = StringBuilder(64 * 1024)
        val n = (span / dt).toInt() + 1
        sb.append("{\"name\":").append(JSONObject.quote(name)).append(",\"t0\":").append(res.epochMs + Math.round(res.startS * 1000))
            .append(",\"dt\":").append(Math.round(dt * 1000)).append(",\"period\":").append(periodMin * 60).append(",\"v\":").append(v).append(",\"p\":[")
        for (k in 0 until n) {
            val t = minOf(res.startS + k * dt, res.endS)
            val s = res.stateTeme(t) ?: break
            if (k > 0) sb.append(',')
            sb.append(String.format(Locale.US, "%.3f,%.3f,%.3f", s[0], s[1], s[2]))
        }
        sb.append("]}")
        val dir = File(ctx.filesDir, "globe").apply { mkdirs() }
        File(dir, "custom.json").writeText(sb.toString())
    }

    /** Puts the last result on the globe. */
    fun showOnGlobe(out: HpopOutput) {
        onGlobe.value = out
        val now = System.currentTimeMillis()
        jump.value = if (now < out.startMs || now > out.endMs) out.input.epochMs else null
        com.dhruvaxtechnologies.xcosmo.ui.globe.GlobeHost.jsSticky("custom",
            "XCG.loadCustom('https://appassets.androidplatform.net/data/custom.json?v=${out.version}')")
    }

    fun removeFromGlobe() {
        onGlobe.value = null
        com.dhruvaxtechnologies.xcosmo.ui.globe.GlobeHost.jsSticky("custom", "XCG.clearCustom()")
        if (onlyCustom.value) setOnlyCustom(false)
    }

    fun setOnlyCustom(v: Boolean) {
        onlyCustom.value = v
        com.dhruvaxtechnologies.xcosmo.ui.globe.GlobeHost.jsSticky("onlycustom", if (v) "XCG.setFilter({onlyIds:[-7]})" else "XCG.setFilter({onlyIds:null})")
    }
}
