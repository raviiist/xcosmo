package com.dhruvaxtechnologies.xcosmo.data

import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import android.location.LocationManager
import android.os.CancellationSignal
import androidx.core.location.LocationManagerCompat
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.Executors
import kotlin.coroutines.resume

object Places {
    /**
     * Preset ground stations. Coordinates are approximate (public sources, rounded) — good to well
     * under a minute for AOS/LOS. Users can add their own exact stations.
     */
    val indianStations = listOf(
        Place("ISTRAC Bengaluru", 13.0349, 77.5124, 900.0, "India", "station"),
        Place("IDSN Byalalu", 12.9025, 77.3689, 850.0, "India", "station"),
        Place("Lucknow", 26.9124, 80.9568, 120.0, "India", "station"),
        Place("Sriharikota (SDSC SHAR)", 13.7199, 80.2304, 5.0, "India", "station"),
        Place("Port Blair", 11.6234, 92.7265, 60.0, "India", "station"),
        Place("Thiruvananthapuram", 8.5241, 76.9366, 30.0, "India", "station"),
        Place("Mauritius", -20.30, 57.52, 300.0, "Mauritius", "station"),
        Place("Brunei", 4.94, 114.94, 50.0, "Brunei", "station"),
        Place("Biak", -1.18, 136.08, 20.0, "Indonesia", "station"),
    )
    val foreignStations = listOf(
        Place("Svalbard (SvalSat)", 78.23, 15.41, 500.0, "Norway", "station"),
        Place("Tromsø", 69.66, 18.94, 100.0, "Norway", "station"),
        Place("Kiruna (Esrange)", 67.89, 21.07, 400.0, "Sweden", "station"),
        Place("Fairbanks", 64.86, -147.85, 300.0, "USA", "station"),
        Place("Wallops", 37.94, -75.46, 10.0, "USA", "station"),
        Place("Goldstone (DSN)", 35.43, -116.89, 1000.0, "USA", "station"),
        Place("Madrid (DSN)", 40.43, -4.25, 800.0, "Spain", "station"),
        Place("Canberra (DSN)", -35.40, 148.98, 680.0, "Australia", "station"),
        Place("Hartebeesthoek", -25.89, 27.69, 1400.0, "South Africa", "station"),
        Place("Malindi", -2.99, 40.19, 10.0, "Kenya", "station"),
        Place("Kourou", 5.25, -52.80, 10.0, "French Guiana", "station"),
        Place("McMurdo", -77.84, 166.67, 50.0, "Antarctica", "station"),
    )
    val allPresetStations = indianStations + foreignStations

    /** City / place search (Open-Meteo geocoding, free, no key). Also accepts "lat, lon". */
    suspend fun search(query: String, lang: String): List<Place> {
        val q = query.trim()
        parseLatLon(q)?.let { return listOf(it) }
        if (q.length < 2) return emptyList()
        val url = "https://geocoding-api.open-meteo.com/v1/search?name=" + URLEncoder.encode(q, "UTF-8") +
            "&count=12&format=json&language=" + (lang.ifBlank { "en" })
        val r = runCatching { Net.get(url, timeoutMs = 15000) }.getOrNull() ?: return emptyList()
        if (r.code != 200) return emptyList()
        val a = JSONObject(r.body).optJSONArray("results") ?: return emptyList()
        return (0 until a.length()).map { i ->
            val o = a.getJSONObject(i)
            val admin = o.optString("admin1")
            val country = listOf(admin, o.optString("country")).filter { it.isNotBlank() }.joinToString(", ")
            Place(o.optString("name"), o.optDouble("latitude"), o.optDouble("longitude"), o.optDouble("elevation", 0.0), country)
        }
    }

    /** "12.97, 77.59", "12.97N 77.59E", "-33.9 151.2". */
    fun parseLatLon(s: String): Place? {
        val m = Regex("""^\s*(-?\d+(?:\.\d+)?)\s*°?\s*([NSns])?\s*[, ]\s*(-?\d+(?:\.\d+)?)\s*°?\s*([EWew])?\s*$""").find(s) ?: return null
        var lat = m.groupValues[1].toDouble()
        var lon = m.groupValues[3].toDouble()
        if (m.groupValues[2].equals("S", true)) lat = -lat
        if (m.groupValues[4].equals("W", true)) lon = -lon
        if (lat !in -90.0..90.0 || lon !in -180.0..180.0) return null
        return Place(String.format(java.util.Locale.US, "%.4f, %.4f", lat, lon), lat, lon)
    }

    @SuppressLint("MissingPermission")
    suspend fun currentLocation(ctx: Context): Location? {
        val lm = ctx.getSystemService(LocationManager::class.java) ?: return null
        val providers = listOf(LocationManager.NETWORK_PROVIDER, LocationManager.GPS_PROVIDER, LocationManager.PASSIVE_PROVIDER)
            .filter { runCatching { lm.isProviderEnabled(it) }.getOrDefault(false) }
        val last = providers.mapNotNull { runCatching { lm.getLastKnownLocation(it) }.getOrNull() }
            .maxByOrNull { it.time }
        if (last != null && System.currentTimeMillis() - last.time < 30 * 60_000L) return last
        val provider = providers.firstOrNull { it != LocationManager.PASSIVE_PROVIDER } ?: return last
        val fresh = withTimeoutOrNull(20_000) {
            suspendCancellableCoroutine { cont ->
                val cs = CancellationSignal()
                cont.invokeOnCancellation { cs.cancel() }
                LocationManagerCompat.getCurrentLocation(lm, provider, cs, Executors.newSingleThreadExecutor()) { loc ->
                    if (cont.isActive) cont.resume(loc)
                }
            }
        }
        return fresh ?: last
    }
}
