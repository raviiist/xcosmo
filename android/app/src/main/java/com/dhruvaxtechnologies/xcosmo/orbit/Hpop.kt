package com.dhruvaxtechnologies.xcosmo.orbit

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/*
 * HPOP — high-precision numerical orbit propagator (Cowell method).
 *
 *  Equations of motion integrated in the EME2000 / J2000 inertial frame with an adaptive
 *  Dormand–Prince 5(4) Runge–Kutta integrator (tight tolerances) and Hermite dense output.
 *
 *  Force model (each term can be switched off):
 *   - Earth gravity: EGM96 spherical harmonics up to degree/order 70 (Cunningham V/W recursion,
 *     Montenbruck & Gill 2000, §3.2), evaluated in the Earth-fixed frame.
 *   - Sun and Moon point-mass third-body attraction (analytical ephemerides, M&G §3.3).
 *   - Atmospheric drag: exponential atmosphere (Vallado 2013, Table 8-4), co-rotating atmosphere.
 *   - Solar radiation pressure: cannon-ball model with conical Earth shadow (umbra + penumbra).
 *
 *  Frames: IAU-1976 precession + IAU-1980 nutation (106 terms) → true-of-date, GAST rotation →
 *  Earth-fixed (polar motion neglected, UT1 ≈ UTC). TEME (the frame of TLE/SGP4 and of the
 *  app's globe) = R3(equation of equinoxes) · true-of-date.
 *
 *  Validated against Orekit 13 (NumericalPropagator, same force models) in OrbitEngineTest/HpopTest.
 */

/** Earth-gravity and nutation tables; loaded once from assets/hpop (or files in unit tests). */
object HpopData {
    const val GM = 398600.4415          // km³/s²  (EGM96)
    const val RE = 6378.1363            // km      (EGM96)
    const val MAX_DEG = 70
    /** Unnormalized coefficients C[n][m], S[n][m]. */
    lateinit var C: Array<DoubleArray>; private set
    lateinit var S: Array<DoubleArray>; private set
    /** IAU-1980 nutation rows: 5 integer multipliers + A, A', B, B' (0.0001″). */
    lateinit var nut: Array<DoubleArray>; private set
    @Volatile var ready = false; private set

    @Synchronized fun load(egmText: String, nutText: String) {
        if (ready) return
        val c = Array(MAX_DEG + 1) { DoubleArray(MAX_DEG + 1) }
        val s = Array(MAX_DEG + 1) { DoubleArray(MAX_DEG + 1) }
        c[0][0] = 1.0
        for (line in egmText.lineSequence()) {
            if (line.isBlank() || line.startsWith("#")) continue
            val p = line.trim().split(Regex("\\s+"))
            val n = p[0].toInt(); val m = p[1].toInt()
            if (n > MAX_DEG) continue
            val f = unnormFactor(n, m)
            c[n][m] = p[2].toDouble() * f; s[n][m] = p[3].toDouble() * f
        }
        val rows = ArrayList<DoubleArray>()
        for (line in nutText.lineSequence()) {
            if (line.isBlank() || line.startsWith("#")) continue
            rows.add(line.trim().split(Regex("\\s+")).map { it.toDouble() }.toDoubleArray())
        }
        C = c; S = s; nut = rows.toTypedArray(); ready = true
    }

    /** N = sqrt((2-δm0)(2n+1)(n-m)!/(n+m)!) — converts fully normalized to unnormalized. */
    private fun unnormFactor(n: Int, m: Int): Double {
        var ratio = 1.0
        for (k in (n - m + 1)..(n + m)) ratio /= k.toDouble()
        return sqrt((if (m == 0) 1.0 else 2.0) * (2 * n + 1) * ratio)
    }
}

/** Time helpers. Input epochs are UTC (ms since 1970). */
object HpopTime {
    /** TAI−UTC in seconds (37 s since 2017-01-01; no leap second announced since). */
    fun taiMinusUtc(utcMs: Long): Double = when {
        utcMs >= 1483228800000L -> 37.0
        utcMs >= 1435708800000L -> 36.0
        utcMs >= 1341100800000L -> 35.0
        utcMs >= 1230768000000L -> 34.0
        utcMs >= 1136073600000L -> 33.0
        else -> 32.0
    }
    fun jdUtc(utcMs: Double) = utcMs / 86400000.0 + 2440587.5
    fun jdTt(utcMs: Double) = jdUtc(utcMs) + (taiMinusUtc(utcMs.toLong()) + 32.184) / 86400.0
}

/** Rotations between EME2000 (J2000), true-of-date, TEME and Earth-fixed frames. */
object HpopFrames {
    private const val AS = PI / (180.0 * 3600.0)

    /** 3×3 matrix stored row-major in a DoubleArray(9). */
    private fun r1(a: Double) = doubleArrayOf(1.0, 0.0, 0.0, 0.0, cos(a), sin(a), 0.0, -sin(a), cos(a))
    private fun r2(a: Double) = doubleArrayOf(cos(a), 0.0, -sin(a), 0.0, 1.0, 0.0, sin(a), 0.0, cos(a))
    private fun r3(a: Double) = doubleArrayOf(cos(a), sin(a), 0.0, -sin(a), cos(a), 0.0, 0.0, 0.0, 1.0)
    fun mul(a: DoubleArray, b: DoubleArray): DoubleArray {
        val o = DoubleArray(9)
        for (i in 0..2) for (j in 0..2) o[i * 3 + j] = a[i * 3] * b[j] + a[i * 3 + 1] * b[3 + j] + a[i * 3 + 2] * b[6 + j]
        return o
    }
    fun apply(m: DoubleArray, v: DoubleArray, o: DoubleArray = DoubleArray(3)): DoubleArray {
        val x = m[0] * v[0] + m[1] * v[1] + m[2] * v[2]
        val y = m[3] * v[0] + m[4] * v[1] + m[5] * v[2]
        val z = m[6] * v[0] + m[7] * v[1] + m[8] * v[2]
        o[0] = x; o[1] = y; o[2] = z; return o
    }
    fun applyT(m: DoubleArray, v: DoubleArray, o: DoubleArray = DoubleArray(3)): DoubleArray {
        val x = m[0] * v[0] + m[3] * v[1] + m[6] * v[2]
        val y = m[1] * v[0] + m[4] * v[1] + m[7] * v[2]
        val z = m[2] * v[0] + m[5] * v[1] + m[8] * v[2]
        o[0] = x; o[1] = y; o[2] = z; return o
    }

    class Nutation(val dpsi: Double, val deps: Double, val epsMean: Double, val omega: Double)

    fun nutation(jdTt: Double): Nutation {
        val t = (jdTt - 2451545.0) / 36525.0
        val t2 = t * t; val t3 = t2 * t; val t4 = t3 * t
        val deg = PI / 180.0
        val l = 134.96340251 * deg + (1717915923.2178 * t + 31.8792 * t2 + 0.051635 * t3 - 0.00024470 * t4) * AS
        val lp = 357.52910918 * deg + (129596581.0481 * t - 0.5532 * t2 + 0.000136 * t3 - 0.00001149 * t4) * AS
        val f = 93.27209062 * deg + (1739527262.8478 * t - 12.7512 * t2 - 0.001037 * t3 + 0.00000417 * t4) * AS
        val d = 297.85019547 * deg + (1602961601.2090 * t - 6.3706 * t2 + 0.006593 * t3 - 0.00003169 * t4) * AS
        val om = 125.04455501 * deg + (-6962890.2665 * t + 7.4722 * t2 + 0.007702 * t3 - 0.00005939 * t4) * AS
        var dpsi = 0.0; var deps = 0.0
        for (r in HpopData.nut) {
            val arg = r[0] * l + r[1] * lp + r[2] * f + r[3] * d + r[4] * om
            dpsi += (r[5] + r[6] * t) * sin(arg)
            deps += (r[7] + r[8] * t) * cos(arg)
        }
        val epsMean = (84381.448 - 46.8150 * t - 0.00059 * t2 + 0.001813 * t3) * AS
        return Nutation(dpsi * 1e-4 * AS, deps * 1e-4 * AS, epsMean, om)
    }

    /** IAU-1976 precession matrix: r_mod = P · r_J2000. */
    fun precession(jdTt: Double): DoubleArray {
        val t = (jdTt - 2451545.0) / 36525.0
        val t2 = t * t; val t3 = t2 * t
        val zeta = (2306.2181 * t + 0.30188 * t2 + 0.017998 * t3) * AS
        val theta = (2004.3109 * t - 0.42665 * t2 - 0.041833 * t3) * AS
        val z = (2306.2181 * t + 1.09468 * t2 + 0.018203 * t3) * AS
        return mul(r3(-z), mul(r2(theta), r3(-zeta)))
    }

    /** r_tod = N · r_mod. */
    fun nutationMatrix(n: Nutation): DoubleArray =
        mul(r1(-(n.epsMean + n.deps)), mul(r3(-n.dpsi), r1(n.epsMean)))

    /** Equation of the equinoxes (IAU-1982, with the 1997 kinematic terms for GAST). */
    fun eqEquinox(n: Nutation, kinematic: Boolean): Double {
        var e = n.dpsi * cos(n.epsMean)
        if (kinematic) e += (0.00264 * sin(n.omega) + 0.000063 * sin(2 * n.omega)) * AS
        return e
    }

    /** All matrices needed at one instant. */
    class At(val jdUtc: Double, val jdTt: Double) {
        val nut = nutation(jdTt)
        val np: DoubleArray = mul(nutationMatrix(nut), precession(jdTt))          // J2000 → TOD
        val gmst = Sgp4.gstime(jdUtc)                                              // UT1 ≈ UTC
        val eqGast = eqEquinox(nut, true)
        val gast = gmst + eqGast
        /** J2000 → Earth-fixed (pseudo, no polar motion). */
        val toEcef: DoubleArray = mul(r3(gast), np)
        /** J2000 → TEME. */
        val toTeme: DoubleArray = mul(r3(eqEquinox(nut, false)), np)
    }
    const val OMEGA_E = 7.292115146706979e-5   // rad/s
}

/** Low-precision analytical Sun and Moon positions in EME2000 (Montenbruck & Gill §3.3.2). */
object HpopEphem {
    private const val DEG = PI / 180.0
    private const val EPS = 23.43929111 * DEG
    fun sun(jdTt: Double, o: DoubleArray = DoubleArray(3)): DoubleArray {
        val t = (jdTt - 2451545.0) / 36525.0
        val m = (357.5256 + 35999.049 * t) * DEG
        val lam = (282.9400 * DEG) + m + (6892.0 * sin(m) + 72.0 * sin(2 * m)) / 3600.0 * DEG
        val r = (149.619 - 2.499 * cos(m) - 0.021 * cos(2 * m)) * 1e6
        o[0] = r * cos(lam); o[1] = r * sin(lam) * cos(EPS); o[2] = r * sin(lam) * sin(EPS)
        return o
    }
    fun moon(jdTt: Double, o: DoubleArray = DoubleArray(3)): DoubleArray {
        val t = (jdTt - 2451545.0) / 36525.0
        val l0 = 218.31617 + 481267.88088 * t - 1.3972 * t
        val l = (134.96292 + 477198.86753 * t) * DEG
        val lp = (357.52543 + 35999.04944 * t) * DEG
        val f = (93.27283 + 483202.01873 * t) * DEG
        val d = (297.85027 + 445267.11135 * t) * DEG
        val dl = 22640 * sin(l) + 769 * sin(2 * l) - 4586 * sin(l - 2 * d) + 2370 * sin(2 * d) - 668 * sin(lp) -
            412 * sin(2 * f) - 212 * sin(2 * l - 2 * d) - 206 * sin(l + lp - 2 * d) + 192 * sin(l + 2 * d) -
            165 * sin(lp - 2 * d) + 148 * sin(l - lp) - 125 * sin(d) - 110 * sin(l + lp) - 55 * sin(2 * f - 2 * d)
        val lam = (l0 + dl / 3600.0) * DEG
        val b = (18520.0 * sin(f + (dl + 412 * sin(2 * f) + 541 * sin(lp)) / 3600.0 * DEG) -
            526 * sin(f - 2 * d) + 44 * sin(l + f - 2 * d) - 31 * sin(-l + f - 2 * d) - 25 * sin(-2 * l + f) -
            23 * sin(lp + f - 2 * d) + 21 * sin(-l + f) + 11 * sin(-lp + f - 2 * d)) / 3600.0 * DEG
        val r = 385000.0 - 20905 * cos(l) - 3699 * cos(2 * d - l) - 2956 * cos(2 * d) - 570 * cos(2 * l) +
            246 * cos(2 * l - 2 * d) - 205 * cos(lp - 2 * d) - 171 * cos(l + 2 * d) - 152 * cos(l + lp - 2 * d)
        val x = r * cos(lam) * cos(b); val y = r * sin(lam) * cos(b); val z = r * sin(b)
        o[0] = x; o[1] = y * cos(EPS) - z * sin(EPS); o[2] = y * sin(EPS) + z * cos(EPS)
        return o
    }
}

/** Input frame of a user-supplied state vector. */
enum class StateFrame { J2000, TEME, ECEF }

/** Satellite physical properties and force-model switches. */
data class ForceModel(
    val degree: Int = 20,
    val sunMoon: Boolean = true,
    val drag: Boolean = true,
    val srp: Boolean = true,
    val massKg: Double = 1000.0,
    val dragAreaM2: Double = 10.0,
    val cd: Double = 2.2,
    val srpAreaM2: Double = 10.0,
    val cr: Double = 1.3,
)

/** Classical (osculating Keplerian) elements; angles in degrees, a in km. */
data class Classical(val a: Double, val e: Double, val iDeg: Double, val raanDeg: Double, val argpDeg: Double,
                     val trueAnomDeg: Double, val meanAnomDeg: Double, val periodMin: Double,
                     val perigeeAltKm: Double, val apogeeAltKm: Double)

object Kepler {
    const val MU = HpopData.GM
    private const val DEG = PI / 180.0

    fun meanToTrue(mDeg: Double, e: Double): Double {
        val m = mDeg * DEG
        var ea = if (e < 0.8) m else PI
        repeat(50) { val d = (ea - e * sin(ea) - m) / (1 - e * cos(ea)); ea -= d; if (abs(d) < 1e-14) return@repeat }
        return atan2(sqrt(1 - e * e) * sin(ea), cos(ea) - e) / DEG
    }

    /** Elements → position (km) and velocity (km/s) in the same inertial frame. */
    fun toCartesian(a: Double, e: Double, iDeg: Double, raanDeg: Double, argpDeg: Double, nuDeg: Double): Pair<DoubleArray, DoubleArray> {
        require(a > 0 && e >= 0 && e < 1) { "Only elliptic orbits (0 ≤ e < 1, a > 0)" }
        val p = a * (1 - e * e)
        val nu = nuDeg * DEG
        val rpf = doubleArrayOf(p * cos(nu) / (1 + e * cos(nu)), p * sin(nu) / (1 + e * cos(nu)), 0.0)
        val vpf = doubleArrayOf(-sqrt(MU / p) * sin(nu), sqrt(MU / p) * (e + cos(nu)), 0.0)
        val o = raanDeg * DEG; val i = iDeg * DEG; val w = argpDeg * DEG
        val m = doubleArrayOf(
            cos(o) * cos(w) - sin(o) * sin(w) * cos(i), -cos(o) * sin(w) - sin(o) * cos(w) * cos(i), sin(o) * sin(i),
            sin(o) * cos(w) + cos(o) * sin(w) * cos(i), -sin(o) * sin(w) + cos(o) * cos(w) * cos(i), -cos(o) * sin(i),
            sin(w) * sin(i), cos(w) * sin(i), cos(i))
        return HpopFrames.apply(m, rpf) to HpopFrames.apply(m, vpf)
    }

    fun fromCartesian(r: DoubleArray, v: DoubleArray): Classical {
        val rm = norm(r); val vm = norm(v)
        val h = cross(r, v); val hm = norm(h)
        val nvec = doubleArrayOf(-h[1], h[0], 0.0); val nm = norm(nvec)
        val rv = dot(r, v)
        val ev = DoubleArray(3) { ((vm * vm - MU / rm) * r[it] - rv * v[it]) / MU }
        val e = norm(ev)
        val energy = vm * vm / 2 - MU / rm
        val a = -MU / (2 * energy)
        val i = acos((h[2] / hm).coerceIn(-1.0, 1.0))
        var raan = if (nm > 1e-12) acos((nvec[0] / nm).coerceIn(-1.0, 1.0)) else 0.0
        if (nvec[1] < 0) raan = 2 * PI - raan
        var argp = if (nm > 1e-12 && e > 1e-11) acos((dot(nvec, ev) / (nm * e)).coerceIn(-1.0, 1.0)) else 0.0
        if (ev[2] < 0) argp = 2 * PI - argp
        var nu = if (e > 1e-11) acos((dot(ev, r) / (e * rm)).coerceIn(-1.0, 1.0))
                 else if (nm > 1e-12) acos((dot(nvec, r) / (nm * rm)).coerceIn(-1.0, 1.0)) else atan2(r[1], r[0])
        if (rv < 0 && nu < PI) nu = 2 * PI - nu
        val ea = 2 * atan2(sqrt(max(0.0, 1 - e)) * sin(nu / 2), sqrt(1 + e) * cos(nu / 2))
        var m = ea - e * sin(ea); if (m < 0) m += 2 * PI
        val period = if (a > 0) 2 * PI * sqrt(a * a * a / MU) / 60.0 else Double.NaN
        return Classical(a, e, i / DEG, raan / DEG, argp / DEG, nu / DEG, m / DEG, period,
            a * (1 - e) - Astro.EARTH_RADIUS_KM, a * (1 + e) - Astro.EARTH_RADIUS_KM)
    }

    fun dot(a: DoubleArray, b: DoubleArray) = a[0] * b[0] + a[1] * b[1] + a[2] * b[2]
    fun norm(a: DoubleArray) = sqrt(dot(a, a))
    fun cross(a: DoubleArray, b: DoubleArray) = doubleArrayOf(a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0])
}

/** One integration node: time (s from epoch), state (r,v J2000) and its derivative. */
class Node(val t: Double, val y: DoubleArray, val f: DoubleArray)

class HpopResult(
    val epochMs: Long,
    /** Accepted integrator nodes, sorted by time (seconds from epoch), backward and forward. */
    val nodes: List<Node>,
    val startS: Double, val endS: Double,
    /** Seconds from epoch where altitude dropped below 100 km (re-entry), or null. */
    val reentryS: Double?,
    val steps: Int, val evals: Int,
) {
    /** J2000 state at t (seconds from epoch) via cubic Hermite interpolation between nodes. */
    fun stateJ2000(t: Double): DoubleArray? {
        if (t < startS - 1e-6 || t > endS + 1e-6 || nodes.size < 2) return null
        var lo = 0; var hi = nodes.size - 1
        while (hi - lo > 1) { val mid = (lo + hi) ushr 1; if (nodes[mid].t <= t) lo = mid else hi = mid }
        val a = nodes[lo]; val b = nodes[hi]
        val h = b.t - a.t
        if (h <= 0) return a.y.copyOf()
        val s = (t - a.t) / h
        val h00 = 2 * s * s * s - 3 * s * s + 1; val h10 = s * s * s - 2 * s * s + s
        val h01 = -2 * s * s * s + 3 * s * s; val h11 = s * s * s - s * s
        val d00 = (6 * s * s - 6 * s) / h; val d10 = 3 * s * s - 4 * s + 1
        val d01 = (-6 * s * s + 6 * s) / h; val d11 = 3 * s * s - 2 * s
        val out = DoubleArray(6)
        for (k in 0..5) {
            out[k] = h00 * a.y[k] + h10 * h * a.f[k] + h01 * b.y[k] + h11 * h * b.f[k]
        }
        // velocity: derivative of the position Hermite (more consistent than interpolating v)
        for (k in 0..2) out[3 + k] = d00 * a.y[k] + d10 * a.f[k] + d01 * b.y[k] + d11 * b.f[k]
        return out
    }

    /** TEME position+velocity at t (seconds from epoch). */
    fun stateTeme(t: Double): DoubleArray? {
        val s = stateJ2000(t) ?: return null
        val ms = epochMs + t * 1000.0
        val fr = HpopFrames.At(HpopTime.jdUtc(ms), HpopTime.jdTt(ms))
        val r = HpopFrames.apply(fr.toTeme, doubleArrayOf(s[0], s[1], s[2]))
        val v = HpopFrames.apply(fr.toTeme, doubleArrayOf(s[3], s[4], s[5]))
        return doubleArrayOf(r[0], r[1], r[2], v[0], v[1], v[2])
    }
}

class Hpop(private val fm: ForceModel = ForceModel()) {
    var evals = 0; private set
    private val deg = fm.degree.coerceIn(2, HpopData.MAX_DEG)
    private val v = Array(deg + 2) { DoubleArray(deg + 2) }
    private val w = Array(deg + 2) { DoubleArray(deg + 2) }
    private var epochMs = 0L
    // frame cache (frames change slowly; refresh every 30 s of simulated time)
    private var frT = Double.NaN
    private var fr: HpopFrames.At? = null
    private val tmp = DoubleArray(3); private val tmp2 = DoubleArray(3)
    private val sunBuf = DoubleArray(3); private val moonBuf = DoubleArray(3)
    private var ephT = Double.NaN

    private fun frames(t: Double): HpopFrames.At {
        val f = fr
        if (f != null && abs(t - frT) < 30.0) return f
        val ms = epochMs + t * 1000.0
        val n = HpopFrames.At(HpopTime.jdUtc(ms), HpopTime.jdTt(ms))
        fr = n; frT = t
        return n
    }

    /** Earth-fixed rotation at t with exact GAST (only precession–nutation is cached). */
    private val rotBuf = DoubleArray(9)
    private fun ecefRot(t: Double): DoubleArray {
        val f = frames(t)
        val ms = epochMs + t * 1000.0
        val gast = Sgp4.gstime(HpopTime.jdUtc(ms)) + f.eqGast
        val c = cos(gast); val s = sin(gast)
        val np = f.np
        // R3(gast) · NP
        for (j in 0..2) {
            rotBuf[j] = c * np[j] + s * np[3 + j]
            rotBuf[3 + j] = -s * np[j] + c * np[3 + j]
            rotBuf[6 + j] = np[6 + j]
        }
        return rotBuf
    }

    /** Harmonic gravity acceleration (km/s²) for an Earth-fixed position. */
    private fun gravityEcef(r: DoubleArray, out: DoubleArray) {
        val n = deg; val R = HpopData.RE
        val rsq = r[0] * r[0] + r[1] * r[1] + r[2] * r[2]
        val rho = R * R / rsq
        val x0 = R * r[0] / rsq; val y0 = R * r[1] / rsq; val z0 = R * r[2] / rsq
        v[0][0] = R / sqrt(rsq); w[0][0] = 0.0
        v[1][0] = z0 * v[0][0]; w[1][0] = 0.0
        for (k in 2..n + 1) {
            v[k][0] = ((2 * k - 1) * z0 * v[k - 1][0] - (k - 1) * rho * v[k - 2][0]) / k
            w[k][0] = 0.0
        }
        for (m in 1..n + 1) {
            v[m][m] = (2 * m - 1) * (x0 * v[m - 1][m - 1] - y0 * w[m - 1][m - 1])
            w[m][m] = (2 * m - 1) * (x0 * w[m - 1][m - 1] + y0 * v[m - 1][m - 1])
            if (m <= n) {
                v[m + 1][m] = (2 * m + 1) * z0 * v[m][m]
                w[m + 1][m] = (2 * m + 1) * z0 * w[m][m]
            }
            for (k in m + 2..n + 1) {
                v[k][m] = ((2 * k - 1) * z0 * v[k - 1][m] - (k + m - 1) * rho * v[k - 2][m]) / (k - m)
                w[k][m] = ((2 * k - 1) * z0 * w[k - 1][m] - (k + m - 1) * rho * w[k - 2][m]) / (k - m)
            }
        }
        var ax = 0.0; var ay = 0.0; var az = 0.0
        val C = HpopData.C; val S = HpopData.S
        for (m in 0..n) for (k in m..n) {
            if (m == 0) {
                val c = C[k][0]
                ax -= c * v[k + 1][1]; ay -= c * w[k + 1][1]; az += (k + 1) * (-c * v[k + 1][0])
            } else {
                val c = C[k][m]; val s = S[k][m]
                val fac = 0.5 * (k - m + 1) * (k - m + 2)
                ax += 0.5 * (-c * v[k + 1][m + 1] - s * w[k + 1][m + 1]) + fac * (c * v[k + 1][m - 1] + s * w[k + 1][m - 1])
                ay += 0.5 * (-c * w[k + 1][m + 1] + s * v[k + 1][m + 1]) + fac * (-c * w[k + 1][m - 1] + s * v[k + 1][m - 1])
                az += (k - m + 1) * (-c * v[k + 1][m] - s * w[k + 1][m])
            }
        }
        val g = HpopData.GM / (R * R)
        out[0] = g * ax; out[1] = g * ay; out[2] = g * az
    }

    /** Exponential atmosphere density (kg/m³) — Vallado (2013) Table 8-4. */
    private fun density(hKm: Double): Double {
        if (hKm > 1000.0 || hKm < 0) return if (hKm > 1000) 3.019e-15 * exp(-(hKm - 1000) / 268.0) else 1.225
        var i = ATM_H.size - 1
        while (i > 0 && hKm < ATM_H[i]) i--
        return ATM_RHO[i] * exp(-(hKm - ATM_H[i]) / ATM_SCALE[i])
    }

    /** Fraction of the solar disc visible from r (conical shadow model, Earth occulting). */
    private fun illumination(r: DoubleArray, sun: DoubleArray): Double {
        val d = doubleArrayOf(sun[0] - r[0], sun[1] - r[1], sun[2] - r[2])
        val dm = Kepler.norm(d); val rm = Kepler.norm(r)
        val a = asin(min(1.0, 696000.0 / dm))           // apparent Sun radius
        val b = asin(min(1.0, HpopData.RE / rm))         // apparent Earth radius
        val c = acos((-Kepler.dot(r, d) / (rm * dm)).coerceIn(-1.0, 1.0))
        if (c >= a + b) return 1.0
        if (c < b - a) return 0.0
        if (c < a - b) return 1.0 - (b * b) / (a * a)
        val x = (c * c + a * a - b * b) / (2 * c)
        val y = sqrt(max(0.0, a * a - x * x))
        val area = a * a * acos((x / a).coerceIn(-1.0, 1.0)) + b * b * acos(((c - x) / b).coerceIn(-1.0, 1.0)) - c * y
        return 1.0 - area / (PI * a * a)
    }

    /** dy/dt for y = (r, v) in J2000, t in seconds from epoch. */
    fun deriv(t: Double, y: DoubleArray, out: DoubleArray) {
        evals++
        val rot = ecefRot(t)
        val r = doubleArrayOf(y[0], y[1], y[2])
        val re = HpopFrames.apply(rot, r, tmp)
        val ge = DoubleArray(3); gravityEcef(re, ge)
        val a = HpopFrames.applyT(rot, ge, tmp2)
        var ax = a[0]; var ay = a[1]; var az = a[2]
        if (fm.sunMoon || fm.srp) {
            if (ephT.isNaN() || abs(t - ephT) > 60.0) {
                val ms = epochMs + t * 1000.0; val jd = HpopTime.jdTt(ms)
                HpopEphem.sun(jd, sunBuf); HpopEphem.moon(jd, moonBuf); ephT = t
            }
        }
        if (fm.sunMoon) {
            for ((body, gm) in arrayOf(sunBuf to GM_SUN, moonBuf to GM_MOON)) {
                val dx = body[0] - y[0]; val dy = body[1] - y[1]; val dz = body[2] - y[2]
                val d3 = (dx * dx + dy * dy + dz * dz).pow(1.5)
                val s3 = (body[0] * body[0] + body[1] * body[1] + body[2] * body[2]).pow(1.5)
                ax += gm * (dx / d3 - body[0] / s3); ay += gm * (dy / d3 - body[1] / s3); az += gm * (dz / d3 - body[2] / s3)
            }
        }
        if (fm.srp && fm.srpAreaM2 > 0) {
            val nu = illumination(r, sunBuf)
            if (nu > 0) {
                val dx = y[0] - sunBuf[0]; val dy = y[1] - sunBuf[1]; val dz = y[2] - sunBuf[2]
                val d = sqrt(dx * dx + dy * dy + dz * dz)
                // P0 (N/m²) · (AU/d)² · Cr · A/m  → m/s² ; /1000 → km/s²; direction away from the Sun
                val k = nu * P_SUN * (AU / d).pow(2) * fm.cr * fm.srpAreaM2 / fm.massKg / 1000.0
                ax += k * dx / d; ay += k * dy / d; az += k * dz / d
            }
        }
        if (fm.drag && fm.dragAreaM2 > 0) {
            val geo = Astro.ecefToGeodetic(re)
            val h = geo[2]
            if (h < 1500) {
                val rho = density(h)
                // velocity relative to the co-rotating atmosphere (rotation about the TOD pole ≈ J2000 z)
                val vx = y[3] + HpopFrames.OMEGA_E * y[1]; val vy = y[4] - HpopFrames.OMEGA_E * y[0]; val vz = y[5]
                val vm = sqrt(vx * vx + vy * vy + vz * vz)
                val k = -0.5 * fm.cd * fm.dragAreaM2 / fm.massKg * rho * vm * 1000.0
                ax += k * vx; ay += k * vy; az += k * vz
            }
        }
        out[0] = y[3]; out[1] = y[4]; out[2] = y[5]; out[3] = ax; out[4] = ay; out[5] = az
    }

    /**
     * Propagates a J2000 state from [epochMs] over [startS, endS] seconds (start ≤ 0 ≤ end).
     * [cancel] is polled between steps.
     */
    fun propagate(epochMs: Long, y0: DoubleArray, startS: Double, endS: Double,
                  rtol: Double = 1e-12, cancel: () -> Boolean = { false }): HpopResult {
        this.epochMs = epochMs; fr = null; ephT = Double.NaN; evals = 0
        var steps = 0
        val f0 = DoubleArray(6); deriv(0.0, y0, f0)
        val fwd = ArrayList<Node>(); val bwd = ArrayList<Node>()
        var reentry: Double? = null
        for ((dir, end, list) in listOf(Triple(1.0, endS, fwd), Triple(-1.0, startS, bwd))) {
            if (abs(end) < 1e-9) continue
            var t = 0.0; var y = y0.copyOf(); var f = f0.copyOf()
            var h = dir * 20.0
            val k = Array(7) { DoubleArray(6) }
            val yt = DoubleArray(6); val y5 = DoubleArray(6)
            while (dir * (end - t) > 1e-9) {
                if (cancel()) throw InterruptedException()
                if (dir * (t + h - end) > 0) h = end - t
                // Dormand–Prince 5(4)
                System.arraycopy(f, 0, k[0], 0, 6)
                for (s in 1..6) {
                    for (i in 0..5) {
                        var acc = y[i]
                        for (j in 0 until s) acc += h * A[s][j] * k[j][i]
                        yt[i] = acc
                    }
                    deriv(t + C_[s] * h, yt, k[s])
                }
                // yt now = 5th-order solution (row 7 = b), k[6] = f(t+h, y5) (FSAL)
                System.arraycopy(yt, 0, y5, 0, 6)
                var err = 0.0
                for (i in 0..5) {
                    var e = 0.0
                    for (j in 0..6) e += E[j] * k[j][i]
                    e *= h
                    val sc = (if (i < 3) 1e-7 else 1e-10) + rtol * max(abs(y[i]), abs(y5[i]))
                    err += (e / sc) * (e / sc)
                }
                err = sqrt(err / 6)
                if (err <= 1.0 || abs(h) < 1e-3) {
                    t += h; System.arraycopy(y5, 0, y, 0, 6); System.arraycopy(k[6], 0, f, 0, 6)
                    list.add(Node(t, y.copyOf(), f.copyOf())); steps++
                    val alt = Kepler.norm(y) - HpopData.RE
                    if (alt < 100.0) { reentry = t; break }
                }
                val fac = if (err == 0.0) 5.0 else min(5.0, max(0.2, 0.9 * err.pow(-0.2)))
                h *= fac
                h = dir * min(abs(h), 600.0)
            }
        }
        val nodes = ArrayList<Node>(bwd.size + fwd.size + 1)
        for (i in bwd.indices.reversed()) nodes.add(bwd[i])
        nodes.add(Node(0.0, y0.copyOf(), f0))
        nodes.addAll(fwd)
        val s = if (bwd.isEmpty()) 0.0 else bwd.last().t
        val e = if (fwd.isEmpty()) 0.0 else fwd.last().t
        return HpopResult(epochMs, nodes, s, e, reentry, steps, evals)
    }

    /** Converts an input state (any frame) at epoch to J2000. */
    fun toJ2000(epochMs: Long, frame: StateFrame, r: DoubleArray, v: DoubleArray): DoubleArray {
        val fr = HpopFrames.At(HpopTime.jdUtc(epochMs.toDouble()), HpopTime.jdTt(epochMs.toDouble()))
        return when (frame) {
            StateFrame.J2000 -> doubleArrayOf(r[0], r[1], r[2], v[0], v[1], v[2])
            StateFrame.TEME -> {
                val ri = HpopFrames.applyT(fr.toTeme, r); val vi = HpopFrames.applyT(fr.toTeme, v)
                doubleArrayOf(ri[0], ri[1], ri[2], vi[0], vi[1], vi[2])
            }
            StateFrame.ECEF -> {
                // inertial velocity = v_ecef + ω × r_ecef, then rotate back
                val vin = doubleArrayOf(v[0] - HpopFrames.OMEGA_E * r[1], v[1] + HpopFrames.OMEGA_E * r[0], v[2])
                val ri = HpopFrames.applyT(fr.toEcef, r); val vi = HpopFrames.applyT(fr.toEcef, vin)
                doubleArrayOf(ri[0], ri[1], ri[2], vi[0], vi[1], vi[2])
            }
        }
    }

    companion object {
        const val GM_SUN = 1.32712440018e11
        const val GM_MOON = 4902.800066
        const val P_SUN = 4.56e-6          // N/m² at 1 AU
        const val AU = 149597870.7
        private val C_ = doubleArrayOf(0.0, 1.0 / 5, 3.0 / 10, 4.0 / 5, 8.0 / 9, 1.0, 1.0)
        private val A = arrayOf(
            doubleArrayOf(),
            doubleArrayOf(1.0 / 5),
            doubleArrayOf(3.0 / 40, 9.0 / 40),
            doubleArrayOf(44.0 / 45, -56.0 / 15, 32.0 / 9),
            doubleArrayOf(19372.0 / 6561, -25360.0 / 2187, 64448.0 / 6561, -212.0 / 729),
            doubleArrayOf(9017.0 / 3168, -355.0 / 33, 46732.0 / 5247, 49.0 / 176, -5103.0 / 18656),
            doubleArrayOf(35.0 / 384, 0.0, 500.0 / 1113, 125.0 / 192, -2187.0 / 6784, 11.0 / 84),
        )
        private val E = doubleArrayOf(71.0 / 57600, 0.0, -71.0 / 16695, 71.0 / 1920, -17253.0 / 339200, 22.0 / 525, -1.0 / 40)
        private val ATM_H = doubleArrayOf(0.0, 25.0, 30.0, 40.0, 50.0, 60.0, 70.0, 80.0, 90.0, 100.0, 110.0, 120.0, 130.0, 140.0,
            150.0, 180.0, 200.0, 250.0, 300.0, 350.0, 400.0, 450.0, 500.0, 600.0, 700.0, 800.0, 900.0, 1000.0)
        private val ATM_RHO = doubleArrayOf(1.225, 3.899e-2, 1.774e-2, 3.972e-3, 1.057e-3, 3.206e-4, 8.770e-5, 1.905e-5,
            3.396e-6, 5.297e-7, 9.661e-8, 2.438e-8, 8.484e-9, 3.845e-9, 2.070e-9, 5.464e-10, 2.789e-10, 7.248e-11,
            2.418e-11, 9.518e-12, 3.725e-12, 1.585e-12, 6.967e-13, 1.454e-13, 3.614e-14, 1.170e-14, 5.245e-15, 3.019e-15)
        private val ATM_SCALE = doubleArrayOf(7.249, 6.349, 6.682, 7.554, 8.382, 7.714, 6.549, 5.799, 5.382, 5.877, 7.263,
            9.473, 12.636, 16.149, 22.523, 29.740, 37.105, 45.546, 53.628, 53.298, 58.515, 60.828, 63.822, 71.835,
            88.667, 124.64, 181.05, 268.00)
    }
}
