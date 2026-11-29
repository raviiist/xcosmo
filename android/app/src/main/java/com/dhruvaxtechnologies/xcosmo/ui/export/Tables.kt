package com.dhruvaxtechnologies.xcosmo.ui.export

import com.dhruvaxtechnologies.xcosmo.Graph
import com.dhruvaxtechnologies.xcosmo.data.CatalogEntry
import com.dhruvaxtechnologies.xcosmo.data.CloseApproach
import com.dhruvaxtechnologies.xcosmo.data.Comet
import com.dhruvaxtechnologies.xcosmo.data.Conjunction
import com.dhruvaxtechnologies.xcosmo.data.Fireball
import com.dhruvaxtechnologies.xcosmo.data.HpopOutput
import com.dhruvaxtechnologies.xcosmo.data.Launch
import com.dhruvaxtechnologies.xcosmo.data.PassItem
import com.dhruvaxtechnologies.xcosmo.data.PayloadInfo
import com.dhruvaxtechnologies.xcosmo.data.SatcatInfo
import com.dhruvaxtechnologies.xcosmo.data.SentryObject
import com.dhruvaxtechnologies.xcosmo.data.SkyEvent
import com.dhruvaxtechnologies.xcosmo.data.SpaceWeather
import com.dhruvaxtechnologies.xcosmo.orbit.Astro
import com.dhruvaxtechnologies.xcosmo.orbit.HpopFrames
import com.dhruvaxtechnologies.xcosmo.orbit.HpopTime
import com.dhruvaxtechnologies.xcosmo.orbit.Observer
import com.dhruvaxtechnologies.xcosmo.orbit.Pass
import com.dhruvaxtechnologies.xcosmo.orbit.SkyPoint
import java.util.Locale
import kotlin.math.round

/** Builders that turn on-screen data into export sheets. Headers are English so files stay comparable. */
object Tables {
    private fun ms(jd: Double) = Astro.millisFromJd(jd)
    private fun utc(jd: Double) = Exporter.utc(ms(jd))
    private fun loc(jd: Double) = Exporter.local(ms(jd))
    private fun r(v: Double, d: Int): Double { val f = Math.pow(10.0, d.toDouble()); return round(v * f) / f }
    private val zone: String get() = java.util.TimeZone.getDefault().id

    fun passes(items: List<PassItem>, placeName: String, lat: Double, lon: Double, minEl: Int): Sheet = Sheet(
        "Passes",
        listOf("Object", "NORAD", "Class", "Type", "Rise (UTC)", "Culmination (UTC)", "Set (UTC)", "Rise (local $zone)",
            "Max elevation (deg)", "Rise az (deg)", "Culmination az (deg)", "Set az (deg)", "Duration (min)",
            "Min range (km)", "Altitude at max (km)", "Naked-eye visible", "Always above (no rise/set)"),
        items.map { val p = it.pass
            listOf(p.name, p.noradId, it.cls.name, it.kind.name, utc(p.aosJd), utc(p.tcaJd), utc(p.losJd), loc(p.aosJd),
                r(p.maxElDeg, 1), r(p.aosAz, 1), r(p.tcaAz, 1), r(p.losAz, 1), r(p.durationMin, 2),
                r(p.minRangeKm, 1), r(p.altKmAtMax, 1), p.visible, p.stationary) },
        note = "Observer: $placeName (${r(lat, 4)}, ${r(lon, 4)}), min elevation $minEl°. Computed with SGP4 from CelesTrak GP data. XCosmo")

    fun passTrack(pass: Pass, track: List<SkyPoint>, obs: Observer?, placeName: String): Sheet {
        val e = Graph.catalog.get(pass.noradId)
        val sgp = e?.let { runCatching { it.sgp4() }.getOrNull() }
        return Sheet("Pass track",
            listOf("Time (UTC)", "Time (local)", "Azimuth (deg)", "Elevation (deg)", "Direction", "Range (km)", "Sunlit"),
            track.map { s ->
                val range = if (sgp != null && obs != null) com.dhruvaxtechnologies.xcosmo.orbit.Live.state(sgp, s.jd, obs)?.rangeKm else null
                listOf(utc(s.jd), loc(s.jd), r(s.az, 2), r(s.el, 2), Astro.compass(s.az), range?.let { r(it, 1) }, s.sunlit)
            },
            note = "${pass.name} (NORAD ${pass.noradId}) over $placeName — rise ${utc(pass.aosJd)} UTC, max ${r(pass.maxElDeg, 1)}°")
    }

    fun satellite(e: CatalogEntry, satcat: SatcatInfo?, passes: List<Pass>?, payload: PayloadInfo?, placeName: String?): List<Sheet> {
        val el = e.el
        val info = mutableListOf<List<Any?>>(
            listOf("Name", e.name), listOf("NORAD", e.id), listOf("COSPAR / international designator", el.objectId),
            listOf("Orbit class", e.cls.name), listOf("Object type", e.kind.name),
            listOf("Period (min)", r(e.periodMin, 3)), listOf("Inclination (deg)", el.inclinationDeg), listOf("Eccentricity", el.eccentricity),
            listOf("RAAN (deg)", el.raanDeg), listOf("Argument of perigee (deg)", el.argPerigeeDeg), listOf("Mean anomaly (deg)", el.meanAnomalyDeg),
            listOf("Mean motion (rev/day)", el.meanMotionRevPerDay), listOf("B* (1/earth radii)", el.bstar),
            listOf("Perigee altitude (km)", r(e.perigeeKm, 1)), listOf("Apogee altitude (km)", r(e.apogeeKm, 1)),
            listOf("Element epoch (UTC)", utc(el.epochJd)), listOf("Element age (days)", r(e.epochAgeDays, 2)),
            listOf("Groups", e.groups.sorted().joinToString(" ")),
        )
        satcat?.let { s ->
            info.addAll(listOf(listOf("Owner", s.owner), listOf("SATCAT object type", s.objectType), listOf("Launch date", s.launchDate),
                listOf("Launch site", s.launchSite), listOf("Operational status code", s.opsStatus), listOf("Radar cross-section (m2)", s.rcs),
                listOf("Decay date", s.decayDate)))
        }
        payload?.let { p ->
            info.addAll(listOfNotNull(listOf("Mission / payload", p.summary), p.operator?.let { listOf("Operator", it) },
                p.manufacturer?.let { listOf("Manufacturer", it) }, p.launchVehicle?.let { listOf("Launch vehicle", it) },
                p.massKg?.let { listOf("Launch mass (kg)", it) },
                if (p.instruments.isNotEmpty()) listOf("Instruments / parts", p.instruments.joinToString("; ")) else null,
                p.pageUrl?.let { listOf("Reference", it) }))
        }
        val sheets = mutableListOf(Sheet("Object", listOf("Field", "Value"), info, note = "Source: CelesTrak GP + SATCAT" + (if (payload != null) ", " + payload.sourceName else "") + ". XCosmo"))
        if (!passes.isNullOrEmpty()) sheets += Sheet("Next passes",
            listOf("Rise (UTC)", "Culmination (UTC)", "Set (UTC)", "Rise (local)", "Max elevation (deg)", "Rise az", "Set az", "Duration (min)", "Visible"),
            passes.map { p -> listOf(utc(p.aosJd), utc(p.tcaJd), utc(p.losJd), loc(p.aosJd), r(p.maxElDeg, 1), r(p.aosAz, 1), r(p.losAz, 1), r(p.durationMin, 2), p.visible) },
            note = "Over ${placeName ?: "-"}")
        sheets += groundTrack(e, 24.0, 60.0)
        val (l1, l2) = com.dhruvaxtechnologies.xcosmo.orbit.Tle.lines(el)
        sheets += Sheet("TLE", listOf("Line"), listOf(listOf(el.name), listOf(l1), listOf(l2)),
            note = "Two-line elements generated from the GP (OMM) data — paste into STK, GMAT, Orekit, etc.")
        return sheets
    }

    /** Sub-satellite point, altitude and TEME state on a time grid. */
    fun groundTrack(e: CatalogEntry, hours: Double, stepS: Double): Sheet {
        val sgp = runCatching { e.sgp4() }.getOrNull()
        val rows = ArrayList<List<Any?>>()
        if (sgp != null) {
            val t0 = System.currentTimeMillis() / 60000 * 60000
            val rr = DoubleArray(3); val vv = DoubleArray(3)
            var k = 0
            while (k * stepS <= hours * 3600) {
                val ms = t0 + (k * stepS * 1000).toLong(); val jd = Astro.jdFromMillis(ms)
                if (sgp.propagateJd(jd, rr, vv)) {
                    val ecef = Astro.temeToEcef(rr, jd); val g = Astro.ecefToGeodetic(ecef)
                    rows += listOf(Exporter.utc(ms), r(g[0], 4), r(g[1], 4), r(g[2], 2), r(rr[0], 3), r(rr[1], 3), r(rr[2], 3), r(vv[0], 6), r(vv[1], 6), r(vv[2], 6))
                }
                k++
            }
        }
        return Sheet("Ground track ${hours.toInt()}h", listOf("Time (UTC)", "Latitude (deg)", "Longitude (deg)", "Altitude (km)",
            "X TEME (km)", "Y TEME (km)", "Z TEME (km)", "Vx (km/s)", "Vy (km/s)", "Vz (km/s)"), rows, note = "SGP4 prediction, ${stepS.toInt()} s step")
    }

    fun stationPasses(rows: List<Pair<String, Pass>>, hours: Int, minEl: Int): Sheet = Sheet(
        "Station schedule",
        listOf("Station", "Object", "NORAD", "AOS (UTC)", "TCA (UTC)", "LOS (UTC)", "AOS (local)", "Max elevation (deg)", "AOS az", "LOS az", "Duration (min)", "Min range (km)"),
        rows.map { (st, p) -> listOf(st, p.name, p.noradId, utc(p.aosJd), utc(p.tcaJd), utc(p.losJd), loc(p.aosJd), r(p.maxElDeg, 1), r(p.aosAz, 1), r(p.losAz, 1), r(p.durationMin, 2), r(p.minRangeKm, 1)) },
        note = "Next $hours h, min elevation $minEl°")

    fun conjunctions(map: Map<Int, List<Conjunction>>): Sheet = Sheet(
        "Close approaches",
        listOf("Pinned object", "Pinned NORAD", "Other object", "Other NORAD", "TCA (UTC)", "Miss distance (km)", "Relative speed (km/s)", "Max probability", "Dilution threshold (km)"),
        map.flatMap { (id, list) -> list.map { c -> val (oid, on) = c.other(id); val mine = if (c.id1 == id) c.name1 else c.name2
            listOf(mine, id, on, oid, Exporter.utc(c.tcaMs), c.rangeKm, c.relSpeedKmS, c.maxProb, c.dilutionKm) } },
        note = "Source: CelesTrak SOCRATES Plus")

    fun launches(list: List<Launch>, title: String): Sheet = Sheet(
        title,
        listOf("Launch time NET (UTC)", "Local", "Precision", "Status", "Rocket", "Mission", "Provider", "Mission type", "Orbit", "Pad", "Location", "Country", "Probability (%)", "Details"),
        list.map { l -> listOf(Exporter.utc(l.netMs), Exporter.local(l.netMs), l.netPrecision, l.status, l.rocket, l.mission, l.provider, l.missionType, l.orbit, l.pad, l.location, l.countryCode, l.probability, l.pageUrl) },
        note = "Source: The Space Devs Launch Library 2")

    fun skyEvents(list: List<SkyEvent>): Sheet = Sheet(
        "Sky events", listOf("Date/time (UTC)", "Local", "Event", "Kind", "Details", "Moon illumination (%)", "Source"),
        list.map { e -> listOf(Exporter.utc(e.timeMs), Exporter.local(e.timeMs), e.title, e.kind, e.detail, r(e.moonIllum * 100, 0), e.source.url) })

    fun deepSpace(ap: List<CloseApproach>, sentry: List<SentryObject>, fb: List<Fireball>, comets: List<Comet>): List<Sheet> = listOf(
        Sheet("Asteroid close approaches", listOf("Object", "Designation", "Time (UTC)", "Distance (km)", "Distance (lunar)", "Distance (au)", "Rel. speed (km/s)", "H (mag)", "Size"),
            ap.map { listOf(it.fullName, it.des, Exporter.utc(it.timeMs), r(it.distKm, 0), r(it.distLd, 3), it.distAu, r(it.vRelKmS, 2), it.h, it.sizeLabel) }, note = "Source: NASA/JPL CNEOS CAD API"),
        Sheet("Sentry risk list", listOf("Object", "Designation", "Impact probability", "Palermo (cum.)", "Torino max", "Years", "Diameter (km)"),
            sentry.map { listOf(it.fullName, it.des, it.impactProb, it.palermoCum, it.torinoMax, it.range, it.diameterKm) }, note = "Source: NASA/JPL Sentry"),
        Sheet("Fireballs", listOf("Time (UTC)", "Energy (kt)", "Latitude", "Longitude", "Altitude (km)", "Velocity (km/s)"),
            fb.map { listOf(Exporter.utc(it.timeMs), it.energyKt, it.lat, it.lon, it.altKm, it.velKmS) }, note = "Source: NASA/JPL CNEOS fireballs"),
        Sheet("Comets", listOf("Comet", "Perihelion (UTC)", "q (au)", "e", "M1"),
            comets.map { listOf(it.name, Exporter.utc(it.perihelionMs), it.qAu, it.ecc, it.m1) }, note = "Source: NASA/JPL SBDB"),
    )

    fun weather(w: SpaceWeather?): List<Sheet> = if (w == null) emptyList() else listOf(
        Sheet("Kp index", listOf("Time (UTC)", "Kp"), w.kpRecent.map { listOf(Exporter.utc(it.first), it.second) }, note = "Source: NOAA SWPC"),
        Sheet("Solar flares", listOf("Begin (UTC)", "Class", "Peak (UTC)"), w.flares.map { listOf(Exporter.utc(it.first), it.second, Exporter.utc(it.third)) }, note = "Source: NOAA SWPC GOES X-ray"),
    )

    fun catalog(list: List<CatalogEntry>, title: String): Sheet = Sheet(
        title, listOf("Name", "NORAD", "COSPAR", "Class", "Type", "Period (min)", "Inclination (deg)", "Perigee (km)", "Apogee (km)", "Eccentricity", "Epoch (UTC)", "Groups"),
        list.map { e -> listOf(e.name, e.id, e.el.objectId, e.cls.name, e.kind.name, r(e.periodMin, 2), r(e.el.inclinationDeg, 3), r(e.perigeeKm, 1), r(e.apogeeKm, 1), e.el.eccentricity, utc(e.el.epochJd), e.groups.sorted().joinToString(" ")) },
        note = "Source: CelesTrak GP")

    fun hpop(o: HpopOutput): List<Sheet> {
        val el = o.elements; val f = o.input.fm
        val summary = listOf(
            listOf("Name", o.input.name), listOf("Epoch (UTC)", Exporter.utc(o.input.epochMs)), listOf("Input frame", o.input.frame.name),
            listOf("Input form", if (o.input.cartesian) "Cartesian" else "Classical"), listOf("Input values", o.input.values.joinToString(" ")),
            listOf("a (km)", el.a), listOf("e", el.e), listOf("i (deg)", el.iDeg), listOf("RAAN (deg)", el.raanDeg), listOf("arg perigee (deg)", el.argpDeg),
            listOf("true anomaly (deg)", el.trueAnomDeg), listOf("mean anomaly (deg)", el.meanAnomDeg), listOf("Period (min)", el.periodMin),
            listOf("Perigee altitude (km)", el.perigeeAltKm), listOf("Apogee altitude (km)", el.apogeeAltKm),
            listOf("Gravity", "EGM96 ${f.degree}x${f.degree}"), listOf("Sun & Moon", f.sunMoon), listOf("Drag", f.drag), listOf("SRP", f.srp),
            listOf("Mass (kg)", f.massKg), listOf("Cd", f.cd), listOf("Drag area (m2)", f.dragAreaM2), listOf("Cr", f.cr), listOf("SRP area (m2)", f.srpAreaM2),
            listOf("Span start (UTC)", Exporter.utc(o.startMs)), listOf("Span end (UTC)", Exporter.utc(o.endMs)),
            listOf("Re-entry (<100 km)", o.reentryMs?.let { Exporter.utc(it) }), listOf("Integrator steps", o.steps),
        )
        val eph = ArrayList<List<Any?>>()
        val span = o.result.endS - o.result.startS
        val step = maxOf(60.0, span / 20000.0)
        var t = o.result.startS
        while (t <= o.result.endS + 1e-6) {
            val s = o.result.stateJ2000(t) ?: break
            val msT = o.input.epochMs + t * 1000.0
            val fr = HpopFrames.At(HpopTime.jdUtc(msT), HpopTime.jdTt(msT))
            val e = HpopFrames.apply(fr.toEcef, doubleArrayOf(s[0], s[1], s[2])); val g = Astro.ecefToGeodetic(e)
            eph += listOf(Exporter.utc(msT.toLong()), r(t, 1), s[0], s[1], s[2], s[3], s[4], s[5], r(g[0], 5), r(g[1], 5), r(g[2], 3))
            t += step
        }
        return listOf(
            Sheet("Summary", listOf("Field", "Value"), summary, note = "XCosmo HPOP (Cowell / Dormand-Prince 5(4), EGM96, IAU-76/80)"),
            Sheet("Ephemeris J2000", listOf("Time (UTC)", "t from epoch (s)", "X (km)", "Y (km)", "Z (km)", "Vx (km/s)", "Vy (km/s)", "Vz (km/s)", "Lat (deg)", "Lon (deg)", "Alt (km)"), eph,
                note = "EME2000/J2000 frame, ${step.toInt()} s step"),
            Sheet("Passes", listOf("AOS (UTC)", "TCA (UTC)", "LOS (UTC)", "Max elevation (deg)", "AOS az", "LOS az"),
                o.passes.map { listOf(Exporter.utc(it.aosMs), Exporter.utc(it.tcaMs), Exporter.utc(it.losMs), r(it.maxEl, 2), r(it.aosAz, 1), r(it.losAz, 1)) },
                note = "Over ${o.observer}"),
        )
    }

    @Suppress("unused") private fun fmt(v: Double) = String.format(Locale.US, "%.3f", v)
}
