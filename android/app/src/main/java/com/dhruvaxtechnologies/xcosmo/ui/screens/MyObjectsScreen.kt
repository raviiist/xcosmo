package com.dhruvaxtechnologies.xcosmo.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dhruvaxtechnologies.xcosmo.Graph
import com.dhruvaxtechnologies.xcosmo.data.CustomObject
import com.dhruvaxtechnologies.xcosmo.data.CustomObjects
import com.dhruvaxtechnologies.xcosmo.data.ImportResult
import com.dhruvaxtechnologies.xcosmo.i18n.t
import com.dhruvaxtechnologies.xcosmo.orbit.Astro
import com.dhruvaxtechnologies.xcosmo.orbit.ForceModel
import com.dhruvaxtechnologies.xcosmo.orbit.Screening
import com.dhruvaxtechnologies.xcosmo.orbit.Tle
import com.dhruvaxtechnologies.xcosmo.ui.Fmt
import com.dhruvaxtechnologies.xcosmo.ui.Nav
import com.dhruvaxtechnologies.xcosmo.ui.Route
import com.dhruvaxtechnologies.xcosmo.ui.components.EmptyState
import com.dhruvaxtechnologies.xcosmo.ui.components.HudButton
import com.dhruvaxtechnologies.xcosmo.ui.components.HudChip
import com.dhruvaxtechnologies.xcosmo.ui.components.HudPanel
import com.dhruvaxtechnologies.xcosmo.ui.components.KeyValue
import com.dhruvaxtechnologies.xcosmo.ui.components.LockedCard
import com.dhruvaxtechnologies.xcosmo.ui.components.ScreenHeader
import com.dhruvaxtechnologies.xcosmo.ui.components.SectionHeader
import com.dhruvaxtechnologies.xcosmo.ui.export.ExportAction
import com.dhruvaxtechnologies.xcosmo.ui.export.Exporter
import com.dhruvaxtechnologies.xcosmo.ui.export.Sheet
import com.dhruvaxtechnologies.xcosmo.ui.theme.X
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

/** Screening results survive leaving the screen. */
private object ScreenState {
    var events by mutableStateOf<List<Screening.Event>?>(null)
    var info by mutableStateOf("")
}

/** "My objects": the user's own satellites from state vectors (HPOP + SGP4 fit) or TLEs — any number at once. */
@Composable
fun MyObjectsScreen(nav: Nav) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val objs by CustomObjects.objects.collectAsStateWithLifecycle()
    val pins by Graph.prefs.pins.collectAsStateWithLifecycle()
    val unlocked by Graph.billing.unlocked.collectAsStateWithLifecycle()
    val full = unlocked || Graph.billing.trialActive

    var text by remember { mutableStateOf("") }
    var deg by remember { mutableIntStateOf(20) }
    var drag by remember { mutableStateOf(true) }
    var sunMoon by remember { mutableStateOf(true) }
    var srp by remember { mutableStateOf(true) }
    var busy by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf(0f) }
    var progressText by remember { mutableStateOf("") }
    var lastResults by remember { mutableStateOf<List<ImportResult>?>(null) }
    var confirmDeleteAll by remember { mutableStateOf(false) }
    var job by remember { mutableStateOf<Job?>(null) }

    // screening options
    var scrHours by remember { mutableIntStateOf(24) }
    var scrKm by remember { mutableStateOf(5.0) }
    var scrSigma by remember { mutableStateOf(1.0) }
    var scrBusy by remember { mutableStateOf(false) }
    var scrProgress by remember { mutableStateOf(0f) }

    val openFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) runCatching {
            ctx.contentResolver.openInputStream(uri)?.use { s -> text = s.readBytes().toString(Charsets.UTF_8).take(2_000_000) }
        }
    }
    val sCopied = t("hpop_copied"); val sNothing = t("import_nothing")
    val myLabel = t("my_objects") + " · ${objs.size}"

    Column(Modifier.fillMaxSize()) {
        ScreenHeader(t("my_objects"), t("my_objects_count", objs.size.toString()), onBack = { nav.pop() }) {
            ExportAction(t("my_objects"), "my-objects") {
                listOfNotNull(
                    Sheet("My objects", listOf("ID", "Name", "Source", "Epoch (UTC)", "Period (min)", "Perigee (km)", "Apogee (km)", "Inclination (deg)",
                        "Fit RMS (km)", "Fit max (km)", "Fit span (h)", "TLE line 1", "TLE line 2", "Input"),
                        objs.map { o ->
                            val e = Graph.catalog.get(o.id); val (l1, l2) = Tle.lines(o.el)
                            listOf(o.id, o.name, o.source, Exporter.utc(Astro.millisFromJd(o.el.epochJd)), e?.periodMin, e?.perigeeKm, e?.apogeeKm,
                                o.el.inclinationDeg, o.fitRmsKm, o.fitMaxKm, o.fitSpanH, l1, l2, o.inputText)
                        }, note = "XCosmo — state vectors: HPOP + least-squares SGP4 fit; TLEs: as given"),
                    ScreenState.events?.let { ev ->
                        Sheet("Close approaches", listOf("My object", "ID", "Other object", "Other NORAD", "TCA (UTC)", "Miss (km)", "Rel. speed (km/s)", "Pc (rough)"),
                            ev.map { listOf(it.primaryName, it.primaryId, it.otherName, it.otherId, Exporter.utc(it.tcaMs), it.missKm, it.relSpeedKmS, it.pc) },
                            note = ScreenState.info)
                    },
                )
            }
        }
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 14.dp)) {
            if (!full) { LockedCard(t("my_objects"), { nav.push(Route.Unlock) }); return@Column }
            Text(t("my_objects_intro"), style = MaterialTheme.typography.bodySmall, color = X.TextDim)

            // ---------------- import ----------------
            SectionHeader(t("import_objects"), accent = X.Rose)
            OutlinedTextField(text, { text = it }, Modifier.fillMaxWidth().heightIn(min = 140.dp, max = 260.dp),
                placeholder = { Text(CustomObjects.TEMPLATE, style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace)) },
                textStyle = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace), colors = xFieldColors())
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                HudChip(t("paste"), false, {
                    val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    cm.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(ctx)?.toString()?.let { text = it }
                }, X.Yellow)
                HudChip(t("open_file"), false, { openFile.launch(arrayOf("text/*", "application/octet-stream", "*/*")) }, X.Cyan)
                HudChip(t("copy_template"), false, {
                    (ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("template", CustomObjects.TEMPLATE))
                    text = CustomObjects.TEMPLATE
                    Toast.makeText(ctx, sCopied, Toast.LENGTH_SHORT).show()
                }, X.Lime)
                HudChip(t("single_object"), false, { nav.push(Route.Hpop) }, X.Violet)
            }
            Text(t("import_formats"), style = MaterialTheme.typography.labelSmall, color = X.TextFaint, modifier = Modifier.padding(top = 4.dp))
            // force model for state vectors
            Text(t("hpop_forces") + " — " + t("for_state_vectors"), style = MaterialTheme.typography.labelMedium, color = X.TextDim, modifier = Modifier.padding(top = 8.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (d in listOf(8, 20, 36)) HudChip("EGM96 $d×$d", deg == d, { deg = d }, X.Amber)
                HudChip("☉☾", sunMoon, { sunMoon = !sunMoon }, X.Amber)
                HudChip(t("hpop_drag"), drag, { drag = !drag }, X.Amber)
                HudChip("SRP", srp, { srp = !srp }, X.Amber)
            }
            Spacer(Modifier.height(8.dp))
            if (busy) {
                LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth(), color = X.Rose, trackColor = X.Line)
                Text(progressText, style = MaterialTheme.typography.labelSmall, color = X.TextDim)
                HudButton(t("cancel"), { job?.cancel(); busy = false }, Modifier.fillMaxWidth().padding(top = 6.dp), filled = false)
            } else HudButton(t("import_process"), {
                val items = CustomObjects.parse(text, ForceModel(deg, sunMoon, drag, srp))
                if (items.isEmpty()) { Toast.makeText(ctx, sNothing, Toast.LENGTH_SHORT).show(); return@HudButton }
                busy = true; progress = 0f; lastResults = null
                job = scope.launch {
                    try {
                        val res = CustomObjects.process(ctx, items) { d, n -> progress = d / n.toFloat(); progressText = "$d / $n" }
                        val ok = res.mapNotNull { it.obj }
                        if (ok.isNotEmpty()) { CustomObjects.add(ok); Graph.catalog.reloadCustom() }
                        lastResults = res
                        if (res.all { it.obj != null }) text = ""
                    } finally { busy = false }
                }
            }, Modifier.fillMaxWidth())
            lastResults?.let { res ->
                HudPanel(Modifier.fillMaxWidth().padding(top = 8.dp), accent = if (res.all { it.obj != null }) X.Lime else X.Amber) {
                    Text(t("import_summary", res.count { it.obj != null }.toString(), res.size.toString()), style = MaterialTheme.typography.titleSmall, color = X.Text)
                    res.forEach { r ->
                        val o = r.obj
                        Text((if (o != null) "✓ " else "✗ ") + r.item.name + " — " +
                            (o?.let { if (it.fitRmsKm != null) String.format(Locale.US, "fit %.2f km RMS", it.fitRmsKm) else "TLE" } ?: (r.error ?: "")),
                            style = MaterialTheme.typography.bodySmall, color = if (o != null) X.TextDim else X.Rose)
                    }
                }
            }

            // ---------------- list ----------------
            SectionHeader(t("my_objects") + " · ${objs.size}", accent = X.Violet)
            if (objs.isEmpty()) EmptyState(t("my_objects_empty"), t("my_objects_empty_text"))
            else {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    HudChip(t("show_all_globe"), false, { nav.showManyOnGlobe(objs.map { it.id }, myLabel) }, X.Cyan)
                    HudChip(t("station_schedule_all"), false, { nav.stationSats = objs.map { it.id }; nav.push(Route.Stations(null)) }, X.Violet)
                    HudChip(t("pin_all"), false, { objs.forEach { o -> if (o.id !in pins) Graph.prefs.togglePin(o.id) } }, X.Yellow)
                    HudChip(t("delete_all"), false, { confirmDeleteAll = true }, X.Rose)
                }
                objs.forEach { o -> ObjectRow(o, o.id in pins, { nav.push(Route.Sat(o.id)) }, { Graph.prefs.togglePin(o.id) }, {
                    CustomObjects.remove(setOf(o.id)); if (o.id in pins) Graph.prefs.togglePin(o.id)
                    scope.launch { Graph.catalog.reloadCustom() }
                }) }
            }

            // ---------------- collision screening ----------------
            SectionHeader(t("screening_title"), accent = X.Amber)
            Text(t("screening_text"), style = MaterialTheme.typography.bodySmall, color = X.TextDim)
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (h in listOf(6, 24, 72)) HudChip("$h h", scrHours == h, { scrHours = h }, X.Amber)
                for (k in listOf(1.0, 5.0, 10.0, 25.0)) HudChip("< ${k.toInt()} km", scrKm == k, { scrKm = k }, X.Rose)
                for (sg in listOf(0.2, 1.0, 3.0)) HudChip("σ $sg km", scrSigma == sg, { scrSigma = sg }, X.Violet)
            }
            Spacer(Modifier.height(6.dp))
            if (scrBusy) {
                LinearProgressIndicator(progress = { scrProgress }, modifier = Modifier.fillMaxWidth(), color = X.Amber, trackColor = X.Line)
                Text(t("screening_running", (scrProgress * 100).toInt().toString()), style = MaterialTheme.typography.labelSmall, color = X.TextDim)
            } else HudButton(t("screening_run", Graph.catalog.size.toString()), {
                if (objs.isEmpty()) return@HudButton
                scrBusy = true; scrProgress = 0f
                scope.launch {
                    try {
                        val t0 = System.currentTimeMillis()
                        val prim = objs.mapNotNull { o -> Graph.catalog.get(o.id)?.let { Screening.Primary(o.id, o.name, it.el, it.perigeeKm, it.apogeeKm) } }
                        val sec = Graph.catalog.all().filter { it.id < CustomObjects.ID_BASE }.map { Screening.Secondary(it.id, it.name, it.el, it.perigeeKm, it.apogeeKm) }
                        val ev = withContext(Dispatchers.Default) {
                            Screening.run(prim, sec, System.currentTimeMillis(), scrHours.toDouble(), scrKm, scrSigma, 20.0,
                                Runtime.getRuntime().availableProcessors(), { p -> scrProgress = p.toFloat() })
                        }
                        ScreenState.events = ev
                        ScreenState.info = String.format(Locale.US, "%d objects vs %d catalogue objects, next %d h, threshold %.0f km, σ %.1f km, R 20 m, %.0f s",
                            prim.size, sec.size, scrHours, scrKm, scrSigma, (System.currentTimeMillis() - t0) / 1000.0)
                    } finally { scrBusy = false }
                }
            }, Modifier.fillMaxWidth())
            ScreenState.events?.let { ev ->
                Text(ScreenState.info, style = MaterialTheme.typography.labelSmall, color = X.TextFaint, modifier = Modifier.padding(top = 6.dp))
                if (ev.isEmpty()) Text(t("screening_none"), style = MaterialTheme.typography.bodyMedium, color = X.Lime, modifier = Modifier.padding(top = 4.dp))
                ev.forEach { e ->
                    HudPanel(Modifier.fillMaxWidth().padding(top = 6.dp).clickable { nav.push(Route.Sat(e.otherId)) },
                        accent = if (e.missKm < 1) X.Rose else if (e.missKm < 5) X.Amber else X.Cyan) {
                        Text(e.primaryName + "  ×  " + e.otherName, style = MaterialTheme.typography.titleSmall, color = X.Text)
                        KeyValue("TCA", Fmt.dateTime(e.tcaMs) + " (" + Exporter.utc(e.tcaMs).substringAfter(' ') + " UTC)")
                        KeyValue(t("miss_distance"), String.format(Locale.US, "%.3f km", e.missKm))
                        KeyValue(t("rel_speed"), String.format(Locale.US, "%.2f km/s", e.relSpeedKmS))
                        KeyValue("Pc (" + t("rough") + ")", if (e.pc < 1e-12) "< 1e-12" else String.format(Locale.US, "%.2e", e.pc))
                    }
                }
                Text(t("screening_note"), style = MaterialTheme.typography.labelSmall, color = X.TextFaint, modifier = Modifier.padding(top = 6.dp))
            }
            Spacer(Modifier.height(30.dp))
        }
    }

    if (confirmDeleteAll) AlertDialog(onDismissRequest = { confirmDeleteAll = false }, containerColor = X.Panel,
        title = { Text(t("delete_all")) }, text = { Text(t("delete_all_confirm", objs.size.toString())) },
        confirmButton = { TextButton(onClick = {
            val ids = objs.map { it.id }.toSet()
            ids.filter { it in pins }.forEach { Graph.prefs.togglePin(it) }
            CustomObjects.remove(ids); ScreenState.events = null
            scope.launch { Graph.catalog.reloadCustom() }; confirmDeleteAll = false
        }) { Text(t("delete_all"), color = X.Rose) } },
        dismissButton = { TextButton(onClick = { confirmDeleteAll = false }) { Text(t("cancel")) } })
}

@Composable
private fun ObjectRow(o: CustomObject, pinned: Boolean, open: () -> Unit, pin: () -> Unit, delete: () -> Unit) {
    val e = Graph.catalog.get(o.id)
    HudPanel(Modifier.fillMaxWidth().padding(top = 6.dp).clickable(onClick = open), accent = if (o.source == "state") X.Rose else X.Cyan) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(o.name, style = MaterialTheme.typography.titleSmall, color = X.Text)
                Text("#${o.id} · " + (if (o.source == "state") t("from_state_vector") + String.format(Locale.US, " · fit %.2f km", o.fitRmsKm ?: 0.0) else "TLE") +
                    " · " + Fmt.dateTime(Astro.millisFromJd(o.el.epochJd)),
                    style = MaterialTheme.typography.labelSmall, color = X.TextDim)
                e?.let { Text("${it.cls.name} · " + String.format(Locale.US, "%.0f × %.0f km · %.2f° · %.1f min", it.perigeeKm, it.apogeeKm, o.el.inclinationDeg, it.periodMin),
                    style = MaterialTheme.typography.labelSmall, color = X.TextFaint) }
            }
            IconButton(onClick = pin) { Icon(if (pinned) Icons.Filled.PushPin else Icons.Outlined.PushPin, t("pin"), tint = if (pinned) X.Yellow else X.TextDim) }
            IconButton(onClick = delete) { Icon(Icons.Filled.Delete, t("remove"), tint = X.TextDim) }
        }
    }
}

@Suppress("unused") @Composable private fun Toggle(label: String, on: Boolean, change: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = X.Text, modifier = Modifier.weight(1f))
        Switch(on, change, colors = SwitchDefaults.colors(checkedTrackColor = X.Amber))
    }
}
