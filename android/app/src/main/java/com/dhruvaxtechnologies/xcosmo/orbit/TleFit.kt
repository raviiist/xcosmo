package com.dhruvaxtechnologies.xcosmo.orbit

import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/** Two-line element set → OrbitalElements (standard NORAD format, assumed-decimal exponents). */
object TleParse {
    /** Splits pasted text into (name, line1, line2) sets; tolerates "0 NAME" lines and missing names. */
    fun sets(text: String): List<Triple<String, String, String>> {
        val lines = text.lines().map { it.trimEnd() }.filter { it.isNotBlank() }
        val out = ArrayList<Triple<String, String, String>>()
        var i = 0
        while (i < lines.size) {
            val l = lines[i].trim()
            if (l.startsWith("1 ") && i + 1 < lines.size && lines[i + 1].trim().startsWith("2 ")) {
                val prev = if (i > 0) lines[i - 1].trim() else ""
                val name = if (prev.isNotEmpty() && !prev.startsWith("2 ") && !prev.startsWith("1 ")) prev.removePrefix("0 ").trim() else ""
                out += Triple(name, l, lines[i + 1].trim())
                i += 2
            } else i++
        }
        return out
    }

    private fun exp(s: String): Double {
        val t = s.trim()
        if (t.isEmpty() || t.trimStart('+', '-').all { it == '0' }) return 0.0
        val sign = if (t.startsWith("-")) -1.0 else 1.0
        val body = t.trimStart('+', '-')
        // "12345-4" → 0.12345e-4
        val k = body.indexOfLast { it == '-' || it == '+' }
        if (k <= 0) return sign * ("0.$body").toDouble()
        val mant = ("0." + body.substring(0, k)).toDouble()
        val e = body.substring(k).toInt()
        return sign * mant * 10.0.pow(e)
    }

    private fun satnum(s: String): Int {
        val t = s.trim()
        if (t.isNotEmpty() && t[0].isLetter()) {   // Alpha-5
            val letters = "ABCDEFGHJKLMNPQRSTUVWXYZ"
            return (letters.indexOf(t[0].uppercaseChar()) + 10) * 10000 + t.substring(1).toInt()
        }
        return t.toInt()
    }

    fun parse(name: String, l1: String, l2: String): OrbitalElements {
        require(l1.length >= 63 && l2.length >= 63) { "TLE lines are too short" }
        val id = satnum(l1.substring(2, 7))
        val intl = l1.substring(9, 17).trim()
        val cospar = if (intl.length >= 5) {
            val yy = intl.substring(0, 2).toInt()
            (if (yy < 57) 2000 + yy else 1900 + yy).toString() + "-" + intl.substring(2, 5) + intl.substring(5)
        } else ""
        val yy = l1.substring(18, 20).trim().toInt()
        val year = if (yy < 57) 2000 + yy else 1900 + yy
        val doy = l1.substring(20, 32).trim().toDouble()
        val jan1 = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC")).apply { clear(); set(year, 0, 1) }.timeInMillis
        val epochMs = jan1 + ((doy - 1.0) * 86400000.0).toLong()
        val ndot = l1.substring(33, 43).trim().replace(" ", "").let { if (it.startsWith(".") || it.startsWith("-.") || it.startsWith("+.")) it.replace(".", "0.") else it }.toDouble()
        val nddot = exp(l1.substring(44, 52))
        val bstar = exp(l1.substring(53, 61))
        val inc = l2.substring(8, 16).trim().toDouble()
        val raan = l2.substring(17, 25).trim().toDouble()
        val ecc = ("0." + l2.substring(26, 33).trim()).toDouble()
        val argp = l2.substring(34, 42).trim().toDouble()
        val ma = l2.substring(43, 51).trim().toDouble()
        val n = l2.substring(52, 63).trim().toDouble()
        return OrbitalElements(id, name.ifBlank { "OBJECT $id" }, cospar, Astro.jdFromMillis(epochMs), n, ecc, inc, raan, argp, ma, bstar, ndot, nddot)
    }
}

/**
 * Fits SGP4 mean elements to a precise ephemeris (e.g. from HPOP) by Levenberg–Marquardt least squares
 * on TEME positions — the standard "TLE fitting" used to turn an owner's state vector into elements that
 * every SGP4-based tool (passes, schedules, screening, the globe) can use.
 */
object TleFit {
    class Result(val el: OrbitalElements, val rmsKm: Double, val maxKm: Double, val iterations: Int, val samples: Int)

    private const val DEG = PI / 180.0
    var MAX_ITER = 40

    /**
     * @param truth TEME position (km) at t seconds from the epoch, or null outside the ephemeris.
     * @param times sample times (s from epoch).
     * @param guess osculating TEME state at the epoch (r, v) for the starting point.
     */
    fun fit(id: Int, name: String, cospar: String, epochMs: Long, guessR: DoubleArray, guessV: DoubleArray,
            times: DoubleArray, truth: (Double) -> DoubleArray?, fitBstar: Boolean): Result {
        val ref = ArrayList<Pair<Double, DoubleArray>>()
        for (t in times) truth(t)?.let { ref += t to it }
        require(ref.size >= 8) { "not enough ephemeris points to fit" }
        val k = Kepler.fromCartesian(guessR, guessV)
        // parameters: n (rev/day), h = e·cosω, k = e·sinω, i, Ω, λ = M + ω, B*
        var p = doubleArrayOf(1440.0 / k.periodMin, k.e * cos(k.argpDeg * DEG), k.e * sin(k.argpDeg * DEG),
            k.iDeg, k.raanDeg, k.meanAnomDeg + k.argpDeg, 0.0)
        val np = if (fitBstar) 7 else 6
        val epochJd = Astro.jdFromMillis(epochMs)
        fun elements(q: DoubleArray): OrbitalElements {
            val e = sqrt(q[1] * q[1] + q[2] * q[2]).coerceAtMost(0.98)
            val w = if (e < 1e-12) 0.0 else atan2(q[2], q[1]) / DEG
            val ww = (w + 360.0) % 360.0
            val m = (((q[5] - ww) % 360.0) + 360.0) % 360.0
            val inc = q[3].coerceIn(0.0, 180.0)
            return OrbitalElements(id, name, cospar, epochJd, q[0], e, inc, (q[4] % 360.0 + 360.0) % 360.0, ww, m, q[6], 0.0, 0.0)
        }
        val r = DoubleArray(3); val v = DoubleArray(3)
        fun residuals(q: DoubleArray): DoubleArray? {
            val sgp = runCatching { Sgp4(elements(q)) }.getOrNull() ?: return null
            val out = DoubleArray(ref.size * 3)
            for ((j, pr) in ref.withIndex()) {
                if (!sgp.propagateJd(epochJd + pr.first / 86400.0, r, v)) return null
                out[3 * j] = r[0] - pr.second[0]; out[3 * j + 1] = r[1] - pr.second[1]; out[3 * j + 2] = r[2] - pr.second[2]
            }
            return out
        }
        fun cost(res: DoubleArray) = res.sumOf { it * it }
        var res = residuals(p) ?: error("SGP4 cannot start from this state")
        var c = cost(res)
        var lambda = 1e-3
        val steps = doubleArrayOf(1e-6, 1e-7, 1e-7, 1e-5, 1e-5, 1e-5, 1e-6)
        var iter = 0
        while (iter < MAX_ITER) {
            iter++
            // Jacobian by forward differences
            val m = res.size
            val jac = Array(np) { DoubleArray(m) }
            for (a in 0 until np) {
                val q = p.copyOf()
                val h = if (a == 0) max(steps[0] * p[0], 1e-9) else steps[a]
                q[a] += h
                val r2 = residuals(q) ?: continue
                for (i in 0 until m) jac[a][i] = (r2[i] - res[i]) / h
            }
            val jtj = Array(np) { DoubleArray(np) }
            val jtr = DoubleArray(np)
            for (a in 0 until np) {
                for (b in a until np) { var s = 0.0; for (i in 0 until m) s += jac[a][i] * jac[b][i]; jtj[a][b] = s; jtj[b][a] = s }
                var s = 0.0; for (i in 0 until m) s += jac[a][i] * res[i]; jtr[a] = s
            }
            var improved = false
            for (tries in 0 until 10) {
                val aMat = Array(np) { i -> DoubleArray(np) { j -> jtj[i][j] + if (i == j) lambda * max(jtj[i][i], 1e-12) else 0.0 } }
                val dp = solve(aMat, DoubleArray(np) { -jtr[it] }) ?: break
                val q = p.copyOf(); for (a in 0 until np) q[a] += dp[a]
                if (q[0] <= 0.05) { lambda *= 10; continue }
                val r2 = residuals(q)
                if (r2 != null) {
                    val c2 = cost(r2)
                    if (c2 < c) {
                        val rel = (c - c2) / c
                        p = q; res = r2; c = c2; lambda = max(lambda / 10, 1e-9); improved = true
                        if (rel < 1e-9) iter = 10_000
                        break
                    }
                }
                lambda *= 10
            }
            if (!improved) break
        }
        var maxErr = 0.0
        for (j in ref.indices) maxErr = max(maxErr, sqrt(res[3 * j].pow(2) + res[3 * j + 1].pow(2) + res[3 * j + 2].pow(2)))
        return Result(elements(p), sqrt(c / ref.size), maxErr, iter.coerceAtMost(MAX_ITER), ref.size)
    }

    private fun solve(a: Array<DoubleArray>, b: DoubleArray): DoubleArray? {
        val n = b.size
        val m = Array(n) { i -> a[i].copyOf() }; val x = b.copyOf()
        for (col in 0 until n) {
            var piv = col
            for (r in col + 1 until n) if (abs(m[r][col]) > abs(m[piv][col])) piv = r
            if (abs(m[piv][col]) < 1e-300) return null
            val tmp = m[col]; m[col] = m[piv]; m[piv] = tmp
            val tb = x[col]; x[col] = x[piv]; x[piv] = tb
            for (r in col + 1 until n) {
                val f = m[r][col] / m[col][col]
                for (cc in col until n) m[r][cc] -= f * m[col][cc]
                x[r] -= f * x[col]
            }
        }
        for (r in n - 1 downTo 0) {
            var s = x[r]; for (cc in r + 1 until n) s -= m[r][cc] * x[cc]; x[r] = s / m[r][r]
        }
        return x
    }

    fun describe(r: Result) = String.format(Locale.US, "fit RMS %.3f km (max %.3f km, %d points)", r.rmsKm, r.maxKm, r.samples)
}
