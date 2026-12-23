package com.dhruvaxtechnologies.xcosmo.data

import com.dhruvaxtechnologies.xcosmo.Diagnostics

import android.content.Context
import android.util.Log
import com.dhruvaxtechnologies.xcosmo.orbit.Astro
import com.dhruvaxtechnologies.xcosmo.orbit.ObjectKind
import com.dhruvaxtechnologies.xcosmo.orbit.OrbitClass
import com.dhruvaxtechnologies.xcosmo.orbit.OrbitalElements
import com.dhruvaxtechnologies.xcosmo.orbit.Sgp4
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import kotlin.math.PI
import kotlin.math.pow

/** One catalogued object with its latest element set. */
class CatalogEntry(
    val el: OrbitalElements,
    val epochIso: String,
    val kind: ObjectKind,
    val cls: OrbitClass,
    val groups: MutableSet<String>,
    val periodMin: Double,
    val perigeeKm: Double,
    val apogeeKm: Double,
) {
    val id: Int get() = el.noradId
    val name: String get() = el.name
    fun sgp4(): Sgp4 = Sgp4(el)
    val epochAgeDays: Double get() = Astro.jdFromMillis(System.currentTimeMillis()) - el.epochJd
}

/** SATCAT record (owner, launch, type …) fetched on demand for the profile screen. */
data class SatcatInfo(
    val objectType: String, val owner: String, val launchDate: String, val launchSite: String,
    val decayDate: String, val opsStatus: String, val rcs: String, val orbitType: String,
)

data class CatalogStatus(
    val loading: Boolean = false,
    val message: String = "",
    val updatedAtMs: Long = 0L,
    val count: Int = 0,
    val error: String? = null,
    val fromSpaceTrack: Boolean = false,
)

/**
 * Downloads, stores and indexes orbital elements. Primary source: CelesTrak GP data (CSV/OMM —
 * supports 9-digit catalogue numbers). Optional: the user's own Space-Track account for the full
 * catalogue incl. all debris and rocket bodies.
 */
/** Objects people usually mean when they type a short name (ISS, CSS, Hubble …). */
private val FAMOUS = setOf(25544, 48274, 20580, 43013, 33591, 28654, 25338, 39084, 49260, 37849, 44804, 43226, 41765, 40069, 57320, 27424, 25994, 43205)

class CatalogRepo(private val ctx: Context, private val prefs: Prefs) {
    companion object {
        private const val TAG = "Catalog"
        const val CELESTRAK = "https://celestrak.org/NORAD/elements/gp.php"
        /** Group id → shown name. Debris groups add tracked fragments of the big break-ups. */
        val GROUPS = linkedMapOf(
            "active" to "Active satellites",
            "stations" to "Space stations",
            "visual" to "Brightest",
            "last-30-days" to "Launched in the last 30 days",
            "cosmos-1408-debris" to "COSMOS 1408 ASAT debris",
            "fengyun-1c-debris" to "Fengyun-1C ASAT debris",
            "iridium-33-debris" to "Iridium 33 collision debris",
            "cosmos-2251-debris" to "Cosmos 2251 collision debris",
        )
        private const val REFRESH_MS = 2 * 3600_000L        // CelesTrak updates every 2 h
        private const val BLOCK_MS = 2 * 3600_000L          // back off after any non-200 (CelesTrak policy)

        private val ISRO_PREFIXES = listOf("CARTOSAT", "RISAT", "OCEANSAT", "RESOURCESAT", "GSAT", "INSAT", "IRNSS", "NVS-",
            "EOS-", "ASTROSAT", "SCATSAT", "MICROSAT", "KALPANA", "HYSIS", "EMISAT", "ADITYA", "XPOSAT", "SARAL",
            "MEGHA-TROPIQUES", "NISAR", "CMS-0", "SPADEX", "IMS-", "INS-", "AZAADISAT", "TDS", "IRS-", "GISAT", "PSLV", "GSLV", "LVM3", "POEM")

        /** Topic tags from the name (used for quick filters and search chips). */
        fun tagsFor(name: String): Set<String> {
            val n = name.uppercase()
            val t = HashSet<String>()
            if (ISRO_PREFIXES.any { n.startsWith(it) }) t += "isro"
            if (n.startsWith("STARLINK")) t += "starlink"
            if (n.startsWith("ONEWEB")) t += "oneweb"
            if (n.startsWith("KUIPER")) t += "kuiper"
            if (n.startsWith("QIANFAN") || n.startsWith("G60")) t += "qianfan"
            if (n.startsWith("GPS ") || n.startsWith("NAVSTAR") || n.startsWith("GALILEO") || n.startsWith("BEIDOU") ||
                n.startsWith("GLONASS") || n.startsWith("COSMOS 2") && n.contains("GLONASS") || n.startsWith("IRNSS") ||
                n.startsWith("NVS-") || n.startsWith("QZS")) t += "gnss"
            if (n.startsWith("NOAA") || n.startsWith("METEOR") || n.startsWith("GOES") || n.startsWith("HIMAWARI") ||
                n.startsWith("METOP") || n.startsWith("FENGYUN") || n.startsWith("INSAT-3D") || n.startsWith("METEOSAT")) t += "weather"
            if (n.startsWith("ISS") || n.startsWith("CSS") || n.contains("TIANHE") || n.contains("TIANGONG")) t += "stations"
            if (n.contains("HST") || n.contains("HUBBLE") || n.startsWith("JWST")) t += "science"
            return t
        }
    }

    val status = MutableStateFlow(CatalogStatus())
    /** Bumped every time the in-memory catalogue changes. */
    val version = MutableStateFlow(0)

    @Volatile private var byId: Map<Int, CatalogEntry> = emptyMap()
    @Volatile private var sortedNames: List<CatalogEntry> = emptyList()
    private val mutex = Mutex()
    private val dir = File(ctx.filesDir, "catalog").apply { mkdirs() }
    val globeFile = File(ctx.filesDir, "globe/globe.json").apply { parentFile?.mkdirs() }
    private val satcatCache = HashMap<Int, SatcatInfo>()

    fun all(): Collection<CatalogEntry> = byId.values
    fun get(id: Int): CatalogEntry? = byId[id]
    val size: Int get() = byId.size

    /** Load what is on disk (instant, offline). */
    suspend fun loadFromDisk() = withContext(Dispatchers.Default) {
        mutex.withLock {
            val map = HashMap<Int, CatalogEntry>(32000)
            val st = File(dir, "spacetrack.csv")
            if (st.exists() && prefs.spaceTrackUser.value.isNotBlank()) parseInto(map, st.readText(), "spacetrack")
            for (g in GROUPS.keys) {
                val f = File(dir, "$g.csv")
                if (f.exists()) parseInto(map, f.readText(), g)
            }
            addCustom(map)
            publish(map, prefs.getLong("cat_updated"))
        }
    }

    private fun publish(map: Map<Int, CatalogEntry>, updated: Long) {
        byId = map
        sortedNames = map.values.sortedWith { a, b -> naturalCompare(a.name, b.name) }
        status.value = status.value.copy(count = map.size, updatedAtMs = updated,
            fromSpaceTrack = map.values.any { "spacetrack" in it.groups })
        writeGlobeFile()
        version.value = version.value + 1
    }

    fun needsRefresh(): Boolean = System.currentTimeMillis() - prefs.getLong("cat_updated") > REFRESH_MS || byId.isEmpty()

    /**
     * Downloads all groups that are older than 2 h. Stops immediately on any non-200 answer and
     * waits 2 h before trying CelesTrak again, as CelesTrak's usage policy asks.
     */
    suspend fun refresh(force: Boolean = false): Boolean = withContext(Dispatchers.IO) {
        if (!Net.isOnline(ctx)) { status.value = status.value.copy(error = "offline"); return@withContext false }
        // CelesTrak asked us to wait (an error earlier)? Then take the groups from XCosmo's own mirror
        // (refreshed from CelesTrak every 3 h on GitHub Pages) instead of showing nothing.
        var useMirror = System.currentTimeMillis() < prefs.getLong("celestrak_block_until")
        status.value = status.value.copy(loading = true, error = null)
        var anyNew = false
        var failure: String? = null
        var mirrorUsed = 0
        val wanted = GROUPS.keys.filter { g -> prefs.includeDebris.value || !g.endsWith("-debris") }
        for (g in wanted) {
            val f = File(dir, "$g.csv")
            val age = System.currentTimeMillis() - prefs.getLong("cat_t_$g")
            if (!force && f.exists() && age < REFRESH_MS) continue
            status.value = status.value.copy(message = GROUPS[g] ?: g)
            var body: String? = null
            if (!useMirror) {
                try {
                    val r = Net.get("$CELESTRAK?GROUP=$g&FORMAT=csv", timeoutMs = 60000)
                    if (r.code == 200 && r.body.startsWith("OBJECT_NAME")) body = r.body
                    else if (r.code == 200) { prefs.putLong("cat_t_$g", System.currentTimeMillis()); continue } // "No GP data found"
                    else {
                        // any error: respect CelesTrak's policy (no retry for 2 h) and switch to the mirror
                        Diagnostics.log("celestrak $g: HTTP ${r.code}")
                        prefs.putLong("celestrak_block_until", System.currentTimeMillis() + BLOCK_MS)
                        useMirror = true
                    }
                } catch (e: Exception) {
                    Log.w(TAG, "group $g failed", e)
                    Diagnostics.log("celestrak $g: $e")
                    useMirror = true
                }
            }
            if (body == null && useMirror) {
                body = mirror("gp/$g.csv")?.takeIf { it.startsWith("OBJECT_NAME") }
                if (body != null) mirrorUsed++
            }
            if (body == null) {
                // keep whatever is on disk; tell the user only if there is nothing at all
                if (!f.exists()) failure = "CelesTrak and the XCosmo mirror are not reachable right now"
                continue
            }
            f.writeText(body)
            prefs.putLong("cat_t_$g", System.currentTimeMillis())
            anyNew = true
        }
        if (mirrorUsed > 0) Diagnostics.log("catalog: $mirrorUsed groups from mirror")
        // for System health: where the last downloaded groups came from, and the last attempt
        if (anyNew) prefs.putString("cat_source", if (mirrorUsed > 0) "mirror" else "celestrak")
        prefs.putLong("cat_last_try", System.currentTimeMillis())
        prefs.putString("cat_last_error", failure)
        // Optional: full catalogue from the user's own Space-Track account (max every 8 h).
        if (failure == null && prefs.spaceTrackUser.value.isNotBlank() && prefs.spaceTrackPass.value.isNotBlank()) {
            val age = System.currentTimeMillis() - prefs.getLong("cat_t_spacetrack")
            if (force && age > 3600_000L || age > 8 * 3600_000L) {
                status.value = status.value.copy(message = "Space-Track full catalogue")
                runCatching { fetchSpaceTrack() }.onSuccess { if (it) anyNew = true }
                    .onFailure { failure = "Space-Track: ${it.message}" }
            }
        }
        if (anyNew) {
            prefs.putLong("cat_updated", System.currentTimeMillis())
            loadFromDisk()
        }
        status.value = status.value.copy(loading = false, message = "", error = failure)
        anyNew
    }

    private suspend fun fetchSpaceTrack(): Boolean {
        val (login, cookies) = Net.postForm("https://www.space-track.org/ajaxauth/login",
            mapOf("identity" to prefs.spaceTrackUser.value, "password" to prefs.spaceTrackPass.value))
        if (login.code != 200 || login.body.contains("Failed", true)) throw IllegalStateException("sign-in failed")
        val cookie = cookies.joinToString("; ") { it.substringBefore(';') }
        val q = "https://www.space-track.org/basicspacedata/query/class/gp/decay_date/null-val/epoch/%3Enow-30/orderby/norad_cat_id/format/csv"
        val r = Net.get(q, mapOf("Cookie" to cookie), timeoutMs = 120000)
        if (r.code != 200 || !r.body.contains("NORAD_CAT_ID")) throw IllegalStateException("HTTP ${r.code}")
        File(dir, "spacetrack.csv").writeText(r.body)
        prefs.putLong("cat_t_spacetrack", System.currentTimeMillis())
        return true
    }

    private fun parseInto(map: HashMap<Int, CatalogEntry>, text: String, group: String) {
        val recs = try { Csv.records(text) } catch (e: Exception) { return }
        for (r in recs) {
            val id = r["NORAD_CAT_ID"]?.toIntOrNull() ?: continue
            val existing = map[id]
            if (existing != null) {
                existing.groups += group
                // keep the newest element set
                val ep = r["EPOCH"] ?: continue
                if (Astro.jdFromIso(ep) <= existing.el.epochJd) continue
            }
            val entry = runCatching { toEntry(r, group) }.getOrNull() ?: continue
            if (existing != null) entry.groups += existing.groups
            map[id] = entry
        }
    }

    private fun toEntry(r: Map<String, String>, group: String): CatalogEntry? {
        val name = (r["OBJECT_NAME"] ?: "").ifBlank { return null }
        if (!prefs.includeStarlink.value && name.startsWith("STARLINK")) return null
        val epochIso = r["EPOCH"] ?: return null
        val n = r["MEAN_MOTION"]?.toDoubleOrNull() ?: return null
        if (n <= 0.0) return null
        val el = OrbitalElements(
            noradId = r["NORAD_CAT_ID"]!!.toInt(),
            name = name,
            objectId = r["OBJECT_ID"] ?: "",
            epochJd = Astro.jdFromIso(epochIso),
            meanMotionRevPerDay = n,
            eccentricity = r["ECCENTRICITY"]?.toDoubleOrNull() ?: 0.0,
            inclinationDeg = r["INCLINATION"]?.toDoubleOrNull() ?: 0.0,
            raanDeg = r["RA_OF_ASC_NODE"]?.toDoubleOrNull() ?: 0.0,
            argPerigeeDeg = r["ARG_OF_PERICENTER"]?.toDoubleOrNull() ?: 0.0,
            meanAnomalyDeg = r["MEAN_ANOMALY"]?.toDoubleOrNull() ?: 0.0,
            bstar = r["BSTAR"]?.toDoubleOrNull() ?: 0.0,
            meanMotionDot = r["MEAN_MOTION_DOT"]?.toDoubleOrNull() ?: 0.0,
            meanMotionDdot = r["MEAN_MOTION_DDOT"]?.toDoubleOrNull() ?: 0.0,
        )
        // Space-Track adds OBJECT_TYPE; CelesTrak groups do not (name rules instead).
        val kind = when (r["OBJECT_TYPE"]?.uppercase()) {
            "DEBRIS" -> ObjectKind.DEBRIS
            "ROCKET BODY" -> ObjectKind.ROCKET_BODY
            "PAYLOAD" -> if (Astro.kindFromName(name) == ObjectKind.STATION) ObjectKind.STATION else ObjectKind.PAYLOAD
            else -> if (group.endsWith("-debris")) ObjectKind.DEBRIS else Astro.kindFromName(name)
        }
        val groups = HashSet<String>(); groups += group; groups += tagsFor(name)
        return entryFor(el, epochIso, kind, groups)
    }

    /** Builds a catalogue entry (period, perigee/apogee, class) from elements — also used for the user's own objects. */
    fun entryFor(el: OrbitalElements, epochIso: String, kind: ObjectKind, groups: MutableSet<String>): CatalogEntry {
        // periods & altitudes from Kepler (no need to initialise SGP4 for 30 000 objects)
        val n = el.meanMotionRevPerDay
        val periodMin = 1440.0 / n
        val mu = 398600.4418
        val a = (mu * (periodMin * 60 / (2 * PI)).pow(2)).pow(1.0 / 3.0)
        val e = el.eccentricity
        val per = a * (1 - e) - 6378.137
        val apo = a * (1 + e) - 6378.137
        val cls = when {
            e > 0.25 -> OrbitClass.HEO
            periodMin < 128.0 -> OrbitClass.LEO
            periodMin > 1300.0 && periodMin < 1580.0 -> OrbitClass.GEO
            periodMin >= 1580.0 -> OrbitClass.HEO
            else -> OrbitClass.MEO
        }
        return CatalogEntry(el, epochIso, kind, cls, groups, periodMin, per, apo)
    }

    private fun addCustom(map: HashMap<Int, CatalogEntry>) {
        map.keys.removeAll { it >= CustomObjects.ID_BASE }
        for (c in CustomObjects.objects.value) {
            val iso = com.dhruvaxtechnologies.xcosmo.ui.export.Exporter.utc(Astro.millisFromJd(c.el.epochJd)).replace(' ', 'T')
            map[c.id] = runCatching { entryFor(c.el, iso, ObjectKind.PAYLOAD, hashSetOf("custom")) }.getOrNull() ?: continue
        }
    }

    /** Re-merges the user's objects after they changed (no re-download, no re-parse). */
    suspend fun reloadCustom() = withContext(Dispatchers.Default) {
        mutex.withLock {
            val map = HashMap(byId)
            addCustom(map)
            publish(map, prefs.getLong("cat_updated"))
        }
    }

    // ---------- globe export ----------
    private fun writeGlobeFile() {
        runCatching {
            val arr = StringBuilder(byId.size * 160)
            arr.append('[')
            var first = true
            for (e in byId.values) {
                if (!first) arr.append(',')
                first = false
                arr.append(globeRow(e))
            }
            arr.append(']')
            val tmp = File(globeFile.parentFile, "globe.tmp")
            tmp.writeText(arr.toString())
            tmp.renameTo(globeFile)
        }.onFailure { Log.w(TAG, "globe export failed", it) }
    }

    /** One object as the JSON row the 3-D globe understands. */
    fun globeRow(e: CatalogEntry): String {
        val el = e.el
        val k = when (e.kind) { ObjectKind.DEBRIS -> "D"; ObjectKind.ROCKET_BODY -> "R"; ObjectKind.STATION -> "S"; else -> "P" }
        return StringBuilder(200).append('[').append(el.noradId).append(',').append(JSONObject.quote(el.name)).append(',')
            .append(JSONObject.quote(el.objectId)).append(',').append(JSONObject.quote(e.epochIso)).append(',')
            .append(el.meanMotionRevPerDay).append(',').append(el.eccentricity).append(',')
            .append(el.inclinationDeg).append(',').append(el.raanDeg).append(',').append(el.argPerigeeDeg).append(',')
            .append(el.meanAnomalyDeg).append(',').append(el.bstar).append(',').append(el.meanMotionDot).append(',')
            .append(el.meanMotionDdot).append(",\"").append(k).append("\",")
            .append(JSONObject.quote(e.groups.joinToString(" "))).append(']').toString()
    }

    // ---------- search ----------
    /**
     * Type-ahead search by name (any part, e.g. "starlink 3"), NORAD number or international
     * designator (e.g. 2019-089). Names that start with the query come first, in natural number
     * order (STARLINK-2 before STARLINK-10).
     */
    fun search(query: String, limit: Int = 60, tag: String? = null): List<CatalogEntry> {
        val q = query.trim().uppercase().replace(Regex("\\s+"), " ")
        val src = sortedNames
        if (q.isEmpty()) return if (tag != null) src.filter { tag in it.groups }.take(limit) else emptyList()
        q.toIntOrNull()?.let { num -> byId[num]?.let { hit -> return listOf(hit) + src.filter { it.name.contains(q) }.take(limit - 1) } }
        val compact = q.replace(" ", "").replace("-", "")
        val starts = ArrayList<CatalogEntry>()
        val contains = ArrayList<CatalogEntry>()
        for (e in src) {
            if (tag != null && tag !in e.groups) continue
            val n = e.name
            val nc = n.replace(" ", "").replace("-", "")
            when {
                n.startsWith(q) || nc.startsWith(compact) -> starts += e
                n.contains(q) || nc.contains(compact) || e.el.objectId.startsWith(q) -> contains += e
            }
            if (starts.size >= limit * 6) break
        }
        // rank: well-known/pinned objects first (ISS (ZARYA) before its modules), then natural number order
        val pins = prefs.pins.value
        fun score(e: CatalogEntry): Int {
            var sc = 0
            if (e.name == q) sc -= 100
            if (e.id in pins) sc -= 40
            if (e.id in FAMOUS) sc -= 30
            if (e.kind == ObjectKind.PAYLOAD || e.kind == ObjectKind.STATION) sc -= 5
            if ("visual" in e.groups) sc -= 3
            if (e.kind == ObjectKind.DEBRIS) sc += 10
            return sc
        }
        val ranked = starts.sortedWith(compareBy<CatalogEntry> { score(it) }.then { a, b -> naturalCompare(a.name, b.name) })
        return (ranked + contains.sortedWith { a, b -> naturalCompare(a.name, b.name) }).take(limit)
    }


    /** Series suggestions, e.g. "STARLINK" → count of members. */
    fun seriesSuggestions(query: String, limit: Int = 6): List<Pair<String, Int>> {
        val q = query.trim().uppercase()
        if (q.length < 2) return emptyList()
        val counts = HashMap<String, Int>()
        for (e in sortedNames) {
            val base = e.name.split(' ', '-').firstOrNull() ?: continue
            if (base.startsWith(q) && base.length >= 3) counts[base] = (counts[base] ?: 0) + 1
        }
        return counts.entries.filter { it.value > 1 }.sortedByDescending { it.value }.take(limit).map { it.key to it.value }
    }

    // ---------- SATCAT on demand ----------
    suspend fun satcat(id: Int): SatcatInfo? = withContext(Dispatchers.IO) {
        satcatCache[id]?.let { return@withContext it }
        val key = "satcat_$id"
        prefs.getString(key)?.let { s -> parseSatcat(s)?.let { satcatCache[id] = it; return@withContext it } }
        if (System.currentTimeMillis() >= prefs.getLong("celestrak_block_until")) {
            val direct = runCatching {
                val r = Net.get("https://celestrak.org/satcat/records.php?CATNR=$id&FORMAT=JSON", timeoutMs = 20000)
                if (r.code == 200) parseSatcat(r.body)?.also { prefs.putString(key, r.body) }
                else { if (r.code != 404) prefs.putLong("celestrak_block_until", System.currentTimeMillis() + BLOCK_MS); null }
            }.getOrNull()
            if (direct != null) { satcatCache[id] = direct; return@withContext direct }
        }
        // fallback: slim SATCAT table from the XCosmo mirror (one download, kept 3 days)
        mirrorSatcat()[id]?.also { satcatCache[id] = it }
    }

    @Volatile private var satcatTable: Map<Int, SatcatInfo>? = null
    private val satcatLock = Mutex()

    private suspend fun mirrorSatcat(): Map<Int, SatcatInfo> = satcatLock.withLock {
        satcatTable?.let { return it }
        val f = File(dir, "satcat-min.csv")
        if (!f.exists() || System.currentTimeMillis() - f.lastModified() > 3 * 86400000L) {
            mirror("satcat-min.csv")?.takeIf { it.startsWith("NORAD_CAT_ID") }?.let { f.writeText(it) }
        }
        if (!f.exists()) return emptyMap()
        val m = HashMap<Int, SatcatInfo>()
        runCatching {
            for (r in Csv.records(f.readText())) {
                val id = r["NORAD_CAT_ID"]?.toIntOrNull() ?: continue
                m[id] = SatcatInfo(r["OBJECT_TYPE"] ?: "", r["OWNER"] ?: "", r["LAUNCH_DATE"] ?: "", r["LAUNCH_SITE"] ?: "",
                    r["DECAY_DATE"] ?: "", r["OPS_STATUS_CODE"] ?: "", r["RCS"] ?: "", r["ORBIT_TYPE"] ?: "")
            }
        }
        satcatTable = m
        return m
    }

    /** A file from XCosmo's GitHub Pages mirror (null if unavailable). */
    private suspend fun mirror(path: String): String? {
        val base = com.dhruvaxtechnologies.xcosmo.BuildConfig.FEED_BASE_URL
        if (base.isBlank()) return null
        return runCatching {
            val r = Net.get(base + path, timeoutMs = 60000, maxBytes = 40 * 1024 * 1024)
            if (r.code == 200) r.body else { Diagnostics.log("mirror $path: HTTP ${r.code}"); null }
        }.getOrNull()
    }

    private fun parseSatcat(s: String): SatcatInfo? = runCatching {
        val a = JSONArray(s)
        if (a.length() == 0) return null
        val o = a.getJSONObject(0)
        SatcatInfo(o.optString("OBJECT_TYPE"), o.optString("OWNER"), o.optString("LAUNCH_DATE"),
            o.optString("LAUNCH_SITE"), o.optString("DECAY_DATE").takeIf { it != "null" } ?: "",
            o.optString("OPS_STATUS_CODE"), o.optString("RCS").takeIf { it != "null" } ?: "", o.optString("ORBIT_TYPE"))
    }.getOrNull()

    private fun naturalCompare(a: String, b: String): Int {
        var i = 0; var j = 0
        while (i < a.length && j < b.length) {
            val ca = a[i]; val cb = b[j]
            if (ca.isDigit() && cb.isDigit()) {
                var ie = i; while (ie < a.length && a[ie].isDigit()) ie++
                var je = j; while (je < b.length && b[je].isDigit()) je++
                val na = a.substring(i, ie).trimStart('0'); val nb = b.substring(j, je).trimStart('0')
                if (na.length != nb.length) return na.length - nb.length
                val c = na.compareTo(nb); if (c != 0) return c
                i = ie; j = je
            } else {
                if (ca != cb) return ca - cb
                i++; j++
            }
        }
        return (a.length - i) - (b.length - j)
    }
}
