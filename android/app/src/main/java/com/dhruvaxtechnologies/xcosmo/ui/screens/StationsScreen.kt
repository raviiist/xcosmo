package com.dhruvaxtechnologies.xcosmo.ui.screens

import android.content.Intent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.ui.Alignment
import androidx.compose.material.icons.filled.Delete
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dhruvaxtechnologies.xcosmo.Graph
import com.dhruvaxtechnologies.xcosmo.data.Place
import com.dhruvaxtechnologies.xcosmo.data.Places
import com.dhruvaxtechnologies.xcosmo.i18n.t
import com.dhruvaxtechnologies.xcosmo.orbit.Astro
import com.dhruvaxtechnologies.xcosmo.orbit.Observer
import com.dhruvaxtechnologies.xcosmo.orbit.Pass
import com.dhruvaxtechnologies.xcosmo.orbit.PassFinder
import com.dhruvaxtechnologies.xcosmo.ui.Fmt
import com.dhruvaxtechnologies.xcosmo.ui.Nav
import com.dhruvaxtechnologies.xcosmo.ui.components.EmptyState
import com.dhruvaxtechnologies.xcosmo.ui.components.HudChip
import com.dhruvaxtechnologies.xcosmo.ui.components.HudPanel
import com.dhruvaxtechnologies.xcosmo.ui.components.Loading
import com.dhruvaxtechnologies.xcosmo.ui.components.LockedCard
import com.dhruvaxtechnologies.xcosmo.ui.components.ScreenHeader
import com.dhruvaxtechnologies.xcosmo.ui.components.SectionHeader
import com.dhruvaxtechnologies.xcosmo.ui.components.SourceChip
import com.dhruvaxtechnologies.xcosmo.ui.theme.Mono
import com.dhruvaxtechnologies.xcosmo.ui.theme.X
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private data class StationPass(val station: Place, val pass: Pass)

private val SAT_COLORS = listOf(X.Cyan, X.Lime, X.Amber, X.Violet, X.Rose, X.Yellow)

/** Pass schedules of one or many satellites (catalogue or "My objects") over any number of locations. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StationsScreen(nav: Nav, satIdArg: Int?) {
    val ctx = LocalContext.current
    val p = Graph.prefs
    val selected by p.selectedStations.collectAsStateWithLifecycle()
    val custom by p.customStations.collectAsStateWithLifecycle()
    val pins by p.pins.collectAsStateWithLifecycle()
    val myObjs by com.dhruvaxtechnologies.xcosmo.data.CustomObjects.objects.collectAsStateWithLifecycle()
    val catVersion by Graph.catalog.version.collectAsStateWithLifecycle()
    val unlocked by Graph.billing.unlocked.collectAsStateWithLifecycle()
    val full = unlocked || Graph.billing.trialActive
    // satellites: preselection from "My objects", the satellite page, or the first pinned object
    var sats by remember {
        mutableStateOf(nav.stationSats?.also { nav.stationSats = null } ?: listOfNotNull(satIdArg ?: pins.firstOrNull() ?: 25544))
    }
    var extra by remember { mutableStateOf(listOf<Int>()) }
    val candidates = remember(pins, satIdArg, myObjs, extra, sats, catVersion) {
        (sats + listOfNotNull(satIdArg) + extra + pins + myObjs.map { it.id } + listOf(25544)).distinct().mapNotNull { Graph.catalog.get(it) }
    }
    var query by remember { mutableStateOf("") }
    var hours by remember { mutableStateOf(24) }
    var minEl by remember { mutableStateOf(5) }
    var startText by remember { mutableStateOf("") }
    val startMs = remember(startText) { if (startText.isBlank()) null else com.dhruvaxtechnologies.xcosmo.data.Epochs.parse(startText) }
    var result by remember { mutableStateOf<List<StationPass>?>(null) }
    var addStation by remember { mutableStateOf(false) }
    var addMany by remember { mutableStateOf(false) }
    var manage by remember { mutableStateOf(false) }
    var namingPlace by remember { mutableStateOf<Place?>(null) }
    val stations = (custom + Places.allPresetStations).distinctBy { it.name }
    val chosen = stations.filter { it.name in selected }
    val t0 = startMs ?: remember(sats, selected, hours, minEl, custom) { System.currentTimeMillis() }

    LaunchedEffect(sats, selected, hours, minEl, custom, startMs, catVersion) {
        val es = sats.mapNotNull { Graph.catalog.get(it) }
        if (es.isEmpty()) { result = emptyList(); return@LaunchedEffect }
        result = null
        result = withContext(Dispatchers.Default) {
            val s = Astro.jdFromMillis(t0)
            es.flatMap { e ->
                chosen.flatMap { st ->
                    PassFinder.passes(e.el, Observer(st.lat, st.lon, st.altM / 1000), s, s + hours / 24.0, minEl.toDouble()).map { StationPass(st, it) }
                }
            }.sortedBy { it.pass.aosJd }
        }
    }

    val satNames = sats.mapNotNull { Graph.catalog.get(it)?.name }
    Column(Modifier.fillMaxSize()) {
        ScreenHeader(t("stations_title"), if (satNames.size <= 2) satNames.joinToString(", ") else t("n_satellites", satNames.size.toString()), onBack = { nav.pop() }) {
            com.dhruvaxtechnologies.xcosmo.ui.export.ExportAction(t("stations_title") + " — " + satNames.joinToString(", ").take(80), "schedule-" + (satNames.firstOrNull() ?: "")) {
                listOf(com.dhruvaxtechnologies.xcosmo.ui.export.Tables.stationPasses(result.orEmpty().map { it.station.name to it.pass }, hours, minEl),
                    com.dhruvaxtechnologies.xcosmo.ui.export.Sheet("Locations", listOf("Name", "Latitude", "Longitude", "Altitude (m)", "Country"),
                        chosen.map { listOf(it.name, it.lat, it.lon, it.altM, it.country) }))
            }
        }
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 14.dp)) {
            if (!full) { LockedCard(t("lock_stations"), { nav.push(com.dhruvaxtechnologies.xcosmo.ui.Route.Unlock) }); return@Column }
            SectionHeader(t("satellites_pick") + " · ${sats.size}")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                candidates.forEach { e ->
                    HudChip(e.name, e.id in sats, { sats = if (e.id in sats) sats - e.id else sats + e.id }, X.forKind(e.kind, e.cls))
                }
            }
            // add any satellite by name / NORAD number
            OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth().padding(top = 6.dp), singleLine = true,
                placeholder = { Text(t("add_satellite_search")) }, colors = xFieldColors())
            if (query.length >= 2) {
                val hits = remember(query, catVersion) { Graph.catalog.search(query, 8, null) }
                hits.forEach { e ->
                    Text("+ " + e.name + "  #" + e.id, style = MaterialTheme.typography.bodyMedium, color = X.Cyan,
                        modifier = Modifier.fillMaxWidth().clickable { extra = extra + e.id; sats = (sats + e.id).distinct(); query = "" }.padding(vertical = 6.dp))
                }
            }
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (myObjs.isNotEmpty()) HudChip(t("all_my_objects"), false, { sats = (sats + myObjs.map { it.id }).distinct() }, X.Rose)
                if (pins.isNotEmpty()) HudChip(t("all_pinned"), false, { sats = (sats + pins).distinct() }, X.Yellow)
                if (sats.isNotEmpty()) HudChip(t("clear"), false, { sats = emptyList() }, X.TextDim)
            }

            SectionHeader(t("ground_stations") + " · ${chosen.size}") {
                IconButton(onClick = { addStation = true }) { Icon(Icons.Filled.Add, t("add_station"), tint = X.Cyan) }
            }
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                HudChip(t("add_many_locations"), false, { addMany = true }, X.Lime)
                HudChip(t("select_all"), false, { p.setSelectedStations(stations.map { it.name }.toSet()) }, X.Cyan)
                HudChip(t("select_none"), false, { p.setSelectedStations(emptySet()) }, X.TextDim)
                if (custom.isNotEmpty()) HudChip(t("manage_my_stations"), manage, { manage = !manage }, X.Amber)
            }
            if (custom.isNotEmpty()) {
                Text(t("my_stations"), style = MaterialTheme.typography.labelSmall, color = X.TextFaint, modifier = Modifier.padding(top = 6.dp))
                if (manage) custom.forEach { st ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(st.name + String.format(java.util.Locale.US, "  (%.4f, %.4f)", st.lat, st.lon), style = MaterialTheme.typography.bodySmall, color = X.Text, modifier = Modifier.weight(1f))
                        IconButton(onClick = { p.removeCustomStation(st.name) }) { Icon(Icons.Filled.Delete, t("remove"), tint = X.Rose) }
                    }
                } else FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(vertical = 6.dp)) {
                    custom.forEach { st -> HudChip(st.name, st.name in selected, { p.setSelectedStations(if (st.name in selected) selected - st.name else selected + st.name) }, X.Amber) }
                }
            }
            Text(t("indian_network"), style = MaterialTheme.typography.labelSmall, color = X.TextFaint)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(vertical = 6.dp)) {
                Places.indianStations.forEach { st -> HudChip(st.name, st.name in selected, { p.setSelectedStations(if (st.name in selected) selected - st.name else selected + st.name) }, X.Cyan) }
            }
            Text(t("foreign_network"), style = MaterialTheme.typography.labelSmall, color = X.TextFaint)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(vertical = 6.dp)) {
                Places.foreignStations.forEach { st -> HudChip(st.name, st.name in selected, { p.setSelectedStations(if (st.name in selected) selected - st.name else selected + st.name) }, X.Violet) }
            }
            Text(t("stations_approx"), style = MaterialTheme.typography.bodySmall, color = X.TextFaint)

            SectionHeader(t("time_window"), accent = X.Violet)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (h in listOf(6, 12, 24, 48, 72, 168, 336)) HudChip(if (h < 48) "${h} h" else "${h / 24} d", hours == h, { hours = h }, X.Violet)
            }
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (e in listOf(0, 5, 10, 20)) HudChip("≥$e°", minEl == e, { minEl = e }, X.Cyan)
            }
            OutlinedTextField(startText, { startText = it }, Modifier.fillMaxWidth().padding(top = 6.dp), singleLine = true,
                label = { Text(t("start_utc")) }, placeholder = { Text(t("start_now_hint")) },
                isError = startText.isNotBlank() && startMs == null, colors = xFieldColors())

            SectionHeader(t("schedule") + (result?.let { " · ${it.size}" } ?: ""))
            val r = result
            when {
                sats.isEmpty() -> EmptyState(t("pick_satellite"), t("pick_satellite_text"))
                chosen.isEmpty() -> EmptyState(t("pick_station"), t("pick_station_text"))
                r == null -> Loading(t("computing"))
                r.isEmpty() -> EmptyState(t("no_passes"), t("no_station_passes"))
                else -> {
                    val colorOf = sats.withIndex().associate { (i, id) -> (Graph.catalog.get(id)?.name ?: "") to SAT_COLORS[i % SAT_COLORS.size] }
                    if (sats.size > 1) FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        colorOf.forEach { (n, c) -> Text("■ $n", style = MaterialTheme.typography.labelSmall, color = c) }
                    }
                    Gantt(chosen, r, hours, t0, if (sats.size > 1) colorOf else null)
                    Spacer(Modifier.height(10.dp))
                    HudPanel(Modifier.fillMaxWidth()) {
                        Row {
                            Text(t("station"), style = MaterialTheme.typography.labelSmall, color = X.TextFaint, modifier = Modifier.weight(1.3f))
                            Text("AOS → LOS", style = MaterialTheme.typography.labelSmall, color = X.TextFaint, modifier = Modifier.weight(1.4f))
                            Text(t("max"), style = MaterialTheme.typography.labelSmall, color = X.TextFaint, modifier = Modifier.weight(0.5f))
                        }
                        r.take(400).forEach { sp ->
                            val aos = Astro.millisFromJd(sp.pass.aosJd); val los = Astro.millisFromJd(sp.pass.losJd)
                            Column(Modifier.padding(vertical = 3.dp)) {
                                if (sats.size > 1) Text(sp.pass.name, style = MaterialTheme.typography.labelSmall, color = colorOf[sp.pass.name] ?: X.Cyan, maxLines = 1)
                                Row {
                                    Text(sp.station.name, style = MaterialTheme.typography.bodySmall, color = X.Text, modifier = Modifier.weight(1.3f), maxLines = 1)
                                    Text(Fmt.date(aos).substringAfter(' ') + " " + Fmt.time(aos) + "→" + Fmt.time(los) + " (" + Fmt.minSec(((los - aos) / 1000)) + ")",
                                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = Mono), color = X.TextDim, modifier = Modifier.weight(1.4f), maxLines = 1)
                                    Text(Fmt.deg(sp.pass.maxElDeg), style = MaterialTheme.typography.bodySmall.copy(fontFamily = Mono),
                                        color = if (sp.pass.maxElDeg > 30) X.Lime else X.Amber, modifier = Modifier.weight(0.5f))
                                }
                            }
                        }
                        if (r.size > 400) Text(t("more_in_export", (r.size - 400).toString()), style = MaterialTheme.typography.labelSmall, color = X.TextFaint)
                        Spacer(Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            SourceChip(com.dhruvaxtechnologies.xcosmo.data.Sources.sgp4, label = t("computed_on_phone"))
                            SourceChip(com.dhruvaxtechnologies.xcosmo.data.Sources.celestrakGp)
                        }
                    }
                }
            }
            Spacer(Modifier.height(30.dp))
        }
    }

    if (addStation) LocationPickerDialog(onDismiss = { addStation = false }, includeStations = false) { pl -> addStation = false; namingPlace = pl }
    namingPlace?.let { pl ->
        var name by remember(pl) { mutableStateOf(pl.name.take(30)) }
        AlertDialog(onDismissRequest = { namingPlace = null }, containerColor = X.Panel,
            title = { Text(t("station_name")) },
            text = { OutlinedTextField(name, { name = it }, singleLine = true, colors = xFieldColors()) },
            confirmButton = { TextButton(onClick = {
                val st = pl.copy(name = name.trim().ifBlank { pl.name }, kind = "station")
                p.addCustomStation(st); p.setSelectedStations(selected + st.name); namingPlace = null
            }) { Text(t("save")) } },
            dismissButton = { TextButton(onClick = { namingPlace = null }) { Text(t("cancel")) } })
    }
    if (addMany) {
        var txt by remember { mutableStateOf("") }
        var err by remember { mutableStateOf<String?>(null) }
        val sBad = t("locations_bad")
        AlertDialog(onDismissRequest = { addMany = false }, containerColor = X.Panel,
            title = { Text(t("add_many_locations")) },
            text = {
                Column {
                    Text(t("add_many_hint"), style = MaterialTheme.typography.bodySmall, color = X.TextDim)
                    OutlinedTextField(txt, { txt = it }, Modifier.fillMaxWidth().heightIn(min = 140.dp).padding(top = 6.dp),
                        placeholder = { Text("Bengaluru, 12.97, 77.59, 900\nSvalbard, 78.23, 15.41\nKourou, 5.25, -52.80", style = MaterialTheme.typography.labelSmall.copy(fontFamily = Mono)) },
                        textStyle = MaterialTheme.typography.labelSmall.copy(fontFamily = Mono), colors = xFieldColors())
                    err?.let { Text(it, color = X.Rose, style = MaterialTheme.typography.bodySmall) }
                }
            },
            confirmButton = { TextButton(onClick = {
                val parsed = parseLocations(txt)
                if (parsed.isEmpty()) { err = sBad; return@TextButton }
                parsed.forEach { p.addCustomStation(it) }
                p.setSelectedStations(selected + parsed.map { it.name })
                addMany = false
            }) { Text(t("save")) } },
            dismissButton = { TextButton(onClick = { addMany = false }) { Text(t("cancel")) } })
    }
}

/** "name, lat, lon[, alt m]" per line (also "lat, lon" alone, ° and N/S/E/W allowed). */
private fun parseLocations(text: String): List<Place> = text.lines().mapIndexedNotNull { i, raw ->
    val line = raw.trim()
    if (line.isEmpty() || line.startsWith("#")) return@mapIndexedNotNull null
    val tok = line.split(Regex("\\s*[,;\\t]\\s*")).map { it.trim() }.filter { it.isNotEmpty() }
    fun num(s: String): Double? {
        val m = Regex("^(-?\\d+(?:\\.\\d+)?)\\s*°?\\s*([NSEWnsew])?$").find(s) ?: return null
        var v = m.groupValues[1].toDouble(); if (m.groupValues[2].uppercase() in setOf("S", "W")) v = -v; return v
    }
    val nameFirst = num(tok.getOrElse(0) { "" }) == null
    val name = if (nameFirst) tok[0] else "Location ${i + 1}"
    val rest = if (nameFirst) tok.drop(1) else tok
    val lat = rest.getOrNull(0)?.let(::num) ?: return@mapIndexedNotNull null
    val lon = rest.getOrNull(1)?.let(::num) ?: return@mapIndexedNotNull null
    if (lat !in -90.0..90.0 || lon !in -180.0..180.0) return@mapIndexedNotNull null
    val alt = rest.getOrNull(2)?.let(::num) ?: 0.0
    Place(name.take(40), lat, lon, alt, "", "station")
}

/** One row per station, bars for passes across the window. */
@Composable
private fun Gantt(stations: List<Place>, passes: List<StationPass>, hours: Int, startMs: Long, colors: Map<String, androidx.compose.ui.graphics.Color>?) {
    val tm = rememberTextMeasurer()
    val style = TextStyle(color = X.TextDim, fontSize = 10.sp, fontFamily = Mono)
    val start = startMs
    val end = start + hours * 3600_000L
    HudPanel(Modifier.fillMaxWidth(), accent = X.Violet) {
        Canvas(Modifier.fillMaxWidth().height((stations.size * 26 + 20).dp)) {
            val labelW = size.width * 0.28f
            val w = size.width - labelW
            val rowH = 26.dp.toPx()
            stations.forEachIndexed { i, st ->
                val y = i * rowH
                drawText(tm.measure(st.name.take(16), style), topLeft = Offset(0f, y + 6f))
                drawLine(X.Line, Offset(labelW, y + rowH / 2), Offset(size.width, y + rowH / 2), 1f)
                passes.filter { it.station.name == st.name }.forEach { sp ->
                    val a = Astro.millisFromJd(sp.pass.aosJd); val b = Astro.millisFromJd(sp.pass.losJd)
                    val x0 = labelW + ((a - start).toFloat() / (end - start)) * w
                    val x1 = labelW + ((b - start).toFloat() / (end - start)) * w
                    val c = colors?.get(sp.pass.name) ?: if (sp.pass.maxElDeg > 30) X.Lime else if (sp.pass.maxElDeg > 10) X.Cyan else X.Amber
                    drawRect(c, Offset(x0, y + 5f), Size((x1 - x0).coerceAtLeast(3f), rowH - 10f))
                }
            }
            // hour ticks
            val step = if (hours <= 24) 3 else if (hours <= 72) 12 else 24
            var h = 0
            while (h <= hours) {
                val x = labelW + h / hours.toFloat() * w
                drawLine(X.Line, Offset(x, 0f), Offset(x, stations.size * rowH), 1f)
                drawText(tm.measure(Fmt.time(start + h * 3600_000L), style), topLeft = Offset((x - 14f).coerceAtMost(size.width - 40f), stations.size * rowH + 2f))
                h += step
            }
        }
    }
}
