package com.dhruvaxtechnologies.xcosmo.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dhruvaxtechnologies.xcosmo.Graph
import com.dhruvaxtechnologies.xcosmo.data.SatcatInfo
import com.dhruvaxtechnologies.xcosmo.data.Source
import com.dhruvaxtechnologies.xcosmo.data.Sources
import com.dhruvaxtechnologies.xcosmo.i18n.LocalLang
import com.dhruvaxtechnologies.xcosmo.i18n.t
import com.dhruvaxtechnologies.xcosmo.orbit.Astro
import com.dhruvaxtechnologies.xcosmo.orbit.Live
import com.dhruvaxtechnologies.xcosmo.orbit.Observer
import com.dhruvaxtechnologies.xcosmo.orbit.Pass
import com.dhruvaxtechnologies.xcosmo.orbit.PassFinder
import com.dhruvaxtechnologies.xcosmo.ui.Fmt
import com.dhruvaxtechnologies.xcosmo.ui.Nav
import com.dhruvaxtechnologies.xcosmo.ui.Route
import com.dhruvaxtechnologies.xcosmo.ui.components.EmptyState
import com.dhruvaxtechnologies.xcosmo.ui.components.ExplainerCard
import com.dhruvaxtechnologies.xcosmo.ui.components.HudButton
import com.dhruvaxtechnologies.xcosmo.ui.components.HudPanel
import com.dhruvaxtechnologies.xcosmo.ui.components.KeyValue
import com.dhruvaxtechnologies.xcosmo.ui.components.LockedCard
import com.dhruvaxtechnologies.xcosmo.ui.components.ScreenHeader
import com.dhruvaxtechnologies.xcosmo.ui.components.SectionHeader
import com.dhruvaxtechnologies.xcosmo.ui.components.SourceChip
import com.dhruvaxtechnologies.xcosmo.ui.components.Stat
import com.dhruvaxtechnologies.xcosmo.ui.components.TagPill
import com.dhruvaxtechnologies.xcosmo.ui.theme.X
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.util.Locale

@Composable
fun SatelliteScreen(nav: Nav, id: Int) {
    val version by Graph.catalog.version.collectAsStateWithLifecycle()
    val e = remember(id, version) { Graph.catalog.get(id) }
    val pins by Graph.prefs.pins.collectAsStateWithLifecycle()
    val place by Graph.prefs.place.collectAsStateWithLifecycle()
    val watch by Graph.watch.state.collectAsStateWithLifecycle()
    val unlocked by Graph.billing.unlocked.collectAsStateWithLifecycle()
    val full = unlocked || Graph.billing.trialActive
    val lang = LocalLang.current
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var satcat by remember(id) { mutableStateOf<SatcatInfo?>(null) }
    var passes by remember(id, place) { mutableStateOf<List<Pass>?>(null) }
    LaunchedEffect(Unit) { while (true) { delay(1000); now = System.currentTimeMillis() } }
    var satcatDone by remember(id) { mutableStateOf(false) }
    var satcatTry by remember(id) { mutableStateOf(0) }
    LaunchedEffect(id, satcatTry) {
        satcatDone = false
        satcat = if (id >= com.dhruvaxtechnologies.xcosmo.data.CustomObjects.ID_BASE) null
                 else kotlinx.coroutines.withTimeoutOrNull(45_000) { Graph.catalog.satcat(id) }
        satcatDone = true
    }
    var payload by remember(id, lang) { mutableStateOf<com.dhruvaxtechnologies.xcosmo.data.PayloadInfo?>(null) }
    var payloadDone by remember(id, lang) { mutableStateOf(false) }
    LaunchedEffect(id, lang) {
        val en = Graph.catalog.get(id) ?: return@LaunchedEffect
        if (id >= com.dhruvaxtechnologies.xcosmo.data.CustomObjects.ID_BASE) { payloadDone = true; return@LaunchedEffect }
        payload = Graph.payload.get(id, en.name, en.el.objectId, lang, en.kind == com.dhruvaxtechnologies.xcosmo.orbit.ObjectKind.DEBRIS ||
            en.kind == com.dhruvaxtechnologies.xcosmo.orbit.ObjectKind.ROCKET_BODY)
        payloadDone = true
    }
    LaunchedEffect(id, place, version) {
        val pl = place ?: return@LaunchedEffect
        val en = Graph.catalog.get(id) ?: return@LaunchedEffect
        passes = withContext(Dispatchers.Default) {
            val s = Astro.jdFromMillis(System.currentTimeMillis())
            PassFinder.passes(en.el, Observer(pl.lat, pl.lon, pl.altM / 1000), s, s + 3.0, Graph.prefs.minElevation.value.toDouble())
        }
    }
    if (e == null) {
        Column(Modifier.fillMaxSize()) {
            ScreenHeader("#$id", null, onBack = { nav.pop() })
            EmptyState(t("not_in_catalog"), t("not_in_catalog_text"))
        }
        return
    }
    val sgp = remember(e) { runCatching { e.sgp4() }.getOrNull() }
    val obs = place?.let { Observer(it.lat, it.lon, it.altM / 1000) }
    val live = remember(now, sgp) { sgp?.let { Live.state(it, Astro.jdFromMillis(now), obs) } }
    val color = X.forKind(e.kind, e.cls)

    Column(Modifier.fillMaxSize()) {
        ScreenHeader(e.name, "NORAD ${e.id}" + (if (e.el.objectId.isNotBlank()) " · ${e.el.objectId}" else ""), onBack = { nav.pop() }) {
            com.dhruvaxtechnologies.xcosmo.ui.export.ExportAction(e.name, e.name.ifBlank { "object-$id" }) {
                com.dhruvaxtechnologies.xcosmo.ui.export.Tables.satellite(e, satcat, passes, payload, place?.name)
            }
            IconButton(onClick = { Graph.prefs.togglePin(id); com.dhruvaxtechnologies.xcosmo.alerts.Workers.replanSoon(Graph.app) }) {
                Icon(if (id in pins) Icons.Filled.PushPin else Icons.Outlined.PushPin, t("pin"), tint = if (id in pins) X.Yellow else X.TextDim)
            }
        }
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 14.dp)) {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                TagPill(e.cls.name, X.forClass(e.cls)); TagPill(kindLabel(e.kind), color)
                e.groups.filter { it in setOf("isro", "starlink", "oneweb", "gnss", "weather", "stations", "visual", "last-30-days", "kuiper", "qianfan") }
                    .forEach { TagPill(it.replace("-", " "), X.Violet) }
                if (id in pins) TagPill(t("pinned"), X.Yellow)
            }
            // ---- 3-D orbit view: the globe with ONLY this object, its orbit, ground track and footprint ----
            HudPanel(Modifier.fillMaxWidth().padding(top = 10.dp), accent = color, onClick = { nav.showOnGlobe(id, solo = true) }) {
                Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    com.dhruvaxtechnologies.xcosmo.ui.components.GlyphRing(44.dp, color = color, speedMs = (e.periodMin * 60).toInt().coerceIn(4000, 30000))
                    androidx.compose.foundation.layout.Spacer(Modifier.padding(start = 12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(t("orbit_3d"), style = MaterialTheme.typography.titleSmall, color = X.Text)
                        Text(t("orbit_view_hint"), style = MaterialTheme.typography.bodySmall, color = X.TextDim)
                    }
                    Text("›", style = MaterialTheme.typography.headlineSmall, color = color)
                }
            }
            // ---- live ----
            SectionHeader(t("live_now"), accent = X.Lime)
            HudPanel(Modifier.fillMaxWidth(), accent = X.Lime) {
                if (live == null) Text(t("propagation_failed"), color = X.Rose)
                else {
                    Row(Modifier.fillMaxWidth()) {
                        Stat(t("altitude"), Fmt.km(live.altKm), Modifier.weight(1f))
                        Stat(t("speed"), Fmt.speed(live.speedKmS), Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(6.dp))
                    Row(Modifier.fillMaxWidth()) {
                        Stat(t("over"), Fmt.latLon(live.latDeg, live.lonDeg), Modifier.weight(1f))
                        Stat(t("lighting"), if (live.sunlit) t("sunlit") else t("in_shadow"), Modifier.weight(1f), if (live.sunlit) X.Yellow else X.TextDim)
                    }
                    if (live.el != null && place != null) {
                        Spacer(Modifier.height(6.dp))
                        Text(if (live.el > 0) t("up_now", Fmt.deg(live.el, 1), Astro.compass(live.az ?: 0.0)) + " · " + Fmt.km(live.rangeKm ?: 0.0)
                            else t("below_horizon_from", place!!.name, Fmt.deg(live.el, 1)),
                            style = MaterialTheme.typography.bodyMedium, color = if (live.el > 0) X.Lime else X.TextDim)
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(Fmt.timeSec(now) + " " + Fmt.zoneLabel, style = MaterialTheme.typography.labelSmall, color = X.TextFaint)
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    HudButton(t("show_on_globe"), { nav.showOnGlobe(id) }, Modifier.weight(1f))
                    HudButton(t("sky_view"), { nav.push(Route.SkyView(id)) }, Modifier.weight(1f), filled = false)
                }
            }
            ExplainerCard(Graph.feed.explainer("obj:$id", lang), Modifier.padding(top = 12.dp))

            // ---- payload & mission ----
            SectionHeader(if (e.kind == com.dhruvaxtechnologies.xcosmo.orbit.ObjectKind.DEBRIS || e.kind == com.dhruvaxtechnologies.xcosmo.orbit.ObjectKind.ROCKET_BODY)
                t("what_is_this") else t("payload_mission"), accent = X.Violet)
            PayloadCard(payload, payloadDone)

            // ---- next passes ----
            SectionHeader(t("next_passes_here", place?.name ?: "—"))
            when {
                !full -> LockedCard(t("lock_passes"), { nav.push(Route.Unlock) })
                place == null -> Text(t("no_location_text"), color = X.TextDim, style = MaterialTheme.typography.bodyMedium)
                passes == null -> Text(t("computing"), color = X.TextDim)
                passes!!.isEmpty() -> Text(t("no_passes_3d"), color = X.TextDim, style = MaterialTheme.typography.bodyMedium)
                else -> HudPanel(Modifier.fillMaxWidth()) {
                    passes!!.take(12).forEach { ps ->
                        PassRow(com.dhruvaxtechnologies.xcosmo.data.PassItem(ps, e.kind, e.cls, e.groups), nav)
                    }
                    SourceChip(Sources.sgp4, label = t("computed_on_phone"))
                }
            }
            Spacer(Modifier.height(8.dp))
            HudButton(t("station_schedule"), { nav.push(Route.Stations(id)) }, Modifier.fillMaxWidth(), filled = false, accent = X.Violet)

            // ---- collision watch ----
            SectionHeader(t("collision_watch"), accent = X.Rose)
            if (!full) LockedCard(t("lock_watch"), { nav.push(Route.Unlock) })
            else if (id !in pins) HudPanel(Modifier.fillMaxWidth(), accent = X.Rose) {
                Text(t("pin_to_watch"), style = MaterialTheme.typography.bodyMedium, color = X.TextDim)
                Spacer(Modifier.height(8.dp))
                HudButton(t("pin_and_watch"), { Graph.prefs.togglePin(id); com.dhruvaxtechnologies.xcosmo.alerts.Workers.replanSoon(Graph.app) }, Modifier.fillMaxWidth(), accent = X.Rose)
            } else {
                val list = watch.conjunctions[id].orEmpty()
                HudPanel(Modifier.fillMaxWidth(), accent = X.Rose) {
                    if (watch.loading) Text(t("checking"), color = X.TextDim)
                    else if (list.isEmpty()) Text(t("no_conjunctions"), color = X.TextDim, style = MaterialTheme.typography.bodyMedium)
                    list.take(10).forEach { c -> ConjunctionRow(c, id, nav) }
                    Spacer(Modifier.height(6.dp))
                    SourceChip(Sources.socrates)
                }
            }

            // ---- orbit ----
            SectionHeader(t("orbit"))
            HudPanel(Modifier.fillMaxWidth()) {
                KeyValue(t("period"), String.format(Locale.US, "%.2f min", e.periodMin))
                KeyValue(t("inclination"), Fmt.deg(e.el.inclinationDeg, 3))
                KeyValue(t("perigee"), Fmt.km(e.perigeeKm))
                KeyValue(t("apogee"), Fmt.km(e.apogeeKm))
                KeyValue(t("eccentricity"), String.format(Locale.US, "%.6f", e.el.eccentricity))
                KeyValue("RAAN", Fmt.deg(e.el.raanDeg, 3))
                KeyValue(t("arg_perigee"), Fmt.deg(e.el.argPerigeeDeg, 3))
                KeyValue(t("mean_motion"), String.format(Locale.US, "%.8f rev/d", e.el.meanMotionRevPerDay))
                KeyValue("B*", String.format(Locale.US, "%.4e", e.el.bstar))
                KeyValue(t("element_epoch"), Fmt.dateTime(Astro.millisFromJd(e.el.epochJd)))
                KeyValue(t("data_age"), Fmt.duration((e.epochAgeDays * 86400_000).toLong()), if (e.epochAgeDays > 7) X.Amber else X.Text)
                if (e.epochAgeDays > 7) Text(t("old_elements_warning"), style = MaterialTheme.typography.bodySmall, color = X.Amber)
                Spacer(Modifier.height(6.dp))
                val ctx = androidx.compose.ui.platform.LocalContext.current
                val tle = remember(e) { com.dhruvaxtechnologies.xcosmo.orbit.Tle.lines(e.el) }
                Text(e.name + "\n" + tle.first + "\n" + tle.second, style = MaterialTheme.typography.labelSmall.copy(fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                    fontSize = androidx.compose.ui.unit.TextUnit(9f, androidx.compose.ui.unit.TextUnitType.Sp)), color = X.TextDim, softWrap = false,
                    modifier = Modifier.horizontalScroll(rememberScrollState()))
                val copied = t("hpop_copied")
                Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    com.dhruvaxtechnologies.xcosmo.ui.components.HudChip(t("copy_tle"), false, {
                        (ctx.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager)
                            .setPrimaryClip(android.content.ClipData.newPlainText("TLE", e.name + "\n" + tle.first + "\n" + tle.second))
                        android.widget.Toast.makeText(ctx, copied, android.widget.Toast.LENGTH_SHORT).show()
                    }, X.Cyan)
                }
                Spacer(Modifier.height(6.dp))
                SourceChip(if ("spacetrack" in e.groups) Sources.spaceTrack else Sources.celestrakGp)
            }

            // ---- catalogue facts ----
            SectionHeader(t("catalog_facts"))
            HudPanel(Modifier.fillMaxWidth()) {
                val s = satcat
                if (s == null && !satcatDone) Text(t("satcat_loading"), color = X.TextDim, style = MaterialTheme.typography.bodyMedium)
                else if (s == null && id >= com.dhruvaxtechnologies.xcosmo.data.CustomObjects.ID_BASE) {
                    val co = com.dhruvaxtechnologies.xcosmo.data.CustomObjects.get(id)
                    Text(t("custom_no_satcat"), color = X.TextDim, style = MaterialTheme.typography.bodyMedium)
                    if (co != null) {
                        KeyValue(t("source"), if (co.source == "state") t("from_state_vector") else "TLE")
                        co.fitRmsKm?.let { KeyValue(t("fit_quality"), String.format(java.util.Locale.US, "RMS %.3f km · max %.3f km · %.0f h", it, co.fitMaxKm ?: 0.0, co.fitSpanH ?: 0.0)) }
                        Text(co.inputText, style = MaterialTheme.typography.labelSmall.copy(fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace), color = X.TextFaint)
                    }
                }
                else if (s == null) Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Text(t("satcat_unavailable"), color = X.TextDim, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                    com.dhruvaxtechnologies.xcosmo.ui.components.HudChip(t("retry"), false, { satcatTry++ }, X.Cyan)
                }
                else {
                    KeyValue(t("owner"), s.owner)
                    KeyValue(t("object_type"), s.objectType)
                    KeyValue(t("launch_date"), s.launchDate)
                    KeyValue(t("launch_site"), s.launchSite)
                    KeyValue(t("status"), opsLabel(s.opsStatus))
                    if (s.rcs.isNotBlank()) KeyValue(t("radar_size"), s.rcs + " m²")
                    if (s.decayDate.isNotBlank()) KeyValue(t("decayed"), s.decayDate, X.Rose)
                }
                Spacer(Modifier.height(6.dp))
                SourceChip(Sources.celestrakSatcat)
            }

            // ---- more ----
            SectionHeader(t("more_on_web"))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                SourceChip(Source("CelesTrak SATCAT #$id", "https://celestrak.org/satcat/table-satcat.php?CATNR=$id"), label = "CelesTrak")
                SourceChip(Source("N2YO #$id", "https://www.n2yo.com/satellite/?s=$id"), label = "N2YO")
                SourceChip(Source("Heavens-Above #$id", "https://www.heavens-above.com/orbit.aspx?satid=$id"), label = "Heavens-Above")
                SourceChip(Source("Wikipedia", "https://en.wikipedia.org/w/index.php?search=" + java.net.URLEncoder.encode(e.name, "UTF-8")), label = "Wikipedia")
            }
            Spacer(Modifier.height(30.dp))
        }
    }
}

@Composable
fun opsLabel(code: String): String = when (code.trim()) {
    "+" -> t("ops_operational"); "-" -> t("ops_nonoperational"); "P" -> t("ops_partial"); "B" -> t("ops_backup")
    "S" -> t("ops_spare"); "X" -> t("ops_extended"); "D" -> t("ops_decayed"); "?" , "" -> t("unknown")
    else -> code
}

@Composable
fun ConjunctionRow(c: com.dhruvaxtechnologies.xcosmo.data.Conjunction, mine: Int, nav: Nav) {
    val (otherId, otherName) = c.other(mine)
    val danger = c.maxProb >= 1e-4 || c.rangeKm < 1.0
    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Row {
            Text(otherName, style = MaterialTheme.typography.titleSmall, color = X.Text, modifier = Modifier.weight(1f), maxLines = 1)
            Text("#$otherId", style = MaterialTheme.typography.labelSmall, color = X.TextDim)
        }
        Text(t("tca") + " " + Fmt.dateTime(c.tcaMs) + " · " + t("in_time", Fmt.duration(c.tcaMs - System.currentTimeMillis())),
            style = MaterialTheme.typography.bodySmall, color = X.TextDim)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(t("miss") + " " + Fmt.km(c.rangeKm), style = MaterialTheme.typography.bodySmall, color = if (c.rangeKm < 1) X.Rose else X.Amber)
            Text(t("max_prob") + " " + Fmt.prob(c.maxProb), style = MaterialTheme.typography.bodySmall, color = if (danger) X.Rose else X.TextDim)
            Text(Fmt.speed(c.relSpeedKmS), style = MaterialTheme.typography.bodySmall, color = X.TextFaint)
        }
        Text(t("open_other"), style = MaterialTheme.typography.labelSmall, color = X.Cyan,
            modifier = Modifier.padding(top = 2.dp).then(Modifier.clickableNoRipple { nav.push(Route.Sat(otherId)) }))
    }
}

fun Modifier.clickableNoRipple(onClick: () -> Unit): Modifier = this.clickable(onClick = onClick)


@Composable
private fun PayloadCard(p: com.dhruvaxtechnologies.xcosmo.data.PayloadInfo?, done: Boolean) {
    var expanded by remember(p) { mutableStateOf(false) }
    HudPanel(Modifier.fillMaxWidth(), accent = X.Violet) {
        when {
            p == null && !done -> Text(t("payload_loading"), color = X.TextDim, style = MaterialTheme.typography.bodyMedium)
            p == null -> Text(t("payload_none"), color = X.TextDim, style = MaterialTheme.typography.bodyMedium)
            else -> {
                if (p.imageUrl != null) {
                    RemoteImage(p.imageUrl, Modifier.fillMaxWidth().height(150.dp).padding(bottom = 8.dp),
                        androidx.compose.ui.layout.ContentScale.Fit)
                }
                p.headline?.takeIf { it != p.summary }?.let {
                    Text(it.replaceFirstChar { c -> c.uppercase() }, style = MaterialTheme.typography.titleSmall, color = X.Text)
                }
                Text(p.summary, style = MaterialTheme.typography.bodyMedium, color = X.TextDim,
                    maxLines = if (expanded) Int.MAX_VALUE else 6, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 4.dp).clickable { expanded = !expanded })
                if (p.summary.length > 320) Text(if (expanded) t("show_less") else t("read_more"), color = X.Cyan,
                    style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(top = 2.dp).clickable { expanded = !expanded })
                Spacer(Modifier.height(6.dp))
                p.operator?.let { KeyValue(t("operator"), it) }
                p.manufacturer?.let { KeyValue(t("manufacturer"), it) }
                p.launchVehicle?.let { KeyValue(t("launch_vehicle"), it) }
                p.massKg?.let { KeyValue(t("launch_mass"), String.format(Locale.US, "%,.0f kg", it)) }
                if (p.types.isNotEmpty()) KeyValue(t("satellite_type"), p.types.joinToString(", "))
                if (p.instruments.isNotEmpty()) {
                    Text(t("instruments"), style = MaterialTheme.typography.labelMedium, color = X.TextDim, modifier = Modifier.padding(top = 6.dp))
                    Text(p.instruments.joinToString("  ·  "), style = MaterialTheme.typography.bodySmall, color = X.Text)
                }
                if (p.family != null && p.family != p.summary) {
                    Text((p.familyName ?: "") + " — " + p.family, style = MaterialTheme.typography.bodySmall, color = X.TextFaint,
                        modifier = Modifier.padding(top = 6.dp))
                }
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (p.pageUrl != null) SourceChip(Source("Wikipedia", p.pageUrl), label = "Wikipedia")
                    if (p.sourceUrl != null) SourceChip(Source("Wikidata", p.sourceUrl), label = "Wikidata")
                    if (p.pageUrl == null && p.sourceUrl == null) SourceChip(Source("XCosmo", "https://raviiist.github.io/xcosmo/"), label = t("built_in_note"))
                }
            }
        }
    }
}
