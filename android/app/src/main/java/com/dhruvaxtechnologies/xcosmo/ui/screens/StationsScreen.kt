package com.dhruvaxtechnologies.xcosmo.ui.screens

import android.content.Intent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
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

/** Pass schedule of one satellite (or all pinned ones) over chosen ground stations. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StationsScreen(nav: Nav, satIdArg: Int?) {
    val ctx = LocalContext.current
    val p = Graph.prefs
    val selected by p.selectedStations.collectAsStateWithLifecycle()
    val custom by p.customStations.collectAsStateWithLifecycle()
    val pins by p.pins.collectAsStateWithLifecycle()
    val unlocked by Graph.billing.unlocked.collectAsStateWithLifecycle()
    val full = unlocked || Graph.billing.trialActive
    val candidates = remember(pins, satIdArg) { (listOfNotNull(satIdArg) + pins + listOf(25544)).distinct().mapNotNull { Graph.catalog.get(it) } }
    var satId by remember { mutableStateOf(satIdArg ?: candidates.firstOrNull()?.id) }
    var hours by remember { mutableStateOf(24) }
    var minEl by remember { mutableStateOf(5) }
    var result by remember { mutableStateOf<List<StationPass>?>(null) }
    var addStation by remember { mutableStateOf(false) }
    var namingPlace by remember { mutableStateOf<Place?>(null) }
    val stations = (custom + Places.allPresetStations).distinctBy { it.name }
    val chosen = stations.filter { it.name in selected }

    LaunchedEffect(satId, selected, hours, minEl, custom) {
        val e = satId?.let { Graph.catalog.get(it) } ?: return@LaunchedEffect
        result = null
        result = withContext(Dispatchers.Default) {
            val s = Astro.jdFromMillis(System.currentTimeMillis())
            chosen.flatMap { st ->
                PassFinder.passes(e.el, Observer(st.lat, st.lon, st.altM / 1000), s, s + hours / 24.0, minEl.toDouble()).map { StationPass(st, it) }
            }.sortedBy { it.pass.aosJd }
        }
    }

    Column(Modifier.fillMaxSize()) {
        ScreenHeader(t("stations_title"), satId?.let { Graph.catalog.get(it)?.name } ?: "", onBack = { nav.pop() }) {
            IconButton(onClick = {
                val r = result ?: return@IconButton
                val name = satId?.let { Graph.catalog.get(it)?.name } ?: ""
                val csv = buildString {
                    append("Satellite,Station,AOS (UTC),TCA (UTC),LOS (UTC),Max elevation (deg),AOS az,LOS az,Duration (min)\n")
                    r.forEach { sp ->
                        fun u(jd: Double) = java.time.Instant.ofEpochMilli(Astro.millisFromJd(jd)).toString()
                        append("\"$name\",\"${sp.station.name}\",${u(sp.pass.aosJd)},${u(sp.pass.tcaJd)},${u(sp.pass.losJd)},")
                        append(String.format(java.util.Locale.US, "%.1f,%.0f,%.0f,%.1f\n", sp.pass.maxElDeg, sp.pass.aosAz, sp.pass.losAz, sp.pass.durationMin))
                    }
                    append("\nComputed by XCosmo with SGP4 from CelesTrak GP data. Station coordinates are approximate.\n")
                }
                ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain")
                    .putExtra(Intent.EXTRA_SUBJECT, "Pass schedule — $name").putExtra(Intent.EXTRA_TEXT, csv), null))
            }) { Icon(Icons.Filled.Share, t("share"), tint = X.TextDim) }
        }
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 14.dp)) {
            if (!full) { LockedCard(t("lock_stations"), { nav.push(com.dhruvaxtechnologies.xcosmo.ui.Route.Unlock) }); return@Column }
            SectionHeader(t("satellite"))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                candidates.forEach { e -> HudChip(e.name, satId == e.id, { satId = e.id }, X.forKind(e.kind, e.cls)) }
            }
            Text(t("stations_pick_hint"), style = MaterialTheme.typography.bodySmall, color = X.TextFaint, modifier = Modifier.padding(top = 4.dp))
            SectionHeader(t("ground_stations")) {
                IconButton(onClick = { addStation = true }) { Icon(Icons.Filled.Add, t("add_station"), tint = X.Cyan) }
            }
            Text(t("indian_network"), style = MaterialTheme.typography.labelSmall, color = X.TextFaint)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(vertical = 6.dp)) {
                Places.indianStations.forEach { st -> HudChip(st.name, st.name in selected, { p.setSelectedStations(if (st.name in selected) selected - st.name else selected + st.name) }, X.Cyan) }
            }
            Text(t("foreign_network"), style = MaterialTheme.typography.labelSmall, color = X.TextFaint)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(vertical = 6.dp)) {
                Places.foreignStations.forEach { st -> HudChip(st.name, st.name in selected, { p.setSelectedStations(if (st.name in selected) selected - st.name else selected + st.name) }, X.Violet) }
            }
            if (custom.isNotEmpty()) {
                Text(t("my_stations"), style = MaterialTheme.typography.labelSmall, color = X.TextFaint)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(vertical = 6.dp)) {
                    custom.forEach { st -> HudChip(st.name, st.name in selected, { p.setSelectedStations(if (st.name in selected) selected - st.name else selected + st.name) }, X.Amber) }
                }
            }
            Text(t("stations_approx"), style = MaterialTheme.typography.bodySmall, color = X.TextFaint)
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (h in listOf(12, 24, 48, 72, 168)) HudChip(if (h < 48) "${h} h" else "${h / 24} d", hours == h, { hours = h }, X.Violet)
                for (e in listOf(0, 5, 10)) HudChip("≥$e°", minEl == e, { minEl = e }, X.Cyan)
            }
            SectionHeader(t("schedule"))
            val r = result
            when {
                satId == null -> EmptyState(t("pick_satellite"), t("pick_satellite_text"))
                chosen.isEmpty() -> EmptyState(t("pick_station"), t("pick_station_text"))
                r == null -> Loading(t("computing"))
                r.isEmpty() -> EmptyState(t("no_passes"), t("no_station_passes"))
                else -> {
                    Gantt(chosen, r, hours)
                    Spacer(Modifier.height(10.dp))
                    HudPanel(Modifier.fillMaxWidth()) {
                        Row {
                            Text(t("station"), style = MaterialTheme.typography.labelSmall, color = X.TextFaint, modifier = Modifier.weight(1.3f))
                            Text("AOS → LOS", style = MaterialTheme.typography.labelSmall, color = X.TextFaint, modifier = Modifier.weight(1.4f))
                            Text(t("max"), style = MaterialTheme.typography.labelSmall, color = X.TextFaint, modifier = Modifier.weight(0.5f))
                        }
                        r.forEach { sp ->
                            val aos = Astro.millisFromJd(sp.pass.aosJd); val los = Astro.millisFromJd(sp.pass.losJd)
                            Row(Modifier.padding(vertical = 3.dp)) {
                                Text(sp.station.name, style = MaterialTheme.typography.bodySmall, color = X.Text, modifier = Modifier.weight(1.3f), maxLines = 1)
                                Text(Fmt.date(aos).substringAfter(' ') + " " + Fmt.time(aos) + "→" + Fmt.time(los) + " (" + Fmt.minSec(((los - aos) / 1000)) + ")",
                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = Mono), color = X.TextDim, modifier = Modifier.weight(1.4f), maxLines = 1)
                                Text(Fmt.deg(sp.pass.maxElDeg), style = MaterialTheme.typography.bodySmall.copy(fontFamily = Mono),
                                    color = if (sp.pass.maxElDeg > 30) X.Lime else X.Amber, modifier = Modifier.weight(0.5f))
                            }
                        }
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
}

/** One row per station, bars for passes across the window. */
@Composable
private fun Gantt(stations: List<Place>, passes: List<StationPass>, hours: Int) {
    val tm = rememberTextMeasurer()
    val style = TextStyle(color = X.TextDim, fontSize = 10.sp, fontFamily = Mono)
    val start = System.currentTimeMillis()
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
                    val c = if (sp.pass.maxElDeg > 30) X.Lime else if (sp.pass.maxElDeg > 10) X.Cyan else X.Amber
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
