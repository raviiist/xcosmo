package com.dhruvaxtechnologies.xcosmo

import com.dhruvaxtechnologies.xcosmo.data.CustomObjects
import com.dhruvaxtechnologies.xcosmo.data.Epochs
import com.dhruvaxtechnologies.xcosmo.data.ImportItem
import com.dhruvaxtechnologies.xcosmo.orbit.Astro
import com.dhruvaxtechnologies.xcosmo.orbit.ForceModel
import com.dhruvaxtechnologies.xcosmo.orbit.HpopData
import com.dhruvaxtechnologies.xcosmo.orbit.OrbitalElements
import com.dhruvaxtechnologies.xcosmo.orbit.Screening
import com.dhruvaxtechnologies.xcosmo.orbit.Sgp4
import com.dhruvaxtechnologies.xcosmo.orbit.Tle
import com.dhruvaxtechnologies.xcosmo.orbit.TleParse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.BeforeClass
import org.junit.Test
import java.io.File

class CustomObjectsTest {
    companion object {
        @BeforeClass @JvmStatic fun load() {
            val dir = listOf("src/main/assets/hpop", "app/src/main/assets/hpop").map { File(it) }.first { it.exists() }
            HpopData.load(File(dir, "egm96_70.txt").readText(), File(dir, "nut80.txt").readText())
        }
    }

    @Test fun epochs() {
        val ref = java.time.Instant.parse("2026-11-30T06:00:00Z").toEpochMilli()
        assertEquals(ref, Epochs.parse("2026-11-30 06:00:00"))
        assertEquals(ref, Epochs.parse("2026-11-30T06:00:00Z"))
        assertEquals(ref, Epochs.parse("2026-334 06:00:00"))
        assertEquals(ref + 123, Epochs.parse("2026-11-30 06:00:00.123"))
        assertEquals(ref.toDouble(), Epochs.parse("JD 2461374.75")!!.toDouble(), 1.0)
    }

    @Test fun parseTemplateAndTle() {
        val tle = "ISS (ZARYA)\n1 25544U 98067A   26333.44526620  .00016917  00000+0  31415-3 0  9990\n2 25544  51.6377 210.1234 0004312  95.4321 264.8765 15.50103472    05"
        val items = CustomObjects.parse(CustomObjects.TEMPLATE + "\n" + tle, ForceModel())
        assertEquals(2, items.count { it is ImportItem.State })
        assertEquals(1, items.count { it is ImportItem.Tle })
        val kep = items.filterIsInstance<ImportItem.State>()[1]
        assertTrue(!kep.input.cartesian); assertEquals(800.0, kep.input.fm.massKg, 0.0); assertEquals(6.0, kep.input.fm.dragAreaM2, 0.0)
        val t = items.filterIsInstance<ImportItem.Tle>()[0]
        val el = TleParse.parse(t.name, t.l1, t.l2)
        assertEquals(25544, el.noradId); assertEquals(15.50103472, el.meanMotionRevPerDay, 1e-9); assertEquals(0.00031415, el.bstar, 1e-12)
        assertEquals(0.00016917, el.meanMotionDot, 1e-12); assertEquals("1998-067A", el.objectId)
    }

    @Test fun stateVectorFitsSgp4() {
        val items = CustomObjects.parse(CustomObjects.TEMPLATE, ForceModel(20, true, true, true))
        for ((n, it) in items.filterIsInstance<ImportItem.State>().withIndex()) {
            val o = CustomObjects.fromState(900001 + n, it.name, it.input, it.raw)
            println("${o.name}: rms ${o.fitRmsKm} km, max ${o.fitMaxKm} km")
            assertTrue("fit rms ${o.fitRmsKm}", o.fitRmsKm!! < 2.0)
            val (l1, l2) = Tle.lines(o.el)
            val back = TleParse.parse(o.name, l1, l2)
            assertEquals(o.el.meanMotionRevPerDay, back.meanMotionRevPerDay, 1e-7)
            assertNotNull(Sgp4(back))
        }
    }

    @Test fun screeningFindsForcedApproach() {
        // two objects on crossing orbits that share a point at the same time (from the same epoch geometry)
        val jd = Astro.jdFromMillis(1796040000000L)
        fun el(id: Int, inc: Double, raan: Double, m: Double) = OrbitalElements(id, "O$id", "", jd, 15.2, 0.0005, inc, raan, 0.0, m, 1e-4, 0.0, 0.0)
        val a = el(900001, 51.6, 0.0, 0.0)
        val b = el(1, 97.5, 0.0, 0.0)   // both at the ascending node at epoch → collide at t≈0, then diverge
        val prim = listOf(Screening.Primary(a.noradId, a.name, a, 480.0, 500.0))
        val sec = listOf(Screening.Secondary(b.noradId, b.name, b, 480.0, 500.0))
        val ev = Screening.run(prim, sec, Astro.millisFromJd(jd) - 300_000, 2.0, 25.0, 1.0, 20.0, 2)
        println(ev)
        assertTrue("expected a close approach, got $ev", ev.any { it.missKm < 25.0 && kotlin.math.abs(it.tcaMs - Astro.millisFromJd(jd)) < 120_000 })
    }
}
