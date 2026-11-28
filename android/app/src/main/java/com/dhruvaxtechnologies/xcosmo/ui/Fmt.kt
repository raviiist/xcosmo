package com.dhruvaxtechnologies.xcosmo.ui

import com.dhruvaxtechnologies.xcosmo.Graph
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

/** Formatting that follows the user's settings (24 h / 12 h, local / UTC, km / miles). */
object Fmt {
    private val zone: ZoneId get() = if (runCatching { Graph.prefs.useUtc.value }.getOrDefault(false)) ZoneOffset.UTC else ZoneId.systemDefault()
    private val h24: Boolean get() = runCatching { Graph.prefs.use24h.value }.getOrDefault(true)
    private fun loc(): Locale = Locale.getDefault()

    val zoneLabel: String get() = if (zone == ZoneOffset.UTC) "UTC" else
        java.util.TimeZone.getDefault().getDisplayName(java.util.TimeZone.getDefault().inDaylightTime(java.util.Date()), java.util.TimeZone.SHORT)

    fun time(ms: Long): String = DateTimeFormatter.ofPattern(if (h24) "HH:mm" else "h:mm a", loc()).withZone(zone).format(Instant.ofEpochMilli(ms))
    fun timeSec(ms: Long): String = DateTimeFormatter.ofPattern(if (h24) "HH:mm:ss" else "h:mm:ss a", loc()).withZone(zone).format(Instant.ofEpochMilli(ms))
    fun date(ms: Long): String = DateTimeFormatter.ofPattern("EEE d MMM", loc()).withZone(zone).format(Instant.ofEpochMilli(ms))
    fun dateYear(ms: Long): String = DateTimeFormatter.ofPattern("d MMM yyyy", loc()).withZone(zone).format(Instant.ofEpochMilli(ms))
    fun dateTime(ms: Long): String = date(ms) + " " + time(ms)
    fun dayKey(ms: Long): String = DateTimeFormatter.ofPattern("yyyy-MM-dd").withZone(zone).format(Instant.ofEpochMilli(ms))

    fun km(v: Double, miles: Boolean = runCatching { Graph.prefs.miles.value }.getOrDefault(false)): String =
        if (miles) String.format(loc(), if (v * 0.621371 < 10) "%.2f mi" else "%,.0f mi", v * 0.621371)
        else String.format(loc(), if (v < 10) "%.2f km" else "%,.0f km", v)

    fun speed(kmS: Double, miles: Boolean = runCatching { Graph.prefs.miles.value }.getOrDefault(false)): String =
        if (miles) String.format(loc(), "%,.0f mph", kmS * 2236.94) else String.format(loc(), "%.2f km/s", kmS)

    fun deg(v: Double, dec: Int = 0): String = String.format(loc(), "%.${dec}f°", v)

    fun latLon(lat: Double, lon: Double): String =
        String.format(loc(), "%.3f°%s  %.3f°%s", abs(lat), if (lat >= 0) "N" else "S", abs(lon), if (lon >= 0) "E" else "W")

    fun prob(p: Double): String = when {
        p <= 0.0 -> "—"
        p >= 0.01 -> String.format(Locale.US, "%.1f%%", p * 100)
        else -> {
            val inv = 1.0 / p
            "1 in " + String.format(Locale.US, "%,.0f", inv)
        }
    }

    /** "3 h 12 min", "45 min", "2 d 4 h". */
    fun duration(ms: Long): String {
        val m = abs(ms) / 60000
        return when {
            m < 1 -> "<1 min"
            m < 60 -> "$m min"
            m < 48 * 60 -> "${m / 60} h ${m % 60} min"
            else -> "${m / 1440} d ${(m % 1440) / 60} h"
        }
    }

    fun minSec(totalSec: Long): String = String.format(Locale.US, "%d:%02d", totalSec / 60, abs(totalSec % 60))

    fun countdown(targetMs: Long, nowMs: Long): String {
        val d = targetMs - nowMs
        val s = abs(d) / 1000
        val days = s / 86400; val h = (s % 86400) / 3600; val m = (s % 3600) / 60; val sec = s % 60
        val core = if (days > 0) String.format(Locale.US, "%dd %02d:%02d:%02d", days, h, m, sec) else String.format(Locale.US, "%02d:%02d:%02d", h, m, sec)
        return (if (d >= 0) "T− " else "T+ ") + core
    }
}
