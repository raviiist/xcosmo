package com.dhruvaxtechnologies.xcosmo.orbit

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.sqrt

/** Mean orbital elements in OMM terms (CelesTrak / Space-Track GP data). */
data class OrbitalElements(
    val noradId: Int,
    val name: String,
    val objectId: String,          // international designator, e.g. 1998-067A
    val epochJd: Double,           // UTC Julian date of the element epoch
    val meanMotionRevPerDay: Double,
    val eccentricity: Double,
    val inclinationDeg: Double,
    val raanDeg: Double,
    val argPerigeeDeg: Double,
    val meanAnomalyDeg: Double,
    val bstar: Double,
    val meanMotionDot: Double = 0.0,
    val meanMotionDdot: Double = 0.0,
)

/** Orbit regime, used for filters and colours. */
enum class OrbitClass { LEO, MEO, GEO, HEO }

/** What kind of object, derived from the catalogue name / SATCAT type. */
enum class ObjectKind { PAYLOAD, ROCKET_BODY, DEBRIS, STATION, UNKNOWN }

object Astro {
    const val DEG = PI / 180.0
    const val RAD = 180.0 / PI
    const val EARTH_RADIUS_KM = 6378.137
    private const val F = 1.0 / 298.257223563
    private const val E2 = F * (2 - F)
    const val AU_KM = 149597870.7

    fun jdFromMillis(ms: Long): Double = ms / 86400000.0 + 2440587.5
    fun millisFromJd(jd: Double): Long = Math.round((jd - 2440587.5) * 86400000.0)

    /** Parses an OMM epoch like 2026-11-28T10:15:30.123456 (UTC). */
    fun jdFromIso(iso: String): Double {
        val s = iso.trim().removeSuffix("Z")
        val date = s.substringBefore('T')
        val time = s.substringAfter('T', "00:00:00")
        val (y, mo, d) = date.split('-').map { it.toInt() }
        val tp = time.split(':')
        val h = tp.getOrNull(0)?.toDoubleOrNull() ?: 0.0
        val mi = tp.getOrNull(1)?.toDoubleOrNull() ?: 0.0
        val sec = tp.getOrNull(2)?.toDoubleOrNull() ?: 0.0
        return julianDay(y, mo, d) + (h + mi / 60.0 + sec / 3600.0) / 24.0
    }

    /** Julian day at 00:00 UTC of a Gregorian calendar date. */
    fun julianDay(y0: Int, m0: Int, d: Int): Double {
        var y = y0; var m = m0
        if (m <= 2) { y -= 1; m += 12 }
        val a = floor(y / 100.0)
        val b = 2 - a + floor(a / 4.0)
        return floor(365.25 * (y + 4716)) + floor(30.6001 * (m + 1)) + d + b - 1524.5
    }

    fun gmst(jd: Double): Double = Sgp4.gstime(jd)

    /** TEME position (km) → Earth-fixed (km), ignoring polar motion (sub-km effect). */
    fun temeToEcef(r: DoubleArray, jd: Double, out: DoubleArray = DoubleArray(3)): DoubleArray {
        val g = gmst(jd)
        val c = cos(g); val s = sin(g)
        val x = c * r[0] + s * r[1]
        val y = -s * r[0] + c * r[1]
        out[0] = x; out[1] = y; out[2] = r[2]
        return out
    }

    /** Earth-fixed → geodetic (lat°, lon°, alt km), WGS-84. */
    fun ecefToGeodetic(e: DoubleArray): DoubleArray {
        val x = e[0]; val y = e[1]; val z = e[2]
        val lon = atan2(y, x)
        val p = sqrt(x * x + y * y)
        var lat = atan2(z, p * (1 - E2))
        var alt = 0.0
        repeat(5) {
            val sl = sin(lat)
            val n = EARTH_RADIUS_KM / sqrt(1 - E2 * sl * sl)
            alt = p / cos(lat) - n
            lat = atan2(z, p * (1 - E2 * n / (n + alt)))
        }
        if (p < 1e-6) { alt = abs(z) - EARTH_RADIUS_KM * sqrt(1 - E2) }
        return doubleArrayOf(lat * RAD, normLon(lon * RAD), alt)
    }

    fun normLon(l: Double): Double { var x = (l + 180.0) % 360.0; if (x < 0) x += 360.0; return x - 180.0 }

    /** Observer position on the WGS-84 ellipsoid, Earth-fixed km. */
    fun observerEcef(latDeg: Double, lonDeg: Double, altKm: Double): DoubleArray {
        val lat = latDeg * DEG; val lon = lonDeg * DEG
        val sl = sin(lat)
        val n = EARTH_RADIUS_KM / sqrt(1 - E2 * sl * sl)
        return doubleArrayOf(
            (n + altKm) * cos(lat) * cos(lon),
            (n + altKm) * cos(lat) * sin(lon),
            (n * (1 - E2) + altKm) * sl,
        )
    }

    /** Topocentric look angles: [azimuth°, elevation°, range km]. */
    fun lookAngles(obs: Observer, satEcef: DoubleArray): DoubleArray {
        val dx = satEcef[0] - obs.ecef[0]
        val dy = satEcef[1] - obs.ecef[1]
        val dz = satEcef[2] - obs.ecef[2]
        val s = obs.sinLat * obs.cosLon * dx + obs.sinLat * obs.sinLon * dy - obs.cosLat * dz
        val e = -obs.sinLon * dx + obs.cosLon * dy
        val z = obs.cosLat * obs.cosLon * dx + obs.cosLat * obs.sinLon * dy + obs.sinLat * dz
        val range = sqrt(dx * dx + dy * dy + dz * dz)
        val el = asin((z / range).coerceIn(-1.0, 1.0)) * RAD
        var az = atan2(e, -s) * RAD
        if (az < 0) az += 360.0
        return doubleArrayOf(az, el, range)
    }

    /** Low-precision Sun position (Astronomical Almanac), TEME-ish equatorial frame, km. ~0.01°. */
    fun sunEci(jd: Double): DoubleArray {
        val n = jd - 2451545.0
        val l = (280.460 + 0.9856474 * n) * DEG
        val g = (357.528 + 0.9856003 * n) * DEG
        val lambda = l + (1.915 * sin(g) + 0.020 * sin(2 * g)) * DEG
        val eps = (23.439 - 0.0000004 * n) * DEG
        val rAu = 1.00014 - 0.01671 * cos(g) - 0.00014 * cos(2 * g)
        val r = rAu * AU_KM
        return doubleArrayOf(r * cos(lambda), r * cos(eps) * sin(lambda), r * sin(eps) * sin(lambda))
    }

    /** Sun right ascension / declination in degrees. */
    fun sunRaDec(jd: Double): DoubleArray {
        val s = sunEci(jd)
        val ra = atan2(s[1], s[0]) * RAD
        val dec = asin(s[2] / sqrt(s[0] * s[0] + s[1] * s[1] + s[2] * s[2])) * RAD
        return doubleArrayOf(if (ra < 0) ra + 360 else ra, dec)
    }

    /** Sun elevation at the observer, degrees. */
    fun sunElevation(obs: Observer, jd: Double): Double {
        val s = sunEci(jd)
        val e = temeToEcef(s, jd)
        return lookAngles(obs, e)[1]
    }

    /** Sub-solar point (lat°, lon°). */
    fun subSolar(jd: Double): DoubleArray {
        val e = temeToEcef(sunEci(jd), jd)
        val lat = atan2(e[2], sqrt(e[0] * e[0] + e[1] * e[1])) * RAD
        val lon = atan2(e[1], e[0]) * RAD
        return doubleArrayOf(lat, lon)
    }

    /**
     * True if the satellite (TEME km) is in sunlight — cylindrical-cone shadow test with the
     * Earth's umbra treated as a cylinder (good to a few seconds at shadow entry for LEO).
     */
    fun isSunlit(rSat: DoubleArray, jd: Double): Boolean {
        val s = sunEci(jd)
        val sl = sqrt(s[0] * s[0] + s[1] * s[1] + s[2] * s[2])
        val ux = s[0] / sl; val uy = s[1] / sl; val uz = s[2] / sl
        val dot = rSat[0] * ux + rSat[1] * uy + rSat[2] * uz
        if (dot > 0) return true
        val px = rSat[0] - dot * ux; val py = rSat[1] - dot * uy; val pz = rSat[2] - dot * uz
        val perp = sqrt(px * px + py * py + pz * pz)
        return perp > EARTH_RADIUS_KM
    }

    /** Moon illuminated fraction 0..1 and phase angle (0 = new) using a simple elongation model. */
    fun moonIllumination(jd: Double): Double {
        val d = jd - 2451545.0
        val l = (218.316 + 13.176396 * d) * DEG
        val m = (134.963 + 13.064993 * d) * DEG
        val lonMoon = l + 6.289 * DEG * sin(m)
        val ls = (280.460 + 0.9856474 * d) * DEG
        val gs = (357.528 + 0.9856003 * d) * DEG
        val lonSun = ls + (1.915 * sin(gs) + 0.020 * sin(2 * gs)) * DEG
        val elong = lonMoon - lonSun
        return (1 - cos(elong)) / 2
    }

    /** Moon age in days since new moon (0..29.5). */
    fun moonAgeDays(jd: Double): Double {
        val synodic = 29.530588853
        val ref = 2451550.1   // new moon 2000 Jan 6 18:14 UT
        var a = (jd - ref) % synodic
        if (a < 0) a += synodic
        return a
    }

    /** Altitude (°) of a fixed RA/Dec point (deg) at the observer. */
    fun raDecElevation(obs: Observer, jd: Double, raDeg: Double, decDeg: Double): Double {
        val lst = gmst(jd) + obs.lonDeg * DEG
        val ha = lst - raDeg * DEG
        val dec = decDeg * DEG
        val lat = obs.latDeg * DEG
        return asin(sin(lat) * sin(dec) + cos(lat) * cos(dec) * cos(ha)) * RAD
    }

    fun classify(sgp: Sgp4): OrbitClass {
        val periodMin = sgp.periodMinutes
        val apo = sgp.apogeeKm
        val per = sgp.perigeeKm
        val ecc = (apo - per) / (apo + per + 2 * 6378.135)
        return when {
            ecc > 0.25 -> OrbitClass.HEO
            periodMin < 128.0 -> OrbitClass.LEO            // apogee below ~2,000 km
            periodMin > 1300.0 && periodMin < 1580.0 -> OrbitClass.GEO   // ~24 h
            periodMin >= 1580.0 -> OrbitClass.HEO
            else -> OrbitClass.MEO
        }
    }

    fun kindFromName(name: String): ObjectKind {
        val n = name.uppercase()
        return when {
            n.contains(" DEB") || n.endsWith("DEB") || n.contains("DEBRIS") -> ObjectKind.DEBRIS
            n.contains("R/B") || n.contains("ROCKET BODY") || n.contains("AKM") || n.contains("PKM") -> ObjectKind.ROCKET_BODY
            n.startsWith("ISS") || n.contains("ZARYA") || n.startsWith("CSS") || n.contains("TIANHE") ||
                n.contains("TIANGONG") -> ObjectKind.STATION
            else -> ObjectKind.PAYLOAD
        }
    }

    /** Great-circle angle between two lat/lon points, degrees. */
    fun centralAngle(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val p1 = lat1 * DEG; val p2 = lat2 * DEG; val dl = (lon2 - lon1) * DEG
        val c = sin(p1) * sin(p2) + cos(p1) * cos(p2) * cos(dl)
        return acos(c.coerceIn(-1.0, 1.0)) * RAD
    }

    /** Ground-range radius (deg of arc) within which an object at [altKm] is above [minElDeg]. */
    fun visibilityRadiusDeg(altKm: Double, minElDeg: Double): Double {
        val re = 6371.0
        val el = minElDeg * DEG
        val eta = asin(re / (re + altKm) * cos(el))
        return (PI / 2 - el - eta) * RAD
    }

    /** Compass label for an azimuth. */
    fun compass(az: Double): String {
        val pts = arrayOf("N", "NNE", "NE", "ENE", "E", "ESE", "SE", "SSE", "S", "SSW", "SW", "WSW", "W", "WNW", "NW", "NNW")
        return pts[(((az % 360) + 360) % 360 / 22.5 + 0.5).toInt() % 16]
    }

}

/** An observer location with cached trig. */
class Observer(val latDeg: Double, val lonDeg: Double, val altKm: Double = 0.0, val name: String = "") {
    val ecef: DoubleArray = Astro.observerEcef(latDeg, lonDeg, altKm)
    val sinLat = sin(latDeg * Astro.DEG)
    val cosLat = cos(latDeg * Astro.DEG)
    val sinLon = sin(lonDeg * Astro.DEG)
    val cosLon = cos(lonDeg * Astro.DEG)
}
