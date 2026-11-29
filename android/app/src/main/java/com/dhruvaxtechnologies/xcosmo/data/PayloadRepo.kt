package com.dhruvaxtechnologies.xcosmo.data

import android.content.Context
import com.dhruvaxtechnologies.xcosmo.Diagnostics
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.URLEncoder

/** What a satellite carries and what it is for. */
data class PayloadInfo(
    /** One- or two-paragraph description (Wikipedia summary in the user's language when available). */
    val summary: String,
    /** Short label, e.g. "Earth observation satellite" (Wikidata description / family). */
    val headline: String?,
    val operator: String?,
    val manufacturer: String?,
    val launchVehicle: String?,
    val massKg: Double?,
    val types: List<String>,
    val instruments: List<String>,
    val pageUrl: String?,
    val imageUrl: String?,
    val sourceName: String,
    val sourceUrl: String?,
    /** Text describing the constellation/family (used when the object has no page of its own). */
    val family: String?,
    val familyName: String?,
    /** Summary language actually used ("en" when the user's language has no article). */
    val lang: String,
) {
    fun toJson(): JSONObject = JSONObject().put("summary", summary).put("headline", headline).put("operator", operator)
        .put("manufacturer", manufacturer).put("lv", launchVehicle).put("mass", massKg).put("types", JSONArray(types))
        .put("instr", JSONArray(instruments)).put("page", pageUrl).put("img", imageUrl).put("src", sourceName).put("srcUrl", sourceUrl)
        .put("family", family).put("familyName", familyName).put("lang", lang)

    companion object {
        fun fromJson(o: JSONObject): PayloadInfo {
            fun s(k: String) = o.optString(k).takeIf { it.isNotBlank() && it != "null" }
            fun list(k: String) = o.optJSONArray(k)?.let { a -> (0 until a.length()).map { a.getString(it) } } ?: emptyList()
            return PayloadInfo(o.optString("summary"), s("headline"), s("operator"), s("manufacturer"), s("lv"),
                o.optDouble("mass").takeIf { !it.isNaN() }, list("types"), list("instr"), s("page"), s("img"),
                o.optString("src"), s("srcUrl"), s("family"), s("familyName"), o.optString("lang", "en"))
        }
    }
}

/**
 * Payload / mission information from Wikidata + Wikipedia (free, no key), looked up by the NORAD
 * catalogue number (Wikidata property P377) or COSPAR ID (P247). Constellation members that have
 * no page of their own (Starlink-1234 …) get a built-in description of their family.
 */
class PayloadRepo(private val ctx: Context) {
    private val dir get() = File(ctx.filesDir, "payload").apply { mkdirs() }
    private val mem = HashMap<String, PayloadInfo?>()

    suspend fun get(id: Int, name: String, cospar: String, lang: String, kindDebris: Boolean): PayloadInfo? = withContext(Dispatchers.IO) {
        val key = "$id-$lang"
        if (mem.containsKey(key)) return@withContext mem[key]
        val f = File(dir, "$key.json")
        if (f.exists() && System.currentTimeMillis() - f.lastModified() < 30L * 86400000) {
            runCatching { val o = JSONObject(f.readText()); return@withContext (if (o.has("none")) null else PayloadInfo.fromJson(o)).also { mem[key] = it } }
        }
        val fam = Families.match(name, kindDebris)
        val wiki = runCatching { fromWikidata(id, cospar, lang) }.onFailure { Diagnostics.log("payload $id: $it") }.getOrNull()
        val info = when {
            wiki != null -> wiki.copy(family = fam?.second, familyName = fam?.first)
            fam != null -> PayloadInfo(fam.second, fam.first, null, null, null, null, emptyList(), emptyList(), null, null,
                "XCosmo", null, fam.second, fam.first, "en")
            else -> null
        }
        // cache (a network failure is not cached, so it is retried next time)
        if (wiki != null || fam != null) f.writeText(info!!.toJson().toString())
        else if (lastLookupReachedServer) { f.writeText("""{"none":1}"""); f.setLastModified(System.currentTimeMillis() - 23L * 86400000) } // retry in ~7 days
        mem[key] = info
        info
    }

    @Volatile private var lastLookupReachedServer = false

    private suspend fun json(url: String): JSONObject? {
        val r = Net.get(url, mapOf("Accept" to "application/json"), timeoutMs = 20000, maxBytes = 4 * 1024 * 1024)
        if (r.code == 404) { lastLookupReachedServer = true; return null }
        if (r.code != 200) throw HttpException(r.code, "HTTP ${r.code}")
        lastLookupReachedServer = true
        return JSONObject(r.body)
    }

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    private suspend fun search(statement: String): String? {
        val o = json("https://www.wikidata.org/w/api.php?action=query&list=search&srlimit=1&format=json&srsearch=" + enc("haswbstatement:$statement")) ?: return null
        val arr = o.optJSONObject("query")?.optJSONArray("search") ?: return null
        return if (arr.length() > 0) arr.getJSONObject(0).optString("title").takeIf { it.startsWith("Q") } else null
    }

    private suspend fun fromWikidata(id: Int, cospar: String, lang: String): PayloadInfo? {
        lastLookupReachedServer = false
        val q = search("P377=$id") ?: cospar.takeIf { it.isNotBlank() }?.let { search("P247=$it") } ?: return null
        val langs = if (lang == "en") "en" else "$lang|en"
        val sites = if (lang == "en") "enwiki" else "${lang}wiki|enwiki"
        val ent = json("https://www.wikidata.org/w/api.php?action=wbgetentities&format=json&props=labels%7Cdescriptions%7Cclaims%7Csitelinks" +
            "&ids=$q&languages=${enc(langs)}&sitefilter=${enc(sites)}")?.optJSONObject("entities")?.optJSONObject(q) ?: return null
        fun label(o: JSONObject?, k: String) = o?.optJSONObject(k)?.let { it.optJSONObject(lang) ?: it.optJSONObject("en") }?.optString("value")
        val claims = ent.optJSONObject("claims") ?: JSONObject()
        fun ids(p: String, max: Int = 8): List<String> {
            val a = claims.optJSONArray(p) ?: return emptyList()
            return (0 until a.length()).mapNotNull { a.getJSONObject(it).optJSONObject("mainsnak")?.optJSONObject("datavalue")?.optJSONObject("value")?.optString("id") }
                .filter { it.startsWith("Q") }.distinct().take(max)
        }
        val refs = (ids("P137") + ids("P176") + ids("P375", 2) + ids("P527", 14) + ids("P31", 4)).distinct()
        val names = HashMap<String, String>()
        refs.chunked(45).forEach { chunk ->
            json("https://www.wikidata.org/w/api.php?action=wbgetentities&format=json&props=labels&ids=${chunk.joinToString("%7C")}&languages=${enc(langs)}")
                ?.optJSONObject("entities")?.let { es -> chunk.forEach { cid -> label(es.optJSONObject(cid), "labels")?.takeIf { it.isNotBlank() }?.let { names[cid] = it } } }
        }
        fun join(p: String, max: Int = 3) = ids(p, max).mapNotNull { names[it] }.takeIf { it.isNotEmpty() }?.joinToString(", ")
        val mass = claims.optJSONArray("P2067")?.let { a ->
            (0 until a.length()).firstNotNullOfOrNull { i ->
                val v = a.getJSONObject(i).optJSONObject("mainsnak")?.optJSONObject("datavalue")?.optJSONObject("value") ?: return@firstNotNullOfOrNull null
                val amt = v.optString("amount").toDoubleOrNull() ?: return@firstNotNullOfOrNull null
                when (v.optString("unit").substringAfterLast('/')) { "Q11570" -> amt; "Q191118" -> amt * 1000; "Q100995" -> amt * 0.45359237; else -> null }
            }
        }
        val image = claims.optJSONArray("P18")?.optJSONObject(0)?.optJSONObject("mainsnak")?.optJSONObject("datavalue")?.optString("value")
            ?.let { "https://commons.wikimedia.org/wiki/Special:FilePath/" + enc(it.replace(' ', '_')) + "?width=640" }
        val sitelinks = ent.optJSONObject("sitelinks")
        val (wikiLang, title) = (sitelinks?.optJSONObject("${lang}wiki")?.optString("title")?.let { lang to it }
            ?: sitelinks?.optJSONObject("enwiki")?.optString("title")?.let { "en" to it }) ?: (null to null)
        var summary: String? = null; var page: String? = null; var thumb: String? = null
        if (title != null && wikiLang != null) {
            runCatching {
                json("https://$wikiLang.wikipedia.org/api/rest_v1/page/summary/" + enc(title.replace(' ', '_')).replace("+", "%20"))?.let { s ->
                    summary = s.optString("extract").takeIf { it.isNotBlank() }
                    page = s.optJSONObject("content_urls")?.optJSONObject("desktop")?.optString("page")
                    thumb = s.optJSONObject("thumbnail")?.optString("source")
                }
            }
        }
        val desc = label(ent, "descriptions")
        return PayloadInfo(
            summary = summary ?: desc ?: return null,
            headline = desc,
            operator = join("P137"), manufacturer = join("P176"), launchVehicle = join("P375", 1), massKg = mass,
            types = ids("P31", 4).mapNotNull { names[it] },
            instruments = ids("P527", 14).mapNotNull { names[it] },
            pageUrl = page ?: title?.let { "https://${wikiLang}.wikipedia.org/wiki/" + enc(it.replace(' ', '_')) },
            imageUrl = thumb ?: image,
            sourceName = if (summary != null) "Wikipedia / Wikidata" else "Wikidata",
            sourceUrl = "https://www.wikidata.org/wiki/$q",
            family = null, familyName = null, lang = if (summary != null) wikiLang ?: "en" else lang,
        )
    }
}

/** Built-in descriptions of large constellations and well-known families (English). */
object Families {
    private val list: List<Triple<Regex, String, String>> = listOf(
        f("^STARLINK", "SpaceX Starlink", "Broadband internet constellation in low Earth orbit (~340–570 km). Each satellite carries Ku/Ka/E-band phased-array antennas, optical inter-satellite laser links and krypton/argon Hall-effect thrusters; newer ones also carry direct-to-cell (LTE) payloads. Operated by SpaceX."),
        f("^ONEWEB", "OneWeb (Eutelsat)", "Broadband constellation at ~1,200 km, 87.9° inclination. Ku-band user beams and Ka-band gateway links; built by OneWeb Satellites (Airbus). Operated by Eutelsat OneWeb."),
        f("^KUIPER", "Amazon Project Kuiper", "Amazon's broadband constellation (~590–630 km): Ka-band phased arrays and optical inter-satellite links."),
        f("^(QIANFAN|G60)", "Qianfan / Thousand Sails", "Chinese broadband constellation operated by Shanghai Spacecom Satellite Technology (SSST), ~800–1,000 km."),
        f("^(HULIANWANG|GUOWANG|SATNET)", "Guowang (China SatNet)", "Chinese national broadband mega-constellation operated by China Satellite Network Group."),
        f("^IRIDIUM", "Iridium", "Global voice/data and IoT constellation at 780 km, 66 active satellites with L-band user links and Ka-band crosslinks; Iridium NEXT also hosts Aireon ADS-B aircraft tracking receivers."),
        f("^GLOBALSTAR", "Globalstar", "Satellite phone and data constellation at ~1,400 km; bent-pipe L/S-band transponders."),
        f("^ORBCOMM", "ORBCOMM", "Low-orbit messaging / IoT satellites (VHF) and AIS ship-tracking receivers."),
        f("^O3B", "SES O3b / mPOWER", "Medium-Earth-orbit (8,000 km) Ka-band broadband for telecom operators, ships and governments."),
        f("^(NAVSTAR|GPS )", "GPS (USA)", "US Global Positioning System satellites in MEO (20,200 km): atomic clocks and L-band navigation signals L1/L2/L5; Block III adds L1C. Operated by the US Space Force."),
        f("^(GLONASS|COSMOS 2[45]\\d\\d.*GLONASS)", "GLONASS (Russia)", "Russian global navigation system in MEO (19,100 km), atomic clocks broadcasting L-band FDMA/CDMA signals."),
        f("^GSAT0|^GALILEO", "Galileo (EU)", "European navigation satellites at 23,222 km: passive hydrogen-maser and rubidium clocks, E1/E5/E6 signals and a search-and-rescue (Cospas-Sarsat) repeater."),
        f("^BEIDOU", "BeiDou (China)", "Chinese navigation system (MEO, IGSO and GEO satellites) with B1/B2/B3 signals, short messaging and search-and-rescue payloads."),
        f("^(IRNSS|NVS)", "NavIC (ISRO)", "India's regional navigation system (IRNSS/NavIC): GEO and inclined-GEO satellites with L5 and S-band navigation signals and rubidium clocks; NVS series adds L1. Operated by ISRO."),
        f("^QZS", "QZSS Michibiki (Japan)", "Japan's regional navigation system in quasi-zenith and GEO orbits, augmenting GPS over Asia-Oceania."),
        f("^(CARTOSAT)", "Cartosat (ISRO)", "ISRO's high-resolution Earth-observation series: panchromatic and multispectral push-broom cameras (sub-metre on Cartosat-2/3) for mapping, urban planning and infrastructure."),
        f("^(RISAT)", "RISAT (ISRO)", "ISRO radar imaging satellites: C- or X-band Synthetic Aperture Radar that images day and night through cloud — agriculture, disaster and security monitoring."),
        f("^(EOS-0|EOS 0)", "EOS (ISRO)", "ISRO Earth Observation Satellite series (optical, radar, ocean and hyperspectral missions renamed EOS-xx)."),
        f("^(RESOURCESAT|IRS-P6|IRS-R)", "Resourcesat (ISRO)", "ISRO multispectral land-resource satellites (LISS-3, LISS-4, AWiFS cameras) for crops, water and forest mapping."),
        f("^(OCEANSAT)", "Oceansat (ISRO)", "ISRO ocean satellites: ocean colour monitor (OCM) and scatterometer for winds/fisheries; also an AIS ship receiver."),
        f("^(GSAT|CMS-0|GSAT-N)", "GSAT (ISRO/NSIL)", "Indian geostationary communication satellites with C, extended-C, Ku and Ka-band transponders for TV, VSAT, broadband and government services."),
        f("^(INSAT)", "INSAT (ISRO)", "Indian National Satellite System: geostationary communication and meteorology (INSAT-3D/3DR/3DS imager and sounder)."),
        f("^(NOAA)", "NOAA polar weather", "US polar-orbiting weather satellites: AVHRR imager/microwave sounders (older) or VIIRS/ATMS/CrIS (JPSS); APT/HRPT downlinks receivable by amateurs."),
        f("^(GOES)", "GOES (NOAA)", "US geostationary weather satellites: Advanced Baseline Imager, lightning mapper, space-weather instruments."),
        f("^(METEOSAT|MSG|MTG)", "Meteosat (EUMETSAT)", "European geostationary weather satellites (SEVIRI imager; MTG adds Flexible Combined Imager and lightning imager)."),
        f("^(METOP)", "MetOp (EUMETSAT)", "European polar weather satellites: IASI infrared sounder, AVHRR, ASCAT scatterometer, GOME-2 ozone."),
        f("^(METEOR-M|METEOR M)", "Meteor-M (Russia)", "Russian polar weather satellites with MSU-MR imager and LRPT downlink."),
        f("^(FENGYUN|FY-)", "Fengyun (China)", "Chinese weather satellites (polar FY-3, geostationary FY-4)."),
        f("^(HIMAWARI)", "Himawari (Japan)", "Japanese geostationary weather satellites with the AHI 16-band imager."),
        f("^(SENTINEL)", "Copernicus Sentinel (EU/ESA)", "European Copernicus Earth observation: Sentinel-1 C-band radar, -2 multispectral imager, -3 ocean/land colour and altimetry, -5P atmospheric chemistry, -6 sea level."),
        f("^(LANDSAT)", "Landsat (NASA/USGS)", "Land imaging since 1972: Operational Land Imager and Thermal Infrared Sensor (Landsat 8/9)."),
        f("^(FLOCK|DOVE|SUPERDOVE)", "Planet Doves", "Planet Labs 3U CubeSats imaging the whole land surface daily at ~3–5 m resolution."),
        f("^(SKYSAT)", "Planet SkySat", "Planet's sub-metre imaging and video satellites."),
        f("^(LEMUR)", "Spire LEMUR", "Spire Global CubeSats: GNSS radio occultation for weather, AIS ship and ADS-B aircraft tracking."),
        f("^(WORLDVIEW|GEOEYE)", "Maxar WorldView", "Very-high-resolution (30–50 cm) commercial imaging satellites."),
        f("^(YAOGAN)", "Yaogan (China)", "Chinese remote-sensing satellites (optical, radar and electronic intelligence; officially for scientific experiments, land survey, crop and disaster monitoring)."),
        f("^(JILIN)", "Jilin-1 (China)", "Chang Guang Satellite commercial optical and video imaging constellation."),
        f("^(TDRS)", "TDRS (NASA)", "Tracking and Data Relay Satellites in GEO relaying communications for ISS, Hubble and other low-orbit spacecraft."),
        f("^(INTELSAT|IS-)", "Intelsat", "Geostationary commercial communications (C/Ku/Ka-band) — TV, telecom and aero/maritime broadband."),
        f("^(SES|ASTRA)", "SES / Astra", "Geostationary broadcast and broadband satellites (SES)."),
        f("^(EUTELSAT)", "Eutelsat", "Geostationary broadcast and broadband satellites (Eutelsat)."),
        f("^(TIANGONG|CSS|TIANHE|WENTIAN|MENGTIAN)", "Tiangong (China)", "China's crewed space station (Tianhe core + Wentian/Mengtian labs), ~390 km, 41.5°."),
        f("^(ISS|ZARYA)", "International Space Station", "Crewed laboratory (~420,000 kg) at ~420 km, 51.6°: microgravity research modules, external payload platforms; NASA, Roscosmos, ESA, JAXA, CSA."),
        f("^(HST|HUBBLE)", "Hubble Space Telescope", "2.4-m optical/UV/near-IR telescope at ~520 km (NASA/ESA): WFC3, ACS, COS, STIS instruments."),
        f("^(SWARM)", "Swarm", "ESA geomagnetic-field mission (three satellites with magnetometers and electric-field instruments)."),
        f("^(TERRA|AQUA|AURA)$", "NASA EOS", "NASA Earth Observing System flagship (MODIS, CERES and other climate instruments)."),
    )
    private val debris = listOf(
        f("COSMOS 1408 DEB", "Cosmos 1408 debris", "Fragment of the Soviet Cosmos 1408 satellite, destroyed by a Russian anti-satellite missile test on 15 Nov 2021 (~1,800 tracked pieces)."),
        f("FENGYUN 1C DEB", "Fengyun-1C debris", "Fragment of the Chinese Fengyun-1C weather satellite, destroyed by an anti-satellite test on 11 Jan 2007 — the largest debris-creating event (~3,500 tracked pieces)."),
        f("IRIDIUM 33 DEB", "Iridium 33 debris", "Fragment of Iridium 33, destroyed in the first accidental satellite–satellite collision (with Cosmos 2251) on 10 Feb 2009."),
        f("COSMOS 2251 DEB", "Cosmos 2251 debris", "Fragment of the defunct Russian Cosmos 2251, destroyed in the 10 Feb 2009 collision with Iridium 33."),
        f(" DEB", "Debris", "A tracked fragment (debris) with no payload: piece of a satellite or rocket broken up by explosion, collision or wear. Part of the reason collision screening (SOCRATES) is needed."),
        f(" R/B", "Rocket body", "Spent upper stage of the rocket that launched a satellite — no payload. Large objects like these dominate long-term collision risk."),
    )
    private fun f(re: String, name: String, text: String) = Triple(Regex(re, RegexOption.IGNORE_CASE), name, text)

    fun match(name: String, isDebris: Boolean): Pair<String, String>? {
        val n = name.trim()
        if (isDebris || n.contains(" DEB") || n.contains(" R/B")) debris.firstOrNull { it.first.containsMatchIn(n) }?.let { return it.second to it.third }
        return list.firstOrNull { it.first.containsMatchIn(n) }?.let { it.second to it.third }
    }
}
