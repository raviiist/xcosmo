package com.dhruvaxtechnologies.xcosmo.data

import com.dhruvaxtechnologies.xcosmo.orbit.Astro
import com.dhruvaxtechnologies.xcosmo.orbit.Observer
import java.time.LocalDate
import java.time.ZoneOffset

/** A recurring meteor shower (IMO working list). Peak date is the usual date; it can shift by ±1 day. */
data class MeteorShower(
    val code: String, val name: String, val peakMonth: Int, val peakDay: Int,
    val activeFrom: String, val activeTo: String, val zhr: Int,
    val raDeg: Double, val decDeg: Double, val speedKmS: Int, val parent: String,
)

data class Eclipse(val dateUtc: String, val timeUtc: String, val kind: String, val type: String, val region: String) {
    val millis: Long get() = runCatching {
        val d = LocalDate.parse(dateUtc)
        val (h, m) = timeUtc.split(':').map { it.toInt() }
        d.atTime(h, m).toInstant(ZoneOffset.UTC).toEpochMilli()
    }.getOrDefault(0L)
}

data class SkyEvent(
    val id: String,
    val title: String,
    val kind: String,              // meteor | eclipse-solar | eclipse-lunar
    val timeMs: Long,
    val detail: String,
    val source: Source,
    val shower: MeteorShower? = null,
    val eclipse: Eclipse? = null,
    val moonIllum: Double = 0.0,
    val radiantAltAtPeak: Double? = null,
)

object SkyEvents {
    /** Source: International Meteor Organization shower calendar (approximate long-term values). */
    val showers = listOf(
        MeteorShower("QUA", "Quadrantids", 1, 4, "Dec 28", "Jan 12", 110, 230.0, 49.0, 41, "2003 EH1"),
        MeteorShower("LYR", "Lyrids", 4, 22, "Apr 14", "Apr 30", 18, 271.0, 34.0, 49, "Comet C/1861 G1 Thatcher"),
        MeteorShower("ETA", "Eta Aquariids", 5, 6, "Apr 19", "May 28", 50, 338.0, -1.0, 66, "Comet 1P/Halley"),
        MeteorShower("SDA", "Southern Delta Aquariids", 7, 30, "Jul 12", "Aug 23", 25, 340.0, -16.0, 41, "Comet 96P/Machholz"),
        MeteorShower("PER", "Perseids", 8, 12, "Jul 17", "Aug 24", 100, 48.0, 58.0, 59, "Comet 109P/Swift–Tuttle"),
        MeteorShower("DRA", "Draconids", 10, 8, "Oct 6", "Oct 10", 10, 262.0, 54.0, 20, "Comet 21P/Giacobini–Zinner"),
        MeteorShower("ORI", "Orionids", 10, 21, "Oct 2", "Nov 7", 20, 95.0, 16.0, 66, "Comet 1P/Halley"),
        MeteorShower("STA", "Southern Taurids", 11, 5, "Sep 10", "Nov 20", 5, 52.0, 15.0, 27, "Comet 2P/Encke"),
        MeteorShower("NTA", "Northern Taurids", 11, 12, "Oct 20", "Dec 10", 5, 58.0, 22.0, 29, "Comet 2P/Encke"),
        MeteorShower("LEO", "Leonids", 11, 17, "Nov 6", "Nov 30", 15, 152.0, 22.0, 71, "Comet 55P/Tempel–Tuttle"),
        MeteorShower("GEM", "Geminids", 12, 14, "Dec 4", "Dec 20", 150, 112.0, 33.0, 35, "3200 Phaethon"),
        MeteorShower("URS", "Ursids", 12, 22, "Dec 17", "Dec 26", 10, 217.0, 76.0, 33, "Comet 8P/Tuttle"),
    )

    /** Source: NASA Eclipse Web Site (Espenak) decade tables; time = greatest eclipse, approx. UTC. */
    val eclipses = listOf(
        Eclipse("2027-02-06", "16:00", "solar", "Annular", "S America, Antarctica, W & S Africa"),
        Eclipse("2027-02-20", "23:13", "lunar", "Penumbral", "Americas, Europe, Africa, Asia"),
        Eclipse("2027-07-18", "16:03", "lunar", "Penumbral", "E Africa, Asia, Australia, Pacific"),
        Eclipse("2027-08-02", "10:07", "solar", "Total", "Africa, Europe, Mid East, W & S Asia (total: Spain, N Africa, Egypt, Arabia)"),
        Eclipse("2027-08-17", "07:14", "lunar", "Penumbral", "Pacific, Americas"),
        Eclipse("2028-01-12", "04:13", "lunar", "Partial", "Americas, Europe, Africa"),
        Eclipse("2028-01-26", "15:08", "solar", "Annular", "E N America, C & S America, W Europe, NW Africa"),
        Eclipse("2028-07-06", "18:19", "lunar", "Partial", "Europe, Africa, Asia, Australia"),
        Eclipse("2028-07-22", "02:56", "solar", "Total", "SE Asia, E Indies, Australia, N.Z. (total: Australia, N.Z.)"),
        Eclipse("2028-12-31", "16:52", "lunar", "Total", "Europe, Africa, Asia, Australia"),
        Eclipse("2029-01-14", "17:13", "solar", "Partial", "N America, C America"),
        Eclipse("2029-06-12", "04:05", "solar", "Partial", "Arctic, Scandinavia, Alaska, N Asia, N Canada"),
        Eclipse("2029-06-26", "03:22", "lunar", "Total", "Americas, Europe, Africa, Mid East"),
        Eclipse("2029-07-11", "15:36", "solar", "Partial", "S Chile, S Argentina"),
        Eclipse("2029-12-05", "15:03", "solar", "Partial", "S Argentina, S Chile, Antarctica"),
        Eclipse("2029-12-20", "22:42", "lunar", "Total", "Americas, Europe, Africa, Asia"),
        Eclipse("2030-06-01", "06:29", "solar", "Annular", "Europe, N Africa, Mid East, Asia, Arctic, Alaska"),
        Eclipse("2030-06-15", "18:33", "lunar", "Partial", "Europe, Africa, Asia, Australia"),
        Eclipse("2030-11-25", "06:51", "solar", "Total", "S Africa, S Indian Ocean, Australia, Antarctica"),
        Eclipse("2030-12-09", "22:27", "lunar", "Penumbral", "Americas, Europe, Africa, Asia"),
    )

    /** Upcoming meteor shower peaks and eclipses within [days] days. */
    fun upcoming(nowMs: Long, days: Int, obs: Observer?): List<SkyEvent> {
        val out = ArrayList<SkyEvent>()
        val today = LocalDate.now(ZoneOffset.UTC)
        for (s in showers) {
            for (yOff in 0..1) {
                val d = LocalDate.of(today.year + yOff, s.peakMonth, s.peakDay)
                // peak night: ~ 22:00 UTC of the peak date is a neutral reference; radiant altitude computed at local 04:00
                val peakMs = d.atTime(0, 0).toInstant(ZoneOffset.UTC).toEpochMilli()
                if (peakMs < nowMs - 86400_000L || peakMs > nowMs + days * 86400_000L) continue
                val jd = Astro.jdFromMillis(peakMs)
                val illum = Astro.moonIllumination(jd)
                val radiantAlt = obs?.let { o ->
                    // altitude of the radiant at ~04:00 local solar time (best hour for most showers)
                    val localFourAm = peakMs + ((4.0 - o.lonDeg / 15.0) * 3600_000).toLong()
                    Astro.raDecElevation(o, Astro.jdFromMillis(localFourAm), s.raDeg, s.decDeg)
                }
                out += SkyEvent("met-${s.code}-${d.year}", s.name, "meteor", peakMs,
                    "Up to ~${s.zhr} meteors/hour under dark skies · ${s.speedKmS} km/s · parent: ${s.parent}",
                    Sources.imo, shower = s, moonIllum = illum, radiantAltAtPeak = radiantAlt)
            }
        }
        for (e in eclipses) {
            val t = e.millis
            if (t < nowMs - 86400_000L || t > nowMs + days * 86400_000L) continue
            out += SkyEvent("ecl-${e.dateUtc}", "${e.type} ${if (e.kind == "solar") "solar" else "lunar"} eclipse",
                "eclipse-${e.kind}", t, "Visible from: ${e.region}", Sources.nasaEclipse, eclipse = e)
        }
        return out.sortedBy { it.timeMs }
    }

    fun moonPhaseName(ageDays: Double): String = when {
        ageDays < 1.0 || ageDays > 28.5 -> "New Moon"
        ageDays < 6.4 -> "Waxing crescent"
        ageDays < 8.4 -> "First quarter"
        ageDays < 13.8 -> "Waxing gibbous"
        ageDays < 15.8 -> "Full Moon"
        ageDays < 21.1 -> "Waning gibbous"
        ageDays < 23.1 -> "Last quarter"
        else -> "Waning crescent"
    }
}
