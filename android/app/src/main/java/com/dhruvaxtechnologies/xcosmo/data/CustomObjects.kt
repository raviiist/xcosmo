package com.dhruvaxtechnologies.xcosmo.data

import android.content.Context
import com.dhruvaxtechnologies.xcosmo.Diagnostics
import com.dhruvaxtechnologies.xcosmo.orbit.ForceModel
import com.dhruvaxtechnologies.xcosmo.orbit.Hpop
import com.dhruvaxtechnologies.xcosmo.orbit.HpopTime
import com.dhruvaxtechnologies.xcosmo.orbit.Kepler
import com.dhruvaxtechnologies.xcosmo.orbit.OrbitalElements
import com.dhruvaxtechnologies.xcosmo.orbit.StateFrame
import com.dhruvaxtechnologies.xcosmo.orbit.TleFit
import com.dhruvaxtechnologies.xcosmo.orbit.TleParse
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.max
import kotlin.math.min

/** Flexible UTC epoch parsing shared by the HPOP screen and the bulk import. */
object Epochs {
    private val FMTS = listOf("yyyy-MM-dd HH:mm:ss.SSSSSS", "yyyy-MM-dd HH:mm:ss.SSS", "yyyy-MM-dd HH:mm:ss.SS", "yyyy-MM-dd HH:mm:ss.S",
        "yyyy-MM-dd HH:mm:ss", "yyyy-MM-dd HH:mm", "yyyy/MM/dd HH:mm:ss", "yyyy/MM/dd HH:mm:ss.SSS", "dd-MM-yyyy HH:mm:ss", "dd/MM/yyyy HH:mm:ss")
        .map { DateTimeFormatter.ofPattern(it) }

    fun parse(s: String): Long? {
        val x = s.trim().removeSuffix("Z").removeSuffix("UTC").removeSuffix("utc").trim().replace('T', ' ')
        if (x.isEmpty()) return null
        for (f in FMTS) runCatching { return LocalDateTime.parse(x, f).toInstant(ZoneOffset.UTC).toEpochMilli() }
        runCatching { return LocalDate.parse(x).atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli() }
        // day-of-year: 2026-334 12:00:00(.sss)
        Regex("^(\\d{4})-(\\d{3})(?: (\\d{2}):(\\d{2}):(\\d{2}(?:\\.\\d+)?))?$").find(x)?.let { m ->
            val (y, d) = m.groupValues[1].toInt() to m.groupValues[2].toInt()
            val base = LocalDate.ofYearDay(y, d).atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli()
            val h = m.groupValues[3].toIntOrNull() ?: 0; val mi = m.groupValues[4].toIntOrNull() ?: 0; val sec = m.groupValues[5].toDoubleOrNull() ?: 0.0
            return base + h * 3600_000L + mi * 60_000L + (sec * 1000).toLong()
        }
        // Julian date: "JD 2461374.0" or a bare 7-digit JD
        Regex("^(?:JD\\s*)?(24\\d{5}(?:\\.\\d+)?)$", RegexOption.IGNORE_CASE).find(x)?.let { m ->
            return ((m.groupValues[1].toDouble() - 2440587.5) * 86400000.0).toLong()
        }
        return null
    }
}

/** One object the user added: its SGP4 elements (from a TLE, or fitted to an HPOP propagation of a state vector). */
data class CustomObject(
    val id: Int,
    val name: String,
    /** "tle" or "state". */
    val source: String,
    val el: OrbitalElements,
    val fitRmsKm: Double?,
    val fitMaxKm: Double?,
    val fitSpanH: Double?,
    /** The original input line(s), kept so the object can be re-processed or exported. */
    val inputText: String,
    val addedMs: Long,
) {
    fun toJson(): JSONObject = JSONObject().put("id", id).put("name", name).put("src", source).put("rms", fitRmsKm).put("max", fitMaxKm)
        .put("span", fitSpanH).put("in", inputText).put("added", addedMs)
        .put("el", JSONObject().put("oid", el.objectId).put("jd", el.epochJd).put("n", el.meanMotionRevPerDay).put("e", el.eccentricity)
            .put("i", el.inclinationDeg).put("raan", el.raanDeg).put("w", el.argPerigeeDeg).put("m", el.meanAnomalyDeg).put("b", el.bstar)
            .put("nd", el.meanMotionDot).put("ndd", el.meanMotionDdot))

    companion object {
        fun fromJson(o: JSONObject): CustomObject {
            val e = o.getJSONObject("el")
            val id = o.getInt("id"); val name = o.getString("name")
            fun d(k: String) = o.optDouble(k).takeIf { !it.isNaN() }
            return CustomObject(id, name, o.optString("src", "tle"),
                OrbitalElements(id, name, e.optString("oid"), e.getDouble("jd"), e.getDouble("n"), e.getDouble("e"), e.getDouble("i"),
                    e.getDouble("raan"), e.getDouble("w"), e.getDouble("m"), e.optDouble("b", 0.0), e.optDouble("nd", 0.0), e.optDouble("ndd", 0.0)),
                d("rms"), d("max"), d("span"), o.optString("in"), o.optLong("added"))
        }
    }
}

/** One line/set of the import text after parsing (before processing). */
sealed class ImportItem {
    abstract val name: String
    abstract val raw: String
    data class Tle(override val name: String, val l1: String, val l2: String, override val raw: String) : ImportItem()
    data class State(override val name: String, val input: HpopInput, override val raw: String) : ImportItem()
    data class Bad(override val name: String, val reason: String, override val raw: String) : ImportItem()
}

data class ImportResult(val item: ImportItem, val obj: CustomObject?, val error: String?)

/**
 * The user's own objects ("My objects"). They are merged into the catalogue with IDs from 900000 up,
 * so passes, ground-station schedules, search, the globe, pins and exports work exactly as for public
 * objects. Collision screening for them runs on the phone (see orbit/Screening.kt).
 */
object CustomObjects {
    const val ID_BASE = 900000
    const val TEMPLATE = "# name, epoch (UTC), frame (J2000|TEME|ECEF), type (cart|kep|kep-mean), x|a, y|e, z|i, vx|RAAN, vy|argp, vz|anomaly [, mass kg, Cd, drag area m2, Cr, SRP area m2]\n" +
        "MYSAT-1, 2026-11-30 06:00:00, J2000, cart, 6778.137, 0, 0, 0, 4.7848, 6.0412\n" +
        "MYSAT-2, 2026-11-30 06:00:00, TEME, kep, 7078.137, 0.001, 97.6, 45.0, 90.0, 0.0, 800, 2.2, 6, 1.3, 6\n" +
        "# Two-line element sets (2 or 3 lines each) can be pasted too."

    val objects = MutableStateFlow<List<CustomObject>>(emptyList())
    private var file: File? = null

    fun init(ctx: Context) {
        val f = File(ctx.filesDir, "custom/objects.json").apply { parentFile?.mkdirs() }
        file = f
        objects.value = runCatching {
            val a = JSONArray(f.readText()); (0 until a.length()).map { CustomObject.fromJson(a.getJSONObject(it)) }
        }.getOrDefault(emptyList())
    }

    @Synchronized private fun save(list: List<CustomObject>) {
        objects.value = list.sortedBy { it.id }
        file?.writeText(JSONArray(objects.value.map { it.toJson() }).toString())
    }

    fun nextIds(n: Int): List<Int> {
        val start = max(ID_BASE + 1, (objects.value.maxOfOrNull { it.id } ?: ID_BASE) + 1)
        return (start until start + n).toList()
    }

    fun add(list: List<CustomObject>) = save(objects.value + list)
    fun remove(ids: Set<Int>) = save(objects.value.filter { it.id !in ids })
    fun get(id: Int) = objects.value.firstOrNull { it.id == id }
    fun isCustom(id: Int) = id >= ID_BASE

    // ---------------- parsing ----------------
    private val FRAMES = mapOf("J2000" to StateFrame.J2000, "EME2000" to StateFrame.J2000, "GCRF" to StateFrame.J2000, "ICRF" to StateFrame.J2000,
        "TEME" to StateFrame.TEME, "ECEF" to StateFrame.ECEF, "ITRF" to StateFrame.ECEF, "ECF" to StateFrame.ECEF)

    fun parse(text: String, defaults: ForceModel): List<ImportItem> {
        val out = ArrayList<ImportItem>()
        // TLE sets first (they span several lines)
        val tleLines = HashSet<String>()
        for ((name, l1, l2) in TleParse.sets(text)) {
            out += ImportItem.Tle(name, l1, l2, listOf(name, l1, l2).filter { it.isNotBlank() }.joinToString("\n"))
            tleLines += l1; tleLines += l2; if (name.isNotBlank()) tleLines += name
        }
        for (raw in text.lines()) {
            val line = raw.trim()
            if (line.isEmpty() || line.startsWith("#") || line.startsWith("//") || line in tleLines) continue
            if (line.startsWith("1 ") || line.startsWith("2 ")) continue
            val tok = line.split(Regex("\\s*[,;\\t]\\s*")).map { it.trim() }.filter { it.isNotEmpty() }
            if (tok.size < 8) { if (tok.size > 1) out += ImportItem.Bad(tok.firstOrNull() ?: "?", "needs name, epoch and 6 numbers", line); continue }
            val name = tok[0]
            // skip a header line
            if (name.equals("name", true) || tok[1].equals("epoch", true)) continue
            val ep = Epochs.parse(tok[1]) ?: run { out += ImportItem.Bad(name, "epoch not understood: ${tok[1]}", line); null } ?: continue
            var k = 2
            var frame = StateFrame.J2000
            FRAMES[tok[k].uppercase(Locale.US)]?.let { frame = it; k++ }
            var cart = true; var mean = false
            when (tok.getOrNull(k)?.lowercase(Locale.US)) {
                "cart", "cartesian", "xyz", "rv" -> { k++ }
                "kep", "keplerian", "classical", "coe", "kep-true" -> { cart = false; k++ }
                "kep-mean", "mean" -> { cart = false; mean = true; k++ }
            }
            val nums = tok.drop(k).map { it.replace('D', 'E').replace('d', 'e').toDoubleOrNull() }
            if (nums.size < 6 || nums.take(6).any { it == null }) { out += ImportItem.Bad(name, "6 numbers expected after the epoch", line); continue }
            val v = nums.take(6).map { it!! }
            val extra = nums.drop(6).map { it ?: Double.NaN }
            fun ex(i: Int, d: Double) = extra.getOrNull(i)?.takeIf { !it.isNaN() && it > 0 } ?: d
            val fm = defaults.copy(massKg = ex(0, defaults.massKg), cd = ex(1, defaults.cd), dragAreaM2 = ex(2, defaults.dragAreaM2),
                cr = ex(3, defaults.cr), srpAreaM2 = ex(4, defaults.srpAreaM2))
            if (!cart && frame == StateFrame.ECEF) { out += ImportItem.Bad(name, "classical elements need J2000 or TEME", line); continue }
            out += ImportItem.State(name, HpopInput(name, ep, frame, cart, v, mean, fm, 0.0, 0.0), line)
        }
        return out
    }

    // ---------------- processing ----------------
    /** Turns parsed items into objects (HPOP + SGP4 fit for state vectors, direct for TLEs). Runs on all cores. */
    suspend fun process(ctx: Context, items: List<ImportItem>, onProgress: (Int, Int) -> Unit): List<ImportResult> = withContext(Dispatchers.Default) {
        HpopService.ensureData(ctx)
        val good = items.filter { it !is ImportItem.Bad }
        val ids = nextIds(good.size)
        val idOf = java.util.IdentityHashMap<ImportItem, Int>().also { m -> good.forEachIndexed { i, it -> m[it] = ids[i] } }
        var done = 0
        val sem = Semaphore(max(1, Runtime.getRuntime().availableProcessors() - 1))
        val results = coroutineScope {
            items.map { item ->
                async {
                    sem.withPermit {
                        val r = when (item) {
                            is ImportItem.Bad -> ImportResult(item, null, item.reason)
                            is ImportItem.Tle -> runCatching {
                                val id = idOf[item]!!
                                val el = TleParse.parse(item.name, item.l1, item.l2)
                                val name = item.name.ifBlank { "TLE ${el.noradId}" }
                                ImportResult(item, CustomObject(id, name, "tle", el.copy(noradId = id, name = name), null, null, null, item.raw, System.currentTimeMillis()), null)
                            }.getOrElse { ImportResult(item, null, it.message ?: "TLE not understood") }
                            is ImportItem.State -> runCatching {
                                ImportResult(item, fromState(idOf[item]!!, item.name, item.input, item.raw), null)
                            }.getOrElse { Diagnostics.log("custom ${item.name}: $it"); ImportResult(item, null, it.message ?: it.javaClass.simpleName) }
                        }
                        synchronized(this@CustomObjects) { done++ }
                        onProgress(done, items.size)
                        r
                    }
                }
            }.awaitAll()
        }
        results
    }

    /** HPOP propagation (centred on the epoch) + least-squares SGP4 fit → a catalogue-compatible object. */
    fun fromState(id: Int, name: String, input: HpopInput, raw: String): CustomObject {
        val v = input.values
        val (r, vel) = if (input.cartesian) doubleArrayOf(v[0], v[1], v[2]) to doubleArrayOf(v[3], v[4], v[5]) else {
            val nu = if (input.meanAnomaly) Kepler.meanToTrue(v[5], v[1]) else v[5]
            Kepler.toCartesian(v[0], v[1], v[2], v[3], v[4], nu)
        }
        val hp = Hpop(input.fm)
        val y0 = hp.toJ2000(input.epochMs, input.frame, r, vel)
        val k = Kepler.fromCartesian(doubleArrayOf(y0[0], y0[1], y0[2]), doubleArrayOf(y0[3], y0[4], y0[5]))
        require(k.e < 0.98 && k.perigeeAltKm > 90) { "not a closed orbit above the atmosphere (perigee ${"%.0f".format(Locale.US, k.perigeeAltKm)} km)" }
        // fit span: 3 revolutions, at least 24 h, at most 72 h, centred on the epoch
        val spanH = min(72.0, max(24.0, 3 * k.periodMin / 60.0))
        val half = spanH * 3600 / 2
        val res = hp.propagate(input.epochMs, y0, -half, half)
        require(res.reentryS == null) { "re-enters within the fit span" }
        val s0 = res.stateTeme(0.0)!!
        val n = 240
        val times = DoubleArray(n + 1) { -half + 2 * half * it / n }
        val fitB = input.fm.drag && k.perigeeAltKm < 800
        val f = TleFit.fit(id, name, "", input.epochMs, doubleArrayOf(s0[0], s0[1], s0[2]), doubleArrayOf(s0[3], s0[4], s0[5]), times,
            { t -> res.stateTeme(t)?.let { doubleArrayOf(it[0], it[1], it[2]) } }, fitB)
        return CustomObject(id, name, "state", f.el, f.rmsKm, f.maxKm, spanH, raw, System.currentTimeMillis())
    }

    /** Saves the result of the single-object HPOP screen as a custom object. */
    suspend fun fromHpop(ctx: Context, out: HpopOutput): CustomObject = withContext(Dispatchers.Default) {
        HpopService.ensureData(ctx)
        val i = out.input
        val raw = listOf(i.name, com.dhruvaxtechnologies.xcosmo.ui.export.Exporter.utc(i.epochMs), i.frame.name,
            if (i.cartesian) "cart" else if (i.meanAnomaly) "kep-mean" else "kep").joinToString(", ") + ", " + i.values.joinToString(", ") +
            ", ${i.fm.massKg}, ${i.fm.cd}, ${i.fm.dragAreaM2}, ${i.fm.cr}, ${i.fm.srpAreaM2}"
        val o = fromState(nextIds(1).first(), i.name, i, raw)
        add(listOf(o))
        o
    }

    @Suppress("unused") private fun jd(ms: Long) = HpopTime.jdUtc(ms.toDouble())
}
