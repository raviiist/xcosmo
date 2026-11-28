package com.dhruvaxtechnologies.xcosmo.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject

/** A saved place: the user's location, a city, or a ground station. */
data class Place(
    val name: String,
    val lat: Double,
    val lon: Double,
    val altM: Double = 0.0,
    val country: String = "",
    val kind: String = "place",     // place | station | gps
) {
    fun toJson(): JSONObject = JSONObject().put("name", name).put("lat", lat).put("lon", lon)
        .put("alt", altM).put("country", country).put("kind", kind)

    val label: String get() = if (country.isBlank()) name else "$name, $country"

    companion object {
        fun fromJson(o: JSONObject) = Place(o.optString("name"), o.optDouble("lat"), o.optDouble("lon"),
            o.optDouble("alt", 0.0), o.optString("country"), o.optString("kind", "place"))
    }
}

/** All user settings, persisted in SharedPreferences and exposed as StateFlows. */
class Prefs(context: Context) {
    private val sp: SharedPreferences = context.getSharedPreferences("xc", Context.MODE_PRIVATE)

    private fun str(k: String, d: String) = sp.getString(k, d) ?: d

    val language = MutableStateFlow(str("lang", ""))           // "" = not chosen yet
    val onboarded = MutableStateFlow(sp.getBoolean("onboarded", false))
    val disclaimerOk = MutableStateFlow(sp.getBoolean("disclaimer", false))
    val place = MutableStateFlow(sp.getString("place", null)?.let { runCatching { Place.fromJson(JSONObject(it)) }.getOrNull() })
    val recentPlaces = MutableStateFlow(loadPlaces("recent_places"))
    val customStations = MutableStateFlow(loadPlaces("custom_stations"))
    val selectedStations = MutableStateFlow(sp.getStringSet("sel_stations", setOf("ISTRAC Bengaluru", "Lucknow", "Port Blair", "Mauritius"))!!.toSet())
    val pins = MutableStateFlow(sp.getString("pins", "")!!.split(',').mapNotNull { it.toIntOrNull() }.toSet())
    val minElevation = MutableStateFlow(sp.getInt("min_el", 10))
    val windowHours = MutableStateFlow(sp.getInt("window_h", 12))
    val visibleOnly = MutableStateFlow(sp.getBoolean("visible_only", false))
    val use24h = MutableStateFlow(sp.getBoolean("h24", true))
    val useUtc = MutableStateFlow(sp.getBoolean("utc", false))
    val miles = MutableStateFlow(sp.getBoolean("miles", false))
    val passAlerts = MutableStateFlow(sp.getBoolean("al_pass", true))
    val launchAlerts = MutableStateFlow(sp.getBoolean("al_launch", true))
    val collisionAlerts = MutableStateFlow(sp.getBoolean("al_coll", true))
    val eventAlerts = MutableStateFlow(sp.getBoolean("al_event", true))
    val issAlerts = MutableStateFlow(sp.getBoolean("al_iss", true))
    val alertLeadMin = MutableStateFlow(sp.getInt("al_lead", 30))
    val collisionKmThreshold = MutableStateFlow(sp.getFloat("al_coll_km", 1.0f))
    val includeDebris = MutableStateFlow(sp.getBoolean("debris", true))
    val includeStarlink = MutableStateFlow(sp.getBoolean("starlink", true))
    val wifiOnlyBig = MutableStateFlow(sp.getBoolean("wifi_big", false))
    val spaceTrackUser = MutableStateFlow(str("st_user", ""))
    val spaceTrackPass = MutableStateFlow(str("st_pass", ""))
    val globeBorders = MutableStateFlow(sp.getBoolean("g_borders", true))
    val globeRings = MutableStateFlow(sp.getBoolean("g_rings", true))
    val filterLeo = MutableStateFlow(sp.getBoolean("f_leo", true))
    val filterMeo = MutableStateFlow(sp.getBoolean("f_meo", true))
    val filterGeo = MutableStateFlow(sp.getBoolean("f_geo", true))
    val filterHeo = MutableStateFlow(sp.getBoolean("f_heo", true))
    val filterPayload = MutableStateFlow(sp.getBoolean("f_pay", true))
    val filterDebris = MutableStateFlow(sp.getBoolean("f_deb", true))
    val filterRocket = MutableStateFlow(sp.getBoolean("f_rb", true))
    val filterStation = MutableStateFlow(sp.getBoolean("f_sta", true))

    private fun loadPlaces(key: String): List<Place> = runCatching {
        val a = JSONArray(sp.getString(key, "[]"))
        (0 until a.length()).map { Place.fromJson(a.getJSONObject(it)) }
    }.getOrDefault(emptyList())

    private fun savePlaces(key: String, list: List<Place>) {
        val a = JSONArray(); list.forEach { a.put(it.toJson()) }
        sp.edit().putString(key, a.toString()).apply()
    }

    fun setLanguage(v: String) { language.value = v; sp.edit().putString("lang", v).apply() }
    fun setOnboarded(v: Boolean) { onboarded.value = v; sp.edit().putBoolean("onboarded", v).apply() }
    fun setDisclaimerOk(v: Boolean) { disclaimerOk.value = v; sp.edit().putBoolean("disclaimer", v).apply() }

    fun setPlace(p: Place) {
        place.value = p
        sp.edit().putString("place", p.toJson().toString()).apply()
        if (p.kind != "gps") {
            val r = (listOf(p) + recentPlaces.value.filter { it.name != p.name || it.lat != p.lat }).take(8)
            recentPlaces.value = r
            savePlaces("recent_places", r)
        }
    }

    fun addCustomStation(p: Place) {
        val l = customStations.value.filter { it.name != p.name } + p.copy(kind = "station")
        customStations.value = l; savePlaces("custom_stations", l)
    }
    fun removeCustomStation(name: String) {
        val l = customStations.value.filter { it.name != name }
        customStations.value = l; savePlaces("custom_stations", l)
        setSelectedStations(selectedStations.value - name)
    }
    fun setSelectedStations(s: Set<String>) { selectedStations.value = s; sp.edit().putStringSet("sel_stations", s).apply() }

    fun togglePin(id: Int) {
        val s = if (id in pins.value) pins.value - id else pins.value + id
        pins.value = s
        sp.edit().putString("pins", s.joinToString(",")).apply()
    }
    fun isPinned(id: Int) = id in pins.value

    private fun setB(flow: MutableStateFlow<Boolean>, key: String, v: Boolean) { flow.value = v; sp.edit().putBoolean(key, v).apply() }
    private fun setI(flow: MutableStateFlow<Int>, key: String, v: Int) { flow.value = v; sp.edit().putInt(key, v).apply() }

    fun setMinElevation(v: Int) = setI(minElevation, "min_el", v)
    fun setWindowHours(v: Int) = setI(windowHours, "window_h", v)
    fun setVisibleOnly(v: Boolean) = setB(visibleOnly, "visible_only", v)
    fun setUse24h(v: Boolean) = setB(use24h, "h24", v)
    fun setUseUtc(v: Boolean) = setB(useUtc, "utc", v)
    fun setMiles(v: Boolean) = setB(miles, "miles", v)
    fun setPassAlerts(v: Boolean) = setB(passAlerts, "al_pass", v)
    fun setLaunchAlerts(v: Boolean) = setB(launchAlerts, "al_launch", v)
    fun setCollisionAlerts(v: Boolean) = setB(collisionAlerts, "al_coll", v)
    fun setEventAlerts(v: Boolean) = setB(eventAlerts, "al_event", v)
    fun setIssAlerts(v: Boolean) = setB(issAlerts, "al_iss", v)
    fun setAlertLead(v: Int) = setI(alertLeadMin, "al_lead", v)
    fun setCollisionKm(v: Float) { collisionKmThreshold.value = v; sp.edit().putFloat("al_coll_km", v).apply() }
    fun setIncludeDebris(v: Boolean) = setB(includeDebris, "debris", v)
    fun setIncludeStarlink(v: Boolean) = setB(includeStarlink, "starlink", v)
    fun setWifiOnlyBig(v: Boolean) = setB(wifiOnlyBig, "wifi_big", v)
    fun setGlobeBorders(v: Boolean) = setB(globeBorders, "g_borders", v)
    fun setGlobeRings(v: Boolean) = setB(globeRings, "g_rings", v)
    fun setSpaceTrack(user: String, pass: String) {
        spaceTrackUser.value = user.trim(); spaceTrackPass.value = pass
        sp.edit().putString("st_user", user.trim()).putString("st_pass", pass).apply()
    }

    fun setFilter(key: String, v: Boolean) {
        val flow = when (key) {
            "LEO" -> filterLeo; "MEO" -> filterMeo; "GEO" -> filterGeo; "HEO" -> filterHeo
            "payload" -> filterPayload; "debris" -> filterDebris; "rocket" -> filterRocket; "station" -> filterStation
            else -> return
        }
        val spKey = mapOf("LEO" to "f_leo", "MEO" to "f_meo", "GEO" to "f_geo", "HEO" to "f_heo",
            "payload" to "f_pay", "debris" to "f_deb", "rocket" to "f_rb", "station" to "f_sta")[key]!!
        setB(flow, spKey, v)
    }

    // ---- small key/value store for caches & bookkeeping ----
    fun getLong(k: String, d: Long = 0L) = sp.getLong(k, d)
    fun putLong(k: String, v: Long) = sp.edit().putLong(k, v).apply()
    fun getString(k: String): String? = sp.getString(k, null)
    fun putString(k: String, v: String?) = sp.edit().putString(k, v).apply()
}

fun <T> StateFlow<T>.now(): T = value
