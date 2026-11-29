package com.dhruvaxtechnologies.xcosmo.data

import android.content.Context
import com.dhruvaxtechnologies.xcosmo.orbit.Astro
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.URLEncoder
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

data class CloseApproach(val des: String, val fullName: String, val timeMs: Long, val distAu: Double,
                         val distLd: Double, val distKm: Double, val vRelKmS: Double, val h: Double?, val diameterKm: Double?) {
    /** Rough size from absolute magnitude H (albedo 0.05–0.25) when no measured diameter. */
    val sizeLabel: String get() = when {
        diameterKm != null -> if (diameterKm >= 1) String.format(Locale.US, "%.1f km", diameterKm) else "${(diameterKm * 1000).toInt()} m"
        h != null -> {
            val dMax = 1329.0 / Math.sqrt(0.05) * Math.pow(10.0, -0.2 * h)
            val dMin = 1329.0 / Math.sqrt(0.25) * Math.pow(10.0, -0.2 * h)
            fun f(km: Double) = if (km >= 1) String.format(Locale.US, "%.1f km", km) else "${(km * 1000).toInt()} m"
            "${f(dMin)}–${f(dMax)}"
        }
        else -> "?"
    }
}

data class SentryObject(val des: String, val fullName: String, val impactProb: Double, val palermoCum: Double,
                        val torinoMax: Int, val range: String, val diameterKm: Double?)

data class Fireball(val timeMs: Long, val energyKt: Double?, val lat: Double?, val lon: Double?, val altKm: Double?, val velKmS: Double?)

data class Comet(val name: String, val perihelionMs: Long, val qAu: Double, val ecc: Double, val m1: Double?)

data class SpaceWeather(
    val kpNow: Double?, val kpTime: Long, val kpRecent: List<Pair<Long, Double>>,
    val flares: List<Triple<Long, String, Long>>,   // begin, class, max
)

data class DeepSpaceState(
    val approaches: List<CloseApproach> = emptyList(),
    val sentry: List<SentryObject> = emptyList(),
    val fireballs: List<Fireball> = emptyList(),
    val comets: List<Comet> = emptyList(),
    val weather: SpaceWeather? = null,
    val updatedMs: Long = 0,
    val loading: Boolean = false,
    val errors: List<String> = emptyList(),
)

/** NASA/JPL small-body APIs and NOAA SWPC space weather — all free, no key needed. */
class DeepSpaceRepo(private val ctx: Context) {
    val state = MutableStateFlow(DeepSpaceState())
    private val dir = File(ctx.filesDir, "deep").apply { mkdirs() }

    suspend fun load(force: Boolean = false) = withContext(Dispatchers.IO) {
        if (state.value.approaches.isEmpty()) publish()
        val f = File(dir, "cad.json")
        if (!force && f.exists() && System.currentTimeMillis() - f.lastModified() < 3 * 3600_000L) return@withContext
        state.value = state.value.copy(loading = true)
        val errs: MutableList<String> = java.util.Collections.synchronizedList(ArrayList())
        val from = LocalDate.now(ZoneOffset.UTC).minusDays(7)
        // JPL's SSD APIs allow only one request at a time per client, so call them one after another.
        coroutineScope {
            val noaa = listOf(
                async { fetch("kp.json", "https://services.swpc.noaa.gov/json/planetary_k_index_1m.json", errs) },
                async { fetch("flares.json", "https://services.swpc.noaa.gov/json/goes/primary/xray-flares-7-day.json", errs) },
            )
            fetch("cad.json", "https://ssd-api.jpl.nasa.gov/cad.api?dist-max=0.05&date-min=$from&date-max=%2B60&sort=date&fullname=true&diameter=true", errs)
            fetch("sentry.json", "https://ssd-api.jpl.nasa.gov/sentry.api", errs)
            fetch("fireball.json", "https://ssd-api.jpl.nasa.gov/fireball.api?limit=25", errs)
            val cdata = URLEncoder.encode("{\"AND\":[\"q|LT|1.6\"]}", "UTF-8")
            fetch("comets.json", "https://ssd-api.jpl.nasa.gov/sbdb_query.api?fields=full_name,q,e,tp,M1&sb-kind=c&sb-cdata=$cdata", errs)
            noaa.forEach { it.await() }
        }
        publish()
        state.value = state.value.copy(loading = false, errors = errs)
    }

    private suspend fun fetch(file: String, url: String, errs: MutableList<String>) {
        try {
            val r = Net.get(url, timeoutMs = 45000)
            if (r.code == 200 && r.body.isNotBlank()) { File(dir, file).writeText(r.body); return }
        } catch (_: Exception) { }
        // Fallback: the copy our nightly job saves (JPL's certificate chain is rejected by some Android versions).
        if (url.contains("jpl.nasa.gov") && com.dhruvaxtechnologies.xcosmo.BuildConfig.FEED_BASE_URL.isNotBlank()) {
            try {
                val m = Net.get(com.dhruvaxtechnologies.xcosmo.BuildConfig.FEED_BASE_URL + "deep-" + file.removeSuffix(".json").let { if (it == "comets") "comets" else it } + ".json")
                if (m.code == 200 && m.body.isNotBlank()) { File(dir, file).writeText(m.body); return }
            } catch (_: Exception) { }
        }
        errs += file.removeSuffix(".json")
    }

    private fun read(file: String): String? = File(dir, file).takeIf { it.exists() }?.readText()

    private fun publish() {
        val now = System.currentTimeMillis()
        val approaches = runCatching { parseCad(read("cad.json")!!) }.getOrDefault(emptyList())
        val sentry = runCatching { parseSentry(read("sentry.json")!!) }.getOrDefault(emptyList())
        val fire = runCatching { parseFireballs(read("fireball.json")!!) }.getOrDefault(emptyList())
        val comets = runCatching { parseComets(read("comets.json")!!, now) }.getOrDefault(emptyList())
        val weather = runCatching { parseWeather(read("kp.json"), read("flares.json")) }.getOrNull()
        state.value = state.value.copy(approaches = approaches, sentry = sentry, fireballs = fire, comets = comets,
            weather = weather, updatedMs = File(dir, "cad.json").lastModified())
    }

    private fun table(text: String): Pair<List<String>, JSONArray> {
        val o = JSONObject(text)
        val f = o.optJSONArray("fields") ?: JSONArray()
        return (0 until f.length()).map { f.getString(it) } to (o.optJSONArray("data") ?: JSONArray())
    }

    private val cdFmt = DateTimeFormatter.ofPattern("yyyy-MMM-dd HH:mm", Locale.US)

    private fun parseCad(text: String): List<CloseApproach> {
        val (f, d) = table(text)
        fun ix(n: String) = f.indexOf(n)
        val out = ArrayList<CloseApproach>()
        for (i in 0 until d.length()) {
            val r = d.getJSONArray(i)
            fun s(n: String) = ix(n).takeIf { it >= 0 }?.let { r.optString(it) }?.takeIf { it != "null" }
            val cd = s("cd") ?: continue
            val t = runCatching { LocalDateTime.parse(cd, cdFmt).toInstant(ZoneOffset.UTC).toEpochMilli() }.getOrDefault(0L)
            val dist = s("dist")?.toDoubleOrNull() ?: continue
            out += CloseApproach(s("des") ?: "", (s("fullname") ?: s("des") ?: "").trim(), t, dist, dist * 389.17,
                dist * Astro.AU_KM, s("v_rel")?.toDoubleOrNull() ?: 0.0, s("h")?.toDoubleOrNull(), s("diameter")?.toDoubleOrNull())
        }
        return out
    }

    private fun parseSentry(text: String): List<SentryObject> {
        val a = JSONObject(text).optJSONArray("data") ?: return emptyList()
        val out = ArrayList<SentryObject>()
        for (i in 0 until a.length()) {
            val o = a.getJSONObject(i)
            out += SentryObject(o.optString("des"), o.optString("fullname").trim(), o.optString("ip").toDoubleOrNull() ?: 0.0,
                o.optString("ps_cum").toDoubleOrNull() ?: -99.0, o.optString("ts_max").toIntOrNull() ?: 0,
                o.optString("range"), o.optString("diameter").toDoubleOrNull())
        }
        return out.sortedByDescending { it.palermoCum }.take(15)
    }

    private fun parseFireballs(text: String): List<Fireball> {
        val (f, d) = table(text)
        val out = ArrayList<Fireball>()
        for (i in 0 until d.length()) {
            val r = d.getJSONArray(i)
            fun s(n: String) = f.indexOf(n).takeIf { it >= 0 }?.let { r.optString(it) }?.takeIf { it != "null" && it.isNotBlank() }
            val t = runCatching { LocalDateTime.parse(s("date")!!.replace(' ', 'T')).toInstant(ZoneOffset.UTC).toEpochMilli() }.getOrDefault(0L)
            val lat = s("lat")?.toDoubleOrNull()?.let { if (s("lat-dir") == "S") -it else it }
            val lon = s("lon")?.toDoubleOrNull()?.let { if (s("lon-dir") == "W") -it else it }
            out += Fireball(t, s("impact-e")?.toDoubleOrNull(), lat, lon, s("alt")?.toDoubleOrNull(), s("vel")?.toDoubleOrNull())
        }
        return out
    }

    private fun parseComets(text: String, now: Long): List<Comet> {
        val (f, d) = table(text)
        val out = ArrayList<Comet>()
        for (i in 0 until d.length()) {
            val r = d.getJSONArray(i)
            fun s(n: String) = f.indexOf(n).takeIf { it >= 0 }?.let { r.optString(it) }?.takeIf { it != "null" && it.isNotBlank() }
            val tpJd = s("tp")?.toDoubleOrNull() ?: continue
            val tp = Astro.millisFromJd(tpJd)
            if (tp < now - 60L * 86400_000 || tp > now + 240L * 86400_000) continue
            out += Comet((s("full_name") ?: "").trim(), tp, s("q")?.toDoubleOrNull() ?: 0.0, s("e")?.toDoubleOrNull() ?: 0.0,
                s("M1")?.toDoubleOrNull())
        }
        // brightest (smallest M1) first, unknowns last
        return out.sortedWith(compareBy({ it.m1 ?: 99.0 }, { it.perihelionMs })).take(25)
    }

    private fun parseWeather(kpText: String?, flaresText: String?): SpaceWeather {
        val kp = ArrayList<Pair<Long, Double>>()
        if (kpText != null) {
            val a = JSONArray(kpText)
            for (i in 0 until a.length()) {
                val o = a.getJSONObject(i)
                val t = runCatching { LocalDateTime.parse(o.optString("time_tag").removeSuffix("Z")).toInstant(ZoneOffset.UTC).toEpochMilli() }.getOrNull() ?: continue
                val v = if (o.has("estimated_kp")) o.optDouble("estimated_kp") else o.optDouble("kp_index")
                if (!v.isNaN()) kp += t to v
            }
        }
        val flares = ArrayList<Triple<Long, String, Long>>()
        if (flaresText != null) {
            val a = JSONArray(flaresText)
            for (i in 0 until a.length()) {
                val o = a.getJSONObject(i)
                val b = runCatching { Instant.parse(o.optString("begin_time")).toEpochMilli() }.getOrNull() ?: continue
                val m = runCatching { Instant.parse(o.optString("max_time")).toEpochMilli() }.getOrDefault(b)
                val c = o.optString("max_class")
                if (c.isNotBlank()) flares += Triple(b, c, m)
            }
        }
        val last = kp.lastOrNull()
        // keep one point per 15 minutes for the sparkline
        val thin = kp.filterIndexed { i, _ -> i % 15 == 0 }.takeLast(96)
        return SpaceWeather(last?.second, last?.first ?: 0, thin, flares.sortedByDescending { it.first }.take(20))
    }
}
