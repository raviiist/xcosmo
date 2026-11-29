package com.dhruvaxtechnologies.xcosmo.orbit

import java.util.Locale
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToLong

/** Formats orbital elements (from CelesTrak GP / OMM data) as a standard two-line element set. */
object Tle {
    fun lines(el: OrbitalElements, elementSetNo: Int = 999, revNo: Int = 0): Pair<String, String> {
        val id = el.noradId
        val sat = if (id < 100000) String.format(Locale.US, "%05d", id) else alpha5(id)
        val intl = intlDesignator(el.objectId)
        val epochMs = Astro.millisFromJd(el.epochJd)
        val cal = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC")).apply { timeInMillis = epochMs }
        val year = cal.get(java.util.Calendar.YEAR)
        val jan1 = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC")).apply { clear(); set(year, 0, 1) }.timeInMillis
        val doy = 1.0 + (epochMs - jan1) / 86400000.0
        val epoch = String.format(Locale.US, "%02d%012.8f", year % 100, doy)
        val ndot = String.format(Locale.US, "%.8f", el.meanMotionDot).let { s ->
            val neg = s.startsWith("-"); val body = s.removePrefix("-").removePrefix("0")
            (if (neg) "-" else " ") + body
        }.padStart(10)
        var l1 = "1 ${sat}U ${intl.padEnd(8)} $epoch $ndot ${expField(el.meanMotionDdot)} ${expField(el.bstar)} 0 ${String.format(Locale.US, "%4d", elementSetNo % 10000)}"
        val ecc = String.format(Locale.US, "%.7f", el.eccentricity).substringAfter('.').take(7)
        var l2 = String.format(Locale.US, "2 %s %8.4f %8.4f %s %8.4f %8.4f %11.8f%5d", sat, el.inclinationDeg, norm(el.raanDeg), ecc,
            norm(el.argPerigeeDeg), norm(el.meanAnomalyDeg), el.meanMotionRevPerDay, revNo % 100000)
        l1 += checksum(l1); l2 += checksum(l2)
        return l1 to l2
    }

    private fun norm(a: Double) = ((a % 360.0) + 360.0) % 360.0

    /** "1998-067A" → "98067A". */
    private fun intlDesignator(cospar: String): String {
        val m = Regex("^(\\d{4})-(\\d{3})([A-Z]{0,3})").find(cospar.trim()) ?: return ""
        return m.groupValues[1].takeLast(2) + m.groupValues[2] + m.groupValues[3]
    }

    /** TLE "assumed decimal point" exponent field, e.g. 0.000012345 → " 12345-4". */
    fun expField(v: Double): String {
        if (v == 0.0) return " 00000+0"
        var e = floor(log10(abs(v))).toInt() + 1
        var mant = (abs(v) / 10.0.pow(e) * 100000).roundToLong()
        if (mant >= 100000) { mant /= 10; e += 1 }
        val es = if (e < 0) "-" else "+"
        return (if (v < 0) "-" else " ") + String.format(Locale.US, "%05d", mant) + es + abs(e).coerceAtMost(9)
    }

    fun checksum(line: String): Int = line.sumOf { c -> when { c.isDigit() -> c - '0'; c == '-' -> 1; else -> 0 } } % 10

    private fun alpha5(id: Int): String {
        val letters = "ABCDEFGHJKLMNPQRSTUVWXYZ"   // I and O are skipped
        val lead = id / 10000 - 10
        return if (lead in letters.indices) letters[lead] + String.format(Locale.US, "%04d", id % 10000) else (id % 100000).toString()
    }
}
