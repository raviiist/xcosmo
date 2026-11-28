package com.dhruvaxtechnologies.xcosmo.data

import android.content.Context
import com.dhruvaxtechnologies.xcosmo.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.Instant

data class Launch(
    val id: String,
    val name: String,
    val netMs: Long,
    val windowStartMs: Long,
    val windowEndMs: Long,
    val status: String,           // Go, TBD, TBC, Success, Failure, In Flight, Hold …
    val statusAbbrev: String,
    val provider: String,
    val rocket: String,
    val mission: String,
    val missionDesc: String,
    val missionType: String,
    val orbit: String,
    val pad: String,
    val location: String,
    val countryCode: String,
    val padLat: Double?,
    val padLon: Double?,
    val imageUrl: String?,
    val webcastLive: Boolean,
    val probability: Int?,
    val netPrecision: String,
    val pageUrl: String,
) {
    val isIndian: Boolean get() = countryCode.equals("IND", true) || provider.contains("ISRO", true) ||
        provider.contains("Indian Space", true) || location.contains("Sriharikota", true) || provider.contains("Skyroot", true) ||
        provider.contains("Agnikul", true)
}

data class LaunchState(
    val upcoming: List<Launch> = emptyList(),
    val previous: List<Launch> = emptyList(),
    val yearCount: Int? = null,
    val updatedMs: Long = 0,
    val loading: Boolean = false,
    val error: String? = null,
    val fromMirror: Boolean = false,
)

/**
 * Launch schedule from The Space Devs' Launch Library 2 (free tier: 15 requests / hour per device).
 * Cached for an hour; if the API is busy we fall back to the copy our nightly job mirrors.
 */
class LaunchRepo(private val ctx: Context) {
    private val base = "https://ll.thespacedevs.com/2.3.0"
    val state = MutableStateFlow(LaunchState())
    private val dir = File(ctx.filesDir, "launches").apply { mkdirs() }

    suspend fun load(force: Boolean = false) = withContext(Dispatchers.IO) {
        val up = File(dir, "upcoming.json"); val prev = File(dir, "previous.json"); val yr = File(dir, "year.json")
        if (state.value.upcoming.isEmpty() && up.exists()) publishFromFiles(up, prev, yr, false)
        val fresh = up.exists() && System.currentTimeMillis() - up.lastModified() < 3600_000L
        if (fresh && !force) return@withContext
        state.value = state.value.copy(loading = true, error = null)
        var mirror = false
        try {
            val r = Net.get("$base/launches/upcoming/?limit=60&mode=normal&hide_recent_previous=true")
            if (r.code == 200) up.writeText(r.body) else throw HttpException(r.code, "Launch Library HTTP ${r.code}")
            val p = Net.get("$base/launches/previous/?limit=40&mode=normal")
            if (p.code == 200) prev.writeText(p.body)
            val year = java.time.LocalDate.now().year
            val y = Net.get("$base/launches/previous/?limit=1&mode=list&net__gte=$year-01-01T00:00:00Z")
            if (y.code == 200) yr.writeText(y.body)
        } catch (e: Exception) {
            // mirror published nightly by our GitHub job
            runCatching {
                val m = Net.get(BuildConfig.FEED_BASE_URL + "launches-upcoming.json")
                if (m.code == 200) { up.writeText(m.body); mirror = true }
                val mp = Net.get(BuildConfig.FEED_BASE_URL + "launches-previous.json")
                if (mp.code == 200) prev.writeText(mp.body)
            }
            if (!mirror) state.value = state.value.copy(error = e.message)
        }
        publishFromFiles(up, prev, yr, mirror)
    }

    private fun publishFromFiles(up: File, prev: File, yr: File, mirror: Boolean) {
        val u = runCatching { parse(up.readText()) }.getOrDefault(emptyList())
        val p = runCatching { parse(prev.readText()) }.getOrDefault(emptyList())
        val yc = runCatching { JSONObject(yr.readText()).optInt("count", -1).takeIf { it >= 0 } }.getOrNull()
        state.value = state.value.copy(upcoming = u.sortedBy { it.netMs }, previous = p.sortedByDescending { it.netMs },
            yearCount = yc, updatedMs = up.lastModified(), loading = false, fromMirror = mirror)
    }

    private fun parse(text: String): List<Launch> {
        val root = JSONObject(text)
        val arr = root.optJSONArray("results") ?: JSONArray()
        val out = ArrayList<Launch>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            runCatching { out += toLaunch(o) }
        }
        return out
    }

    private fun ms(s: String?): Long = runCatching { Instant.parse(s).toEpochMilli() }.getOrDefault(0L)

    private fun toLaunch(o: JSONObject): Launch {
        val status = o.optJSONObject("status")
        val lsp = o.optJSONObject("launch_service_provider")
        val rocket = o.optJSONObject("rocket")?.optJSONObject("configuration")
        val mission = o.optJSONObject("mission")
        val orbit = mission?.optJSONObject("orbit")
        val pad = o.optJSONObject("pad")
        val loc = pad?.optJSONObject("location")
        val country = loc?.optJSONObject("country") ?: pad?.optJSONObject("country")
        val img = when (val im = o.opt("image")) {
            is JSONObject -> im.optString("image_url").ifBlank { im.optString("thumbnail_url") }
            is String -> im
            else -> null
        }?.takeIf { it.startsWith("http") }
        fun dbl(x: Any?): Double? = when (x) { is Number -> x.toDouble(); is String -> x.toDoubleOrNull(); else -> null }
        val netPrec = o.optJSONObject("net_precision")?.optString("name") ?: ""
        return Launch(
            id = o.optString("id"),
            name = o.optString("name"),
            netMs = ms(o.optString("net")),
            windowStartMs = ms(o.optString("window_start")),
            windowEndMs = ms(o.optString("window_end")),
            status = status?.optString("name") ?: "",
            statusAbbrev = status?.optString("abbrev") ?: "",
            provider = lsp?.optString("name") ?: "",
            rocket = rocket?.optString("full_name")?.ifBlank { rocket.optString("name") } ?: "",
            mission = mission?.optString("name") ?: "",
            missionDesc = mission?.optString("description") ?: "",
            missionType = mission?.optString("type") ?: "",
            orbit = orbit?.optString("abbrev")?.ifBlank { orbit.optString("name") } ?: "",
            pad = pad?.optString("name") ?: "",
            location = loc?.optString("name") ?: "",
            countryCode = country?.optString("alpha_3_code")?.ifBlank { null } ?: loc?.optString("country_code") ?: pad?.optString("country_code") ?: "",
            padLat = dbl(pad?.opt("latitude")),
            padLon = dbl(pad?.opt("longitude")),
            imageUrl = img,
            webcastLive = o.optBoolean("webcast_live"),
            probability = if (o.isNull("probability")) null else o.optInt("probability"),
            netPrecision = netPrec,
            pageUrl = "https://thespacedevs.com/llapi",
        )
    }
}
