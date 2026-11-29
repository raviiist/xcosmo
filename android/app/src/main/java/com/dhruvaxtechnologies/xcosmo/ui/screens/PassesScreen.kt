package com.dhruvaxtechnologies.xcosmo.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SatelliteAlt
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dhruvaxtechnologies.xcosmo.Graph
import com.dhruvaxtechnologies.xcosmo.data.PassItem
import com.dhruvaxtechnologies.xcosmo.data.PassQuery
import com.dhruvaxtechnologies.xcosmo.data.Sources
import com.dhruvaxtechnologies.xcosmo.i18n.t
import com.dhruvaxtechnologies.xcosmo.orbit.Astro
import com.dhruvaxtechnologies.xcosmo.orbit.ObjectKind
import com.dhruvaxtechnologies.xcosmo.orbit.OrbitClass
import com.dhruvaxtechnologies.xcosmo.ui.Fmt
import com.dhruvaxtechnologies.xcosmo.ui.Nav
import com.dhruvaxtechnologies.xcosmo.ui.Route
import com.dhruvaxtechnologies.xcosmo.ui.components.EmptyState
import com.dhruvaxtechnologies.xcosmo.ui.components.HudButton
import com.dhruvaxtechnologies.xcosmo.ui.components.HudChip
import com.dhruvaxtechnologies.xcosmo.ui.components.HudPanel
import com.dhruvaxtechnologies.xcosmo.ui.components.Loading
import com.dhruvaxtechnologies.xcosmo.ui.components.LockedCard
import com.dhruvaxtechnologies.xcosmo.ui.components.ScreenHeader
import com.dhruvaxtechnologies.xcosmo.ui.components.SectionHeader
import com.dhruvaxtechnologies.xcosmo.ui.components.SourceChip
import com.dhruvaxtechnologies.xcosmo.ui.components.TagPill
import com.dhruvaxtechnologies.xcosmo.ui.theme.Mono
import com.dhruvaxtechnologies.xcosmo.ui.theme.X
import java.util.Calendar

/** Window presets: label key → (hours before, hours after). */
private val WINDOWS = listOf(
    "w_1h" to (1.0 to 1.0), "w_6h" to (6.0 to 6.0), "w_12h" to (12.0 to 12.0),
    "w_24h" to (24.0 to 24.0), "w_next24" to (0.0 to 24.0), "w_next72" to (0.0 to 72.0),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PassesScreen(nav: Nav) {
    val p = Graph.prefs
    val place by p.place.collectAsStateWithLifecycle()
    val minEl by p.minElevation.collectAsStateWithLifecycle()
    val visibleOnly by p.visibleOnly.collectAsStateWithLifecycle()
    val state by Graph.passes.state.collectAsStateWithLifecycle()
    val catVersion by Graph.catalog.version.collectAsStateWithLifecycle()
    val unlocked by Graph.billing.unlocked.collectAsStateWithLifecycle()
    val full = unlocked || Graph.billing.trialActive
    var showPicker by remember { mutableStateOf(place == null) }
    var refMs by remember { mutableStateOf<Long?>(null) }        // null = now
    var windowKey by remember { mutableStateOf("w_12h") }
    var showDate by remember { mutableStateOf(false) }
    var showTime by remember { mutableStateOf(false) }
    var pendingDateMs by remember { mutableStateOf(0L) }
    var cls by remember { mutableStateOf(setOf(OrbitClass.LEO, OrbitClass.MEO, OrbitClass.GEO, OrbitClass.HEO)) }
    var kinds by remember { mutableStateOf(setOf(ObjectKind.PAYLOAD, ObjectKind.STATION, ObjectKind.ROCKET_BODY, ObjectKind.DEBRIS)) }
    var nameFilter by remember { mutableStateOf("") }
    var nowMs by remember { mutableStateOf(System.currentTimeMillis()) }

    val (before, after) = WINDOWS.first { it.first == windowKey }.second
    val pl = place
    LaunchedEffect(pl, refMs, windowKey, minEl, catVersion) {
        if (pl == null || Graph.catalog.size == 0) return@LaunchedEffect
        nowMs = System.currentTimeMillis()
        val ref = refMs ?: (nowMs / 60000 * 60000)
        Graph.passes.compute(PassQuery(pl.lat, pl.lon, pl.altM, pl.name, ref, before, after, minEl, catVersion))
    }

    val items = remember(state.items, visibleOnly, cls, kinds, nameFilter, full) {
        val q = nameFilter.trim().uppercase()
        state.items.filter { it.cls in cls && it.kind in kinds && (!visibleOnly || it.pass.visible || it.pass.stationary) &&
            (q.isEmpty() || it.pass.name.contains(q) || it.pass.noradId.toString() == q) &&
            (full || it.kind == ObjectKind.STATION) }
    }
    val refNow = state.query?.refMs ?: nowMs
    val nowJd = Astro.jdFromMillis(System.currentTimeMillis())
    val stationary = items.filter { it.pass.stationary }
    var showStationary by remember { mutableStateOf(false) }
    val moving = items.filter { !it.pass.stationary }
    val current = moving.filter { it.pass.aosJd <= nowJd && it.pass.losJd >= nowJd }.sortedByDescending { it.pass.maxElDeg }
    val upcoming = moving.filter { it.pass.aosJd > nowJd }.sortedBy { it.pass.aosJd }
    val earlier = moving.filter { it.pass.losJd < nowJd }.sortedByDescending { it.pass.losJd }

    Column(Modifier.fillMaxSize()) {
        ScreenHeader(t("passes_title"), pl?.let { it.label + " · " + Fmt.latLon(it.lat, it.lon) } ?: t("no_location")) {
            pl?.let { plc -> com.dhruvaxtechnologies.xcosmo.ui.export.ExportAction(t("passes_title") + " — " + plc.name, "passes-" + plc.name) {
                listOf(com.dhruvaxtechnologies.xcosmo.ui.export.Tables.passes(items.sortedBy { it.pass.aosJd }, plc.name, plc.lat, plc.lon, minEl))
            } }
            IconButton(onClick = { refMs = null; nowMs = System.currentTimeMillis() }) { Icon(Icons.Filled.Refresh, t("refresh"), tint = X.TextDim) }
            IconButton(onClick = { nav.push(Route.Stations(null)) }) { Icon(Icons.Filled.SatelliteAlt, t("ground_stations"), tint = X.TextDim) }
        }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)) {
            item {
                // ---- controls ----
                HudPanel(Modifier.fillMaxWidth(), padding = PaddingValues(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Place, null, tint = X.Cyan, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(pl?.name ?: t("choose_location"), style = MaterialTheme.typography.titleSmall, color = X.Text,
                            modifier = Modifier.weight(1f).clickable { showPicker = true }, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        TextButton(onClick = { showPicker = true }) { Text(t("change")) }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.AccessTime, null, tint = X.Violet, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(t("reference") + ": " + (refMs?.let { Fmt.dateTime(it) } ?: t("now")), style = MaterialTheme.typography.titleSmall,
                            color = X.Text, modifier = Modifier.weight(1f).clickable { showDate = true })
                        TextButton(onClick = { showDate = true }) { Text(t("pick_time")) }
                        if (refMs != null) TextButton(onClick = { refMs = null }) { Text(t("now")) }
                    }
                    Row(Modifier.horizontalScroll(rememberScrollState()).padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        WINDOWS.forEach { (k, _) -> HudChip(t(k), windowKey == k, { windowKey = k }, X.Violet) }
                    }
                    Row(Modifier.horizontalScroll(rememberScrollState()).padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Text(t("min_elevation"), style = MaterialTheme.typography.labelMedium, color = X.TextDim)
                        for (e in listOf(0, 10, 20, 30, 45)) HudChip("$e°", minEl == e, { p.setMinElevation(e) }, X.Cyan)
                    }
                    Row(Modifier.horizontalScroll(rememberScrollState()).padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        HudChip(t("visible_only"), visibleOnly, { p.setVisibleOnly(!visibleOnly) }, X.Yellow, icon = Icons.Filled.Visibility)
                        for (c in OrbitClass.values()) HudChip(c.name, c in cls, { cls = if (c in cls) cls - c else cls + c }, X.forClass(c))
                    }
                    Row(Modifier.horizontalScroll(rememberScrollState()).padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        for ((k, label) in listOf(ObjectKind.PAYLOAD to t("payloads"), ObjectKind.STATION to t("stations"),
                            ObjectKind.ROCKET_BODY to t("rocket_bodies"), ObjectKind.DEBRIS to t("debris"))) {
                            HudChip(label, k in kinds, { kinds = if (k in kinds) kinds - k else kinds + k }, X.forKind(k, OrbitClass.LEO))
                        }
                    }
                    OutlinedTextField(nameFilter, { nameFilter = it }, Modifier.fillMaxWidth().padding(top = 8.dp), singleLine = true,
                        label = { Text(t("filter_by_name")) }, colors = xFieldColors())
                }
            }
            if (!full) item { Spacer(Modifier.height(10.dp)); LockedCard(t("lock_passes"), { nav.push(Route.Unlock) }) }
            when {
                pl == null -> item { EmptyState(t("no_location"), t("no_location_text")) { HudButton(t("choose_location"), { showPicker = true }) } }
                Graph.catalog.size == 0 -> item { Loading(t("downloading_orbits")) }
                state.running -> item { Loading(t("computing_passes", state.objectsScanned.toString()), state.progress) }
                else -> {
                    item {
                        Spacer(Modifier.height(10.dp))
                        Timeline(items, state.query?.refMs ?: refNow, before, after)
                        Text(t("passes_summary", moving.size.toString(), earlier.size.toString(), current.size.toString(), upcoming.size.toString()) +
                            if (stationary.isNotEmpty()) " · " + t("always_above_count", stationary.size.toString()) else "",
                            style = MaterialTheme.typography.bodySmall, color = X.TextDim, modifier = Modifier.padding(top = 6.dp))
                        Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            SourceChip(Sources.celestrakGp); SourceChip(Sources.sgp4, label = t("computed_on_phone"))
                        }
                    }
                    if (current.isNotEmpty()) {
                        item { SectionHeader(t("overhead_now") + " · ${current.size}", accent = X.Lime) }
                        items(current.take(400), key = { "c" + it.pass.noradId + it.pass.aosJd }) { PassRow(it, nav) }
                    }
                    if (upcoming.isNotEmpty()) {
                        item { SectionHeader(t("upcoming") + " · ${upcoming.size}") }
                        items(upcoming.take(1500), key = { "u" + it.pass.noradId + it.pass.aosJd }) { PassRow(it, nav) }
                    }
                    if (earlier.isNotEmpty()) {
                        item { SectionHeader(t("already_passed") + " · ${earlier.size}", accent = X.TextDim) }
                        items(earlier.take(1500), key = { "e" + it.pass.noradId + it.pass.aosJd }) { PassRow(it, nav) }
                    }
                    if (stationary.isNotEmpty()) {
                        item {
                            SectionHeader(t("always_above_section") + " · ${stationary.size}", accent = X.Violet) {
                                TextButton(onClick = { showStationary = !showStationary }) { Text(if (showStationary) t("hide") else t("show")) }
                            }
                            Text(t("always_above_hint"), style = MaterialTheme.typography.bodySmall, color = X.TextDim)
                        }
                        if (showStationary) items(stationary.sortedByDescending { it.pass.maxElDeg }, key = { "s" + it.pass.noradId }) { PassRow(it, nav) }
                    }
                    if (items.isEmpty()) item { EmptyState(t("no_passes"), t("no_passes_text")) }
                }
            }
            item { Spacer(Modifier.height(30.dp)) }
        }
    }

    if (showPicker) LocationPickerDialog(onDismiss = { showPicker = false }) { picked ->
        p.setPlace(picked); showPicker = false
        com.dhruvaxtechnologies.xcosmo.alerts.Workers.replanSoon(Graph.app)
    }
    if (showDate) {
        val ds = rememberDatePickerState(initialSelectedDateMillis = refMs ?: System.currentTimeMillis())
        DatePickerDialog(onDismissRequest = { showDate = false },
            confirmButton = { TextButton(onClick = { pendingDateMs = ds.selectedDateMillis ?: System.currentTimeMillis(); showDate = false; showTime = true }) { Text(t("next")) } },
            dismissButton = { TextButton(onClick = { showDate = false }) { Text(t("cancel")) } }) { DatePicker(ds) }
    }
    if (showTime) {
        val cal = Calendar.getInstance().apply { timeInMillis = refMs ?: System.currentTimeMillis() }
        val ts = rememberTimePickerState(cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE), Graph.prefs.use24h.value)
        androidx.compose.material3.AlertDialog(onDismissRequest = { showTime = false }, containerColor = X.Panel,
            confirmButton = {
                TextButton(onClick = {
                    // DatePicker returns UTC midnight of the chosen day; combine with local wall-clock time
                    val d = Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC")).apply { timeInMillis = pendingDateMs }
                    val local = Calendar.getInstance().apply {
                        set(d.get(Calendar.YEAR), d.get(Calendar.MONTH), d.get(Calendar.DAY_OF_MONTH), ts.hour, ts.minute, 0)
                        set(Calendar.MILLISECOND, 0)
                    }
                    refMs = local.timeInMillis; showTime = false
                }) { Text(t("ok")) }
            },
            dismissButton = { TextButton(onClick = { showTime = false }) { Text(t("cancel")) } },
            text = { TimePicker(ts) })
    }
}

/** Histogram of passes per hour across the window, with a "now" / reference marker. */
@Composable
private fun Timeline(items: List<PassItem>, refMs: Long, before: Double, after: Double) {
    val startMs = refMs - (before * 3600_000).toLong()
    val endMs = refMs + (after * 3600_000).toLong()
    val buckets = ((before + after)).toInt().coerceIn(2, 72)
    val counts = IntArray(buckets)
    val vis = IntArray(buckets)
    for (it in items) {
        val tms = Astro.millisFromJd(it.pass.tcaJd)
        val b = (((tms - startMs).toDouble() / (endMs - startMs)) * buckets).toInt()
        if (b in 0 until buckets) { counts[b]++; if (it.pass.visible) vis[b]++ }
    }
    val max = (counts.maxOrNull() ?: 1).coerceAtLeast(1)
    HudPanel(Modifier.fillMaxWidth(), accent = X.Violet, padding = PaddingValues(10.dp)) {
        Row {
            Text(Fmt.dateTime(startMs), style = MaterialTheme.typography.labelSmall, color = X.TextDim, modifier = Modifier.weight(1f))
            Text(Fmt.dateTime(endMs), style = MaterialTheme.typography.labelSmall, color = X.TextDim)
        }
        Canvas(Modifier.fillMaxWidth().height(70.dp).padding(top = 4.dp)) {
            val w = size.width / buckets
            for (i in 0 until buckets) {
                val h = counts[i] / max.toFloat() * size.height
                drawRect(X.Cyan.copy(alpha = 0.55f), Offset(i * w + 1, size.height - h), Size(w - 2, h))
                val hv = vis[i] / max.toFloat() * size.height
                if (hv > 0) drawRect(X.Yellow, Offset(i * w + 1, size.height - hv), Size(w - 2, hv))
            }
            val nowX = ((System.currentTimeMillis() - startMs).toFloat() / (endMs - startMs)) * size.width
            if (nowX in 0f..size.width) drawLine(X.Lime, Offset(nowX, 0f), Offset(nowX, size.height), 3f)
            val refX = ((refMs - startMs).toFloat() / (endMs - startMs)) * size.width
            drawLine(X.Violet, Offset(refX, 0f), Offset(refX, size.height), 2f)
        }
        Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Legend(X.Cyan, t("passes_per_hour")); Legend(X.Yellow, t("visible")); Legend(X.Lime, t("now")); Legend(X.Violet, t("reference"))
        }
    }
}

@Composable
private fun Legend(c: Color, s: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(8.dp).padding(0.dp)) { Canvas(Modifier.fillMaxSize()) { drawRect(c) } }
        Spacer(Modifier.width(4.dp))
        Text(s, style = MaterialTheme.typography.labelSmall, color = X.TextDim)
    }
}

@Composable
fun PassRow(it: PassItem, nav: Nav) {
    val ps = it.pass
    val color = X.forKind(it.kind, it.cls)
    val aos = Astro.millisFromJd(ps.aosJd); val los = Astro.millisFromJd(ps.losJd)
    Row(Modifier.fillMaxWidth().clickable { nav.push(Route.PassDetail(ps)) }.padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
        // elevation gauge
        Canvas(Modifier.size(34.dp)) {
            drawArc(X.Line, 180f, 180f, false, style = androidx.compose.ui.graphics.drawscope.Stroke(5f))
            drawArc(color, 180f, (ps.maxElDeg.coerceIn(0.0, 90.0) / 90.0 * 180).toFloat(), false, style = androidx.compose.ui.graphics.drawscope.Stroke(5f))
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(ps.name, style = MaterialTheme.typography.titleSmall, color = X.Text, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                if (ps.visible) { Spacer(Modifier.width(6.dp)); TagPill(t("visible"), X.Yellow) }
            }
            val line = if (ps.stationary) t("always_up", Fmt.deg(ps.maxElDeg), Astro.compass(ps.tcaAz))
            else "${Fmt.time(aos)} → ${Fmt.time(los)} · ${Astro.compass(ps.aosAz)}→${Astro.compass(ps.losAz)} · ${Fmt.duration(los - aos)}"
            Text(line, style = MaterialTheme.typography.labelSmall.copy(fontFamily = Mono), color = X.TextDim, maxLines = 1)
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(Fmt.deg(ps.maxElDeg), style = MaterialTheme.typography.titleSmall.copy(fontFamily = Mono), color = color)
            Text(Fmt.date(Astro.millisFromJd(ps.tcaJd)), style = MaterialTheme.typography.labelSmall, color = X.TextFaint)
        }
    }
}
