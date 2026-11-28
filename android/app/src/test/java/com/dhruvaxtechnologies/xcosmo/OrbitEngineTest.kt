package com.dhruvaxtechnologies.xcosmo

import com.dhruvaxtechnologies.xcosmo.orbit.Observer
import com.dhruvaxtechnologies.xcosmo.orbit.OrbitalElements
import com.dhruvaxtechnologies.xcosmo.orbit.PassFinder
import com.dhruvaxtechnologies.xcosmo.orbit.Sgp4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Reference values from the python-sgp4 package (Vallado's verification set, SGP4-VER.TLE),
 * including deep-space (12 h Molniya, GEO) cases. Our port must agree to well under a metre.
 */
class OrbitEngineTest {
    data class Case(val id: Int, val epochJd: Double, val n: Double, val e: Double, val i: Double, val raan: Double,
                    val argp: Double, val m: Double, val bstar: Double, val tsince: Double, val x: Double, val y: Double, val z: Double)

    private val cases = listOf(
        Case(5, 2451723.28495062, 10.824191569999998, 0.1859667, 34.2682, 348.7242, 331.7664, 19.3264, 2.8098e-05, -1440.0, 3758.7974712580753, 6348.444652013776, 4644.599251719972),
        Case(6251, 2453912.32412014, 15.563872910000002, 0.0030035, 58.0579, 54.0425, 139.1568, 221.1854, 0.00012808, -100.0, 4885.614953411436, 3812.045144588946, -2800.140533535771),
        Case(9880, 2453912.06157475, 2.00813614, 0.7069051, 64.5968, 349.3786, 270.0229, 16.332, 0.0001, 0.0, 13020.067507843205, -2449.071934995316, 1.158960302719138),
        Case(11801, 2444468.79629788, 2.28537848, 0.7318036, 46.79160000000001, 230.4354, 47.4722, 10.4117, 0.014310999999999999, 60.0, 14347.235836263102, 18291.73191416633, -650.8897579598085),
        Case(16925, 2453887.17415771, 4.88511875, 0.5596327, 62.0906, 295.0239, 245.1593, 47.969, 0.00018784000000000002, 360.0, 12805.224421995379, -10258.946671773894, 13780.164867382477),
        Case(21897, 2453911.52341244, 2.01269994, 0.742169, 62.1749, 198.0096, 253.04620000000003, 20.1561, -0.00013525, 720.0, -15302.388453752867, -5556.434402997025, 1095.950887533264),
        Case(23177, 2453910.95752052, 2.25906668, 0.7258491, 7.049600000000001, 179.8238, 296.0482, 8.3061, 0.0007659, -100.0, 22862.67642606464, -8504.754282852275, 1050.8164835501786),
        Case(23599, 2453907.26535463, 4.47796565, 0.5782022, 6.9327, 0.2849, 274.4436, 25.2425, 0.0012956, 0.0, 9892.63794340703, 35.761449690835626, -1.08228837647185),
        Case(25954, 2453044.18057285, 1.00271289, 0.0001765, 0.0004, 243.81360000000004, 15.5294, 22.7134, 0.0, 60.0, 19225.943775345975, -37519.331881823935, 6.835317307203321),
        Case(26975, 2453910.35818871, 2.05657553, 0.5602877, 68.4714, 236.13030000000003, 123.74839999999999, 302.5767, 0.0001, 360.0, -16785.455074645273, -734.7915970418146, -34300.570858525556),
        Case(28129, 2453911.07071136, 2.00562768, 0.0048506, 54.7298, 324.8098, 266.264, 93.1663, 0.0001, 720.0, 21858.238381485004, -15101.516615538854, 387.34517048078334),
        Case(28623, 2453913.31079184, 3.7947716199999997, 0.6249053, 28.52, 114.9834, 170.255, 212.8965, 0.0009639, 4320.0, 6910.853141121646, -2479.6718387019273, -2941.0134016232446),
        Case(29141, 2453905.76783845, 15.93343074, 0.0015848, 82.4288, 273.4882, 277.21240000000006, 83.9133, 0.13519, 2880.0, -93225.48231678242, -1163761.4922782006, -843511.6568552062),
        Case(88888, 2444514.48708465, 16.05824518, 0.0086731, 72.8435, 115.96890000000002, 52.6988, 110.5714, 6.6816e-05, 4320.0, 2819.1669627072547, -4342.858277516721, -4249.097093257569),
    )

    @Test fun sgp4MatchesReference() {
        val r = DoubleArray(3); val v = DoubleArray(3)
        for (c in cases) {
            val s = Sgp4(OrbitalElements(c.id, "T", "", c.epochJd, c.n, c.e, c.i, c.raan, c.argp, c.m, c.bstar))
            assertTrue("propagation failed for ${c.id}", s.propagate(c.tsince, r, v))
            assertEquals("x ${c.id}", c.x, r[0], 1e-3)
            assertEquals("y ${c.id}", c.y, r[1], 1e-3)
            assertEquals("z ${c.id}", c.z, r[2], 1e-3)
        }
    }

    /** ISS-like orbit over Bengaluru: reference events from Skyfield (find_events, 10° horizon). */
    @Test fun passesMatchSkyfield() {
        val el = OrbitalElements(25544, "ISS", "1998-067A", 2461373.0, 15.5, 0.0004, 51.64, 120.0, 90.0, 270.0, 0.00021)
        val ps = PassFinder.passes(el, Observer(12.97, 77.59), 2461373.0, 2461374.0, 10.0)
        assertEquals(2, ps.size)
        // 2026-11-28 22:50:59 / 22:54:19 / 22:57:38 UTC, max 79.93°
        assertEquals(2461372.5 + (22 * 3600 + 50 * 60 + 59.3) / 86400.0, ps[0].aosJd, 3.0 / 86400)
        assertEquals(2461372.5 + (22 * 3600 + 57 * 60 + 38.3) / 86400.0, ps[0].losJd, 3.0 / 86400)
        assertEquals(79.93, ps[0].maxElDeg, 0.1)
        assertEquals(30.45, ps[1].maxElDeg, 0.1)
    }
}
