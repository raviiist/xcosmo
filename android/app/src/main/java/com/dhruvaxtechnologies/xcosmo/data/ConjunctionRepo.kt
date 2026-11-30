package com.dhruvaxtechnologies.xcosmo.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.LocalDateTime
import java.time.ZoneOffset
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.pow

/** One predicted close approach (SOCRATES). */
data class Conjunction(
    val id1: Int, val name1: String, val id2: Int, val name2: String,
    val tcaMs: Long, val rangeKm: Double, val relSpeedKmS: Double, val maxProb: Double, val dilutionKm: Double,
    val dse1: Double, val dse2: Double,
) {
    fun other(of: Int): Pair<Int, String> = if (of == id1) id2 to name2 else id1 to name1
    val key: String get() = "$id1-$id2-${tcaMs / 60000}"
}

/** Things noticed about a pinned object between two catalogue updates. */
data class WatchNote(val id: Int, val name: String, val kind: String, val text: String, val timeMs: Long)

data class WatchState(
    val conjunctions: Map<Int, List<Conjunction>> = emptyMap(),
    val notes: List<WatchNote> = emptyList(),
    val updatedMs: Long = 0,
    val loading: Boolean = false,
    val error: String? = null,
)

/**
 * Collision watch for pinned satellites, using CelesTrak SOCRATES Plus (runs 3× a day, screens every
 * active payload against the whole public catalogue, reports approaches within 5 km over 7 days).
 */
class ConjunctionRepo(private val ctx: Context, private val prefs: Prefs, private val feed: FeedRepo) {
    val state = MutableStateFlow(WatchState())
    private val dir = File(ctx.filesDir, "watch").apply { mkdirs() }

    private val candidates = listOf(
        "https://celestrak.org/SOCRATES/table-socrates.php?CATNR={id}&ORDER=MAXPROB&MAX=50",
    )

    fun loadCached() {
        val map = HashMap<Int, List<Conjunction>>()
        dir.listFiles()?.filter { it.name.startsWith("soc_") }?.forEach { f ->
            val id = f.name.removePrefix("soc_").removeSuffix(".csv").toIntOrNull() ?: return@forEach
            if (id in prefs.pins.value) map[id] = runCatching { parse(f.readText()) }.getOrDefault(emptyList())
        }
        state.value = state.value.copy(conjunctions = map, notes = loadNotes(), updatedMs = prefs.getLong("soc_updated"))
    }

    /** Refresh SOCRATES results for every pinned object (at most every 4 h unless forced). */
    suspend fun refresh(force: Boolean = false): List<Conjunction> = withContext(Dispatchers.IO) {
        val pins = prefs.pins.value
        if (pins.isEmpty()) { state.value = state.value.copy(conjunctions = emptyMap()); return@withContext emptyList() }
        if (!force && System.currentTimeMillis() - prefs.getLong("soc_updated") < 4 * 3600_000L) { loadCached(); return@withContext emptyList() }
        if (System.currentTimeMillis() < prefs.getLong("celestrak_block_until")) { loadCached(); return@withContext emptyList() }
        state.value = state.value.copy(loading = true, error = null)
        val fresh = ArrayList<Conjunction>()
        var err: String? = null
        val templ = feed.config.value.socratesUrl ?: prefs.getString("soc_url")
        for (id in pins.filter { it < CustomObjects.ID_BASE }.take(40)) {
            val list = try { fetchFor(id, templ) } catch (e: Exception) { err = e.message; null } ?: continue
            File(dir, "soc_$id.csv").writeText(list.second)
            fresh += list.first
        }
        prefs.putLong("soc_updated", System.currentTimeMillis())
        loadCached()
        state.value = state.value.copy(loading = false, error = err)
        fresh
    }

    private suspend fun fetchFor(id: Int, templ: String?): Pair<List<Conjunction>, String>? {
        val tries = if (templ != null) listOf(templ) else candidates
        for (t in tries) {
            val r = Net.get(t.replace("{id}", id.toString()), timeoutMs = 45000)
            if (r.code == 200 && r.body.trimStart().startsWith("NORAD_CAT_ID_1")) {
                prefs.putString("soc_url", t)
                return parse(r.body) to r.body
            }
            if (r.code == 200 && r.body.contains("SOCRATES", true)) {
                val list = parseHtml(r.body)
                prefs.putString("soc_url", t)
                return list to toCsv(list)
            }
            if (r.code == 403 || r.code >= 500) {
                prefs.putLong("celestrak_block_until", System.currentTimeMillis() + 2 * 3600_000L)
                throw HttpException(r.code, "SOCRATES HTTP ${r.code}")
            }
        }
        throw IllegalStateException("SOCRATES query format not available")
    }

    fun parse(text: String): List<Conjunction> = Csv.records(text).mapNotNull { r ->
        runCatching {
            Conjunction(
                r["NORAD_CAT_ID_1"]!!.toInt(), cleanName(r["OBJECT_NAME_1"] ?: ""),
                r["NORAD_CAT_ID_2"]!!.toInt(), cleanName(r["OBJECT_NAME_2"] ?: ""),
                parseTime(r["TCA"]!!), r["TCA_RANGE"]!!.toDouble(), r["TCA_RELATIVE_SPEED"]?.toDoubleOrNull() ?: 0.0,
                r["MAX_PROB"]?.toDoubleOrNull() ?: 0.0, r["DILUTION"]?.toDoubleOrNull() ?: 0.0,
                r["DSE_1"]?.toDoubleOrNull() ?: 0.0, r["DSE_2"]?.toDoubleOrNull() ?: 0.0,
            )
        }.getOrNull()
    }.filter { it.tcaMs > System.currentTimeMillis() - 3600_000L }.sortedBy { it.tcaMs }

    /**
     * SOCRATES Plus search results page: each conjunction is two table rows —
     * [buttons, id1, name1, dse1, TCA (rowspan 2), min range km, rel. speed km/s] then
     * [buttons, id2, name2, dse2, max probability, dilution km].
     */
    fun parseHtml(html: String): List<Conjunction> {
        val rows = Regex("<tr[^>]*>(.*?)</tr>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)).findAll(html).map { m ->
            Regex("<td[^>]*>(.*?)</td>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)).findAll(m.groupValues[1])
                .map { it.groupValues[1].replace(Regex("<[^>]+>"), "").replace("&amp;", "&").trim() }.toList()
        }.toList()
        val out = ArrayList<Conjunction>()
        val tcaRe = Regex("""\d{4}-\d{2}-\d{2} \d{2}:\d{2}:\d{2}""")
        var i = 0
        while (i < rows.size - 1) {
            val a = rows[i]; val b = rows[i + 1]
            if (a.size >= 7 && b.size >= 6 && a[1].toIntOrNull() != null && tcaRe.containsMatchIn(a[4]) && b[1].toIntOrNull() != null) {
                runCatching {
                    out += Conjunction(a[1].toInt(), cleanName(a[2]), b[1].toInt(), cleanName(b[2]), parseTime(a[4]),
                        a[5].toDouble(), a[6].toDoubleOrNull() ?: 0.0, b[4].toDoubleOrNull() ?: 0.0, b[5].toDoubleOrNull() ?: 0.0,
                        a[3].toDoubleOrNull() ?: 0.0, b[3].toDoubleOrNull() ?: 0.0)
                }
                i += 2
            } else i++
        }
        return out.filter { it.tcaMs > System.currentTimeMillis() - 3600_000L }.sortedBy { it.tcaMs }
    }

    private fun toCsv(l: List<Conjunction>): String = buildString {
        append("NORAD_CAT_ID_1,OBJECT_NAME_1,DSE_1,NORAD_CAT_ID_2,OBJECT_NAME_2,DSE_2,TCA,TCA_RANGE,TCA_RELATIVE_SPEED,MAX_PROB,DILUTION\n")
        val f = java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss.SSS").withZone(ZoneOffset.UTC)
        l.forEach { c ->
            append("${c.id1},\"${c.name1.replace("\"", "")}\",${c.dse1},${c.id2},\"${c.name2.replace("\"", "")}\",${c.dse2},")
            append("${f.format(java.time.Instant.ofEpochMilli(c.tcaMs))},${c.rangeKm},${c.relSpeedKmS},${c.maxProb},${c.dilutionKm}\n")
        }
    }

    private fun cleanName(s: String) = s.replace(Regex("\\s*\\[.*?]\\s*$"), "").trim()

    private fun parseTime(s: String): Long {
        val t = s.trim().replace(' ', 'T').removeSuffix("Z")
        return LocalDateTime.parse(if (t.length == 19 || t.contains('.')) t else "${t}:00").toInstant(ZoneOffset.UTC).toEpochMilli()
    }

    // ---------- orbit-change & decay notes ----------
    /** Compares pinned objects' new elements with the last ones seen; returns new notes. */
    fun checkOrbitChanges(catalog: CatalogRepo): List<WatchNote> {
        val notes = ArrayList<WatchNote>()
        val now = System.currentTimeMillis()
        for (id in prefs.pins.value) {
            val e = catalog.get(id) ?: continue
            val n = e.el.meanMotionRevPerDay
            val a = (398600.4418 * (1440.0 / n * 60 / (2 * PI)).pow(2)).pow(1.0 / 3.0)
            val prev = prefs.getString("orb_$id")?.split(',')?.mapNotNull { it.toDoubleOrNull() }
            prefs.putString("orb_$id", "$a,${e.el.inclinationDeg},${e.el.epochJd}")
            if (prev != null && prev.size == 3 && e.el.epochJd > prev[2]) {
                val days = (e.el.epochJd - prev[2]).coerceAtLeast(0.01)
                val da = a - prev[0]
                val di = abs(e.el.inclinationDeg - prev[1])
                if (da > 0.5 || di > 0.02 || da / days < -3.0) {
                    val txt = buildString {
                        if (abs(da) > 0.3) append(String.format(java.util.Locale.US, "orbit %s by %.1f km", if (da > 0) "raised" else "lowered", abs(da)))
                        if (di > 0.02) { if (isNotEmpty()) append(", "); append(String.format(java.util.Locale.US, "inclination changed %.3f°", di)) }
                    }
                    notes += WatchNote(id, e.name, "maneuver", txt.ifBlank { "orbit changed" }, now)
                }
            }
            if (e.perigeeKm < 180) notes += WatchNote(id, e.name, "decay",
                String.format(java.util.Locale.US, "perigee only %.0f km — re-entry likely soon", e.perigeeKm), now)
        }
        if (notes.isNotEmpty()) saveNotes((notes + loadNotes()).distinctBy { it.id.toString() + it.kind + it.text }.take(60))
        state.value = state.value.copy(notes = loadNotes())
        return notes
    }

    private fun loadNotes(): List<WatchNote> = runCatching {
        val a = JSONArray(prefs.getString("watch_notes") ?: "[]")
        (0 until a.length()).map { val o = a.getJSONObject(it); WatchNote(o.getInt("id"), o.getString("n"), o.getString("k"), o.getString("t"), o.getLong("at")) }
    }.getOrDefault(emptyList())

    private fun saveNotes(l: List<WatchNote>) {
        val a = JSONArray()
        l.forEach { a.put(JSONObject().put("id", it.id).put("n", it.name).put("k", it.kind).put("t", it.text).put("at", it.timeMs)) }
        prefs.putString("watch_notes", a.toString())
    }

    fun clearNotes() { prefs.putString("watch_notes", "[]"); state.value = state.value.copy(notes = emptyList()) }
}
