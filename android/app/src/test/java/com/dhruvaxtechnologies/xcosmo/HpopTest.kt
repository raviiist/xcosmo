package com.dhruvaxtechnologies.xcosmo

import com.dhruvaxtechnologies.xcosmo.orbit.ForceModel
import com.dhruvaxtechnologies.xcosmo.orbit.Hpop
import com.dhruvaxtechnologies.xcosmo.orbit.HpopData
import com.dhruvaxtechnologies.xcosmo.orbit.HpopFrames
import com.dhruvaxtechnologies.xcosmo.orbit.HpopTime
import com.dhruvaxtechnologies.xcosmo.orbit.Kepler
import com.dhruvaxtechnologies.xcosmo.orbit.StateFrame
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.BeforeClass
import org.junit.Test
import java.io.File
import kotlin.math.sqrt

/**
 * HPOP vs Orekit 13.1 NumericalPropagator (DormandPrince853, tol 1e-13) with the same force models:
 * EGM96 (HolmesFeatherstone), Sun/Moon from DE-430, isotropic SRP with conical shadow, isotropic drag in
 * the same exponential atmosphere. Reference positions are EME2000, km. Epoch 2026-11-29T12:00:00Z.
 */
class HpopTest {
    companion object {
        @BeforeClass @JvmStatic fun load() {
            val dir = listOf("src/main/assets/hpop", "app/src/main/assets/hpop").map { File(it) }.first { it.exists() }
            HpopData.load(File(dir, "egm96_70.txt").readText(), File(dir, "nut80.txt").readText())
        }
        val EPOCH = java.time.Instant.parse("2026-11-29T12:00:00Z").toEpochMilli()
    }

    private fun dist(a: DoubleArray, b: DoubleArray) = sqrt((0..2).sumOf { (a[it] - b[it]) * (a[it] - b[it]) })

    private fun check(fm: ForceModel, r: DoubleArray, v: DoubleArray, ref: List<Pair<Double, DoubleArray>>, tolKm: Double) {
        val hs = ref.map { it.first * 3600 }
        val res = Hpop(fm).propagate(EPOCH, r + v, minOf(0.0, hs.min()), maxOf(0.0, hs.max()))
        for ((h, p) in ref) {
            val s = res.stateJ2000(h * 3600)!!
            val d = dist(s, p)
            println("t=${h}h  |Δr| = ${"%.4f".format(d)} km")
            assertTrue("t=$h h: ${d} km", d < tolKm)
        }
    }

    @Test fun frames() {
        val fr = HpopFrames.At(HpopTime.jdUtc(EPOCH.toDouble()), HpopTime.jdTt(EPOCH.toDouble()))
        val v = doubleArrayOf(7000.0, 1000.0, 500.0)
        assertTrue(dist(HpopFrames.apply(fr.toTeme, v), doubleArrayOf(6992.514776570815, 1042.086668062115, 518.4519994039355)) < 0.002)
        assertTrue(dist(HpopFrames.apply(fr.toEcef, v), doubleArrayOf(-3544.239737681965, 6117.153879788652, 518.4525945761538)) < 0.01)
    }

    @Test fun leoGravity20() = check(ForceModel(20, false, false, false), doubleArrayOf(6778.137, 0.0, 0.0), doubleArrayOf(0.0, 4.7848, 6.0412), listOf(
        1.0 to doubleArrayOf(-4470.052254011316, -3239.652060572026, -4104.031186680257),
        6.0 to doubleArrayOf(3469.093926019502, -3684.8122853789855, -4551.656693948953),
        24.0 to doubleArrayOf(-4132.248511668375, 3633.614553530765, 4122.561477937315)), 0.005)

    @Test fun leoFullModel() = check(ForceModel(20, true, true, true, 1000.0, 10.0, 2.2, 10.0, 1.3), doubleArrayOf(6778.137, 0.0, 0.0), doubleArrayOf(0.0, 4.7848, 6.0412), listOf(
        1.0 to doubleArrayOf(-4470.032684601389, -3239.6560492260373, -4104.037640206838),
        6.0 to doubleArrayOf(3469.65214386403, -3684.591471633482, -4551.360391839909),
        24.0 to doubleArrayOf(-4140.333216708629, 3630.1525791414806, 4117.323872057262)), 0.01)

    @Test fun geoFullModel() = check(ForceModel(20, true, false, true, 1000.0, 20.0, 2.2, 20.0, 1.3), doubleArrayOf(42164.0, 0.0, 0.0), doubleArrayOf(0.0, 3.0747, 0.0), listOf(
        24.0 to doubleArrayOf(42157.13954092204, 730.0915956719701, -2.028628942519229),
        72.0 to doubleArrayOf(42106.18279939943, 2183.102775368153, -4.46171358451679)), 0.02)

    @Test fun meoBackward() = check(ForceModel(8, true, false, false), doubleArrayOf(26560.0, 0.0, 0.0), doubleArrayOf(0.0, 1.9375, 3.3558), listOf(
        -12.0 to doubleArrayOf(26557.659032867556, -172.4945597945963, -313.307967234206),
        -24.0 to doubleArrayOf(26550.49800975292, -344.90604561176696, -626.6097081325869)), 0.02)

    @Test fun keplerRoundTrip() {
        val (r, v) = Kepler.toCartesian(7000.0, 0.01, 51.6, 120.0, 30.0, 45.0)
        val c = Kepler.fromCartesian(r, v)
        assertEquals(7000.0, c.a, 1e-6); assertEquals(0.01, c.e, 1e-10); assertEquals(51.6, c.iDeg, 1e-9)
        assertEquals(120.0, c.raanDeg, 1e-9); assertEquals(30.0, c.argpDeg, 1e-7); assertEquals(45.0, c.trueAnomDeg, 1e-7)
        assertEquals(45.0, Kepler.meanToTrue(c.meanAnomDeg, 0.01), 1e-8)
    }

    @Test fun ecefInputRoundTrip() {
        val h = Hpop()
        val y = h.toJ2000(EPOCH, StateFrame.J2000, doubleArrayOf(7000.0, 1000.0, 500.0), doubleArrayOf(1.0, 7.0, 0.5))
        val fr = HpopFrames.At(HpopTime.jdUtc(EPOCH.toDouble()), HpopTime.jdTt(EPOCH.toDouble()))
        val re = HpopFrames.apply(fr.toEcef, doubleArrayOf(y[0], y[1], y[2]))
        val vi = HpopFrames.apply(fr.toEcef, doubleArrayOf(y[3], y[4], y[5]))
        val ve = doubleArrayOf(vi[0] + HpopFrames.OMEGA_E * re[1], vi[1] - HpopFrames.OMEGA_E * re[0], vi[2])
        val back = h.toJ2000(EPOCH, StateFrame.ECEF, re, ve)
        assertTrue(dist(back, y) < 1e-9)
        assertTrue(dist(doubleArrayOf(back[3], back[4], back[5]), doubleArrayOf(1.0, 7.0, 0.5)) < 1e-12)
    }
}
