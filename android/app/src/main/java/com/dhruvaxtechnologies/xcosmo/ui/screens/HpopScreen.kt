package com.dhruvaxtechnologies.xcosmo.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dhruvaxtechnologies.xcosmo.Graph
import com.dhruvaxtechnologies.xcosmo.data.HpopInput
import com.dhruvaxtechnologies.xcosmo.data.HpopOutput
import com.dhruvaxtechnologies.xcosmo.data.HpopService
import com.dhruvaxtechnologies.xcosmo.data.HpopState
import com.dhruvaxtechnologies.xcosmo.i18n.t
import com.dhruvaxtechnologies.xcosmo.orbit.Astro
import com.dhruvaxtechnologies.xcosmo.orbit.ForceModel
import com.dhruvaxtechnologies.xcosmo.orbit.Sgp4
import com.dhruvaxtechnologies.xcosmo.orbit.StateFrame
import com.dhruvaxtechnologies.xcosmo.ui.Fmt
import com.dhruvaxtechnologies.xcosmo.ui.Nav
import com.dhruvaxtechnologies.xcosmo.ui.Route
import com.dhruvaxtechnologies.xcosmo.ui.Tab
import com.dhruvaxtechnologies.xcosmo.ui.components.HudButton
import com.dhruvaxtechnologies.xcosmo.ui.components.HudChip
import com.dhruvaxtechnologies.xcosmo.ui.components.HudPanel
import com.dhruvaxtechnologies.xcosmo.ui.components.KeyValue
import com.dhruvaxtechnologies.xcosmo.ui.components.Loading
import com.dhruvaxtechnologies.xcosmo.ui.components.LockedCard
import com.dhruvaxtechnologies.xcosmo.ui.components.ScreenHeader
import com.dhruvaxtechnologies.xcosmo.ui.components.SectionHeader
import com.dhruvaxtechnologies.xcosmo.ui.theme.X
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

private val EPOCH_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss.SSS").withZone(ZoneOffset.UTC)

/** Accepts "2026-11-29 12:00:00(.sss)", ISO "2026-11-29T12:00:00Z", or a plain date. */
private fun parseEpoch(s: String): Long? {
    val x = s.trim().removeSuffix("Z").removeSuffix("UTC").trim().replace('T', ' ')
    for (p in listOf("yyyy-MM-dd HH:mm:ss.SSS", "yyyy-MM-dd HH:mm:ss.SS", "yyyy-MM-dd HH:mm:ss.S", "yyyy-MM-dd HH:mm:ss", "yyyy-MM-dd HH:mm")) {
        runCatching { return LocalDateTime.parse(x, DateTimeFormatter.ofPattern(p)).toInstant(ZoneOffset.UTC).toEpochMilli() }
    }
    runCatching { return java.time.LocalDate.parse(x).atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli() }
    return null
}

private fun num(s: String): Double? = s.trim().replace(',', '.').replace('D', 'E').replace('d', 'e').toDoubleOrNull()
private fun fmt(v: Double, d: Int) = String.format(Locale.US, "%.${d}f", v)

@Composable
fun HpopScreen(nav: Nav) {
    val ctx = LocalContext.current
    val st by HpopService.state.collectAsStateWithLifecycle()
    val full = Graph.fullAccess
    val init = remember { HpopService.lastInput(ctx) }
    var name by remember { mutableStateOf(init.name) }
    var epoch by remember { mutableStateOf(EPOCH_FMT.format(Instant.ofEpochMilli(init.epochMs))) }
    var frame by remember { mutableStateOf(init.frame) }
    var cart by remember { mutableStateOf(init.cartesian) }
    var mean by remember { mutableStateOf(init.meanAnomaly) }
    val vals = remember { mutableStateListOf(*init.values.map { fmtInput(it) }.toTypedArray()) }
    var deg by remember { mutableStateOf(init.fm.degree) }
    var sunMoon by remember { mutableStateOf(init.fm.sunMoon) }
    var drag by remember { mutableStateOf(init.fm.drag) }
    var srp by remember { mutableStateOf(init.fm.srp) }
    var mass by remember { mutableStateOf(fmtInput(init.fm.massKg)) }
    var cd by remember { mutableStateOf(fmtInput(init.fm.cd)) }
    var ad by remember { mutableStateOf(fmtInput(init.fm.dragAreaM2)) }
    var cr by remember { mutableStateOf(fmtInput(init.fm.cr)) }
    var asr by remember { mutableStateOf(fmtInput(init.fm.srpAreaM2)) }
    var back by remember { mutableStateOf(init.backH) }
    var fwd by remember { mutableStateOf(init.fwdH) }
    var compareId by remember { mutableStateOf<Int?>(null) }
    var showForces by remember { mutableStateOf(false) }
    var localErr by remember { mutableStateOf<String?>(null) }

    val sNoData = t("no_data_yet"); val sPasteFail = t("hpop_paste_fail"); val sBadEpoch = t("hpop_bad_epoch"); val sBadNum = t("hpop_bad_numbers")
    fun setVals(v: List<Double>) { for (i in 0..5) vals[i] = fmtInput(v[i]) }

    Column(Modifier.fillMaxSize()) {
        ScreenHeader(t("hpop_title"), "HPOP", onBack = { nav.pop() }) {
            (st as? HpopState.Done)?.out?.let { o ->
                com.dhruvaxtechnologies.xcosmo.ui.export.ExportAction("HPOP — " + o.input.name, "hpop-" + o.input.name) { com.dhruvaxtechnologies.xcosmo.ui.export.Tables.hpop(o) }
            }
        }
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 14.dp)) {
            if (!full) { LockedCard(t("hpop_title"), { nav.push(Route.Unlock) }); return@Column }
            Text(t("hpop_card_text"), style = MaterialTheme.typography.bodySmall, color = X.TextDim)

            // ---- examples ----
            SectionHeader(t("hpop_examples"), accent = X.Violet)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                HudChip(t("hpop_ex_iss"), false, {
                    val e = Graph.catalog.get(25544)
                    if (e == null) { localErr = sNoData; return@HudChip }
                    val now = System.currentTimeMillis()
                    val r = DoubleArray(3); val v = DoubleArray(3)
                    if (Sgp4(e.el).propagateJd(Astro.jdFromMillis(now), r, v)) {
                        name = "ISS (HPOP)"; epoch = EPOCH_FMT.format(Instant.ofEpochMilli(now)); frame = StateFrame.TEME; cart = true
                        setVals(listOf(r[0], r[1], r[2], v[0], v[1], v[2])); compareId = 25544
                        mass = "420000"; ad = "1600"; cd = "2.2"; asr = "2500"; cr = "1.3"
                    }
                }, X.Cyan)
                HudChip("GEO", false, {
                    name = "GEO example"; frame = StateFrame.J2000; cart = false; mean = true; compareId = null
                    setVals(listOf(42164.0, 0.0002, 0.05, 80.0, 0.0, 120.0)); mass = "3000"; ad = "20"; asr = "30"
                }, X.Violet)
                HudChip("Molniya", false, {
                    name = "Molniya example"; frame = StateFrame.J2000; cart = false; mean = true; compareId = null
                    setVals(listOf(26600.0, 0.74, 63.4, 40.0, 270.0, 0.0)); mass = "1600"; ad = "15"; asr = "15"
                }, X.Lime)
                HudChip("GPS", false, {
                    name = "MEO example"; frame = StateFrame.J2000; cart = false; mean = true; compareId = null
                    setVals(listOf(26560.0, 0.01, 55.0, 30.0, 0.0, 0.0)); mass = "2000"; ad = "15"; asr = "20"
                }, X.Amber)
            }

            Spacer(Modifier.height(8.dp))
            OutlinedTextField(name, { name = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text(t("hpop_name")) }, colors = xFieldColors())
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(epoch, { epoch = it; compareId = null }, Modifier.weight(1f), singleLine = true, label = { Text(t("hpop_epoch")) },
                    supportingText = { Text(t("hpop_epoch_hint")) }, isError = parseEpoch(epoch) == null, colors = xFieldColors(),
                    textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace))
                Spacer(Modifier.padding(start = 6.dp))
                HudChip(t("now"), false, { epoch = EPOCH_FMT.format(Instant.now()); compareId = null }, X.Lime)
            }

            SectionHeader(t("hpop_input"))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                HudChip(t("hpop_cartesian"), cart, { cart = true })
                HudChip(t("hpop_classical"), !cart, { cart = false; if (frame == StateFrame.ECEF) frame = StateFrame.J2000 })
            }
            Spacer(Modifier.height(6.dp))
            Text(t("hpop_frame"), style = MaterialTheme.typography.labelMedium, color = X.TextDim)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                HudChip(t("frame_j2000"), frame == StateFrame.J2000, { frame = StateFrame.J2000 })
                HudChip(t("frame_teme"), frame == StateFrame.TEME, { frame = StateFrame.TEME })
                if (cart) HudChip(t("frame_ecef"), frame == StateFrame.ECEF, { frame = StateFrame.ECEF })
            }
            val labels = if (cart) listOf("X (km)", "Y (km)", "Z (km)", "Vx (km/s)", "Vy (km/s)", "Vz (km/s)")
                         else listOf(t("hpop_sma"), t("hpop_ecc"), t("hpop_inc"), t("hpop_raan"), t("hpop_argp"), t("hpop_anom"))
            for (row in 0..2) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (col in 0..1) {
                        val i = if (cart) row + col * 3 else row * 2 + col
                        OutlinedTextField(vals[i], { vals[i] = it; compareId = null }, Modifier.weight(1f), singleLine = true,
                            label = { Text(labels[i], maxLines = 1) }, isError = num(vals[i]) == null, colors = xFieldColors(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace))
                    }
                }
            }
            if (!cart) Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                HudChip(t("hpop_true_anom"), !mean, { mean = false })
                HudChip(t("hpop_mean_anom"), mean, { mean = true })
            }
            Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                HudChip(t("hpop_paste"), false, {
                    val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    val txt = cm.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(ctx)?.toString().orEmpty()
                    val nums = Regex("[-+]?\\d*\\.?\\d+(?:[eEdD][-+]?\\d+)?").findAll(txt).mapNotNull { num(it.value) }.toList()
                    if (nums.size >= 6) { setVals(nums.takeLast(6)); compareId = null } else localErr = sPasteFail
                }, X.Yellow)
            }

            // ---- force model ----
            SectionHeader(t("hpop_forces"), accent = X.Amber, trailing = {
                HudChip(if (showForces) t("hide") else t("show"), false, { showForces = !showForces }, X.Amber)
            })
            Text("EGM96 ${deg}×${deg}" + (if (sunMoon) " · ☉☾" else "") + (if (drag) " · drag" else "") + (if (srp) " · SRP" else ""),
                style = MaterialTheme.typography.labelMedium, color = X.TextDim)
            if (showForces) {
                Text(t("hpop_gravity"), style = MaterialTheme.typography.labelMedium, color = X.TextDim, modifier = Modifier.padding(top = 6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (d in listOf(2, 8, 20, 36, 70)) HudChip(if (d == 2) "J2" else "$d×$d", deg == d, { deg = d }, X.Amber)
                }
                ToggleRow(t("hpop_sunmoon"), sunMoon) { sunMoon = it }
                ToggleRow(t("hpop_drag"), drag) { drag = it }
                ToggleRow(t("hpop_srp"), srp) { srp = it }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NumField(t("hpop_mass"), mass, Modifier.weight(1f)) { mass = it }
                    NumField(t("hpop_cd"), cd, Modifier.weight(1f)) { cd = it }
                    NumField(t("hpop_area_drag"), ad, Modifier.weight(1f)) { ad = it }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NumField(t("hpop_cr"), cr, Modifier.weight(1f)) { cr = it }
                    NumField(t("hpop_area_srp"), asr, Modifier.weight(1f)) { asr = it }
                }
            }

            // ---- span ----
            SectionHeader(t("hpop_span"), accent = X.Lime)
            Text(t("hpop_back"), style = MaterialTheme.typography.labelMedium, color = X.TextDim)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (h in listOf(0.0, 6.0, 12.0, 24.0, 72.0)) HudChip("−${h.toInt()} h", back == h, { back = h }, X.Lime)
            }
            Text(t("hpop_fwd"), style = MaterialTheme.typography.labelMedium, color = X.TextDim, modifier = Modifier.padding(top = 4.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (h in listOf(6.0, 12.0, 24.0, 72.0, 168.0)) HudChip("+${h.toInt()} h", fwd == h, { fwd = h }, X.Lime)
            }

            Spacer(Modifier.height(12.dp))
            localErr?.let { Text(it, color = X.Rose, style = MaterialTheme.typography.bodySmall); Spacer(Modifier.height(6.dp)) }
            val running = st is HpopState.Running
            if (running) {
                Loading(t("hpop_running"))
                HudButton(t("cancel"), { HpopService.cancel() }, Modifier.fillMaxWidth())
            } else HudButton(t("hpop_compute"), {
                localErr = null
                val ep = parseEpoch(epoch)
                val v = vals.map { num(it) }
                val fm = ForceModel(deg, sunMoon, drag, srp, num(mass) ?: 1000.0, num(ad) ?: 10.0, num(cd) ?: 2.2, num(asr) ?: 10.0, num(cr) ?: 1.3)
                when {
                    ep == null -> localErr = sBadEpoch
                    v.any { it == null } -> localErr = sBadNum
                    fm.massKg <= 0 -> localErr = sBadNum
                    else -> HpopService.run(ctx, HpopInput(name.ifBlank { "My object" }, ep, frame, cart, v.map { it!! }, mean, fm, back, fwd))
                }
            }, Modifier.fillMaxWidth())

            when (val s = st) {
                is HpopState.Error -> Text(t("hpop_err", s.message), color = X.Rose, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 8.dp))
                is HpopState.Done -> HpopResults(s.out, compareId, nav)
                else -> {}
            }
            Spacer(Modifier.height(10.dp))
            Text(t("hpop_method"), style = MaterialTheme.typography.labelSmall, color = X.TextFaint)
            Spacer(Modifier.height(30.dp))
        }
    }
}

private fun fmtInput(v: Double): String =
    if (v == 0.0) "0" else if (kotlin.math.abs(v) >= 1e-3 && kotlin.math.abs(v) < 1e7) String.format(Locale.US, "%.9f", v).trimEnd('0').trimEnd('.') else String.format(Locale.US, "%.9e", v)

@Composable
private fun NumField(label: String, value: String, modifier: Modifier, onChange: (String) -> Unit) {
    OutlinedTextField(value, onChange, modifier, singleLine = true, label = { Text(label, maxLines = 1) }, isError = num(value) == null,
        colors = xFieldColors(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
}

@Composable
private fun ToggleRow(label: String, on: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = X.Text, modifier = Modifier.weight(1f))
        Switch(on, onChange, colors = SwitchDefaults.colors(checkedTrackColor = X.Amber))
    }
}

@Composable
private fun HpopResults(o: HpopOutput, compareId: Int?, nav: Nav) {
    val ctx = LocalContext.current
    val el = o.elements
    val color = X.forClass(o.cls)
    // optional comparison with the TLE/SGP4 prediction (ISS example)
    val diffs = remember(o.version, compareId) {
        val e = compareId?.let { Graph.catalog.get(it) } ?: return@remember emptyList<Pair<Double, Double>>()
        val sgp = Sgp4(e.el)
        listOf(1.0, 6.0, 12.0, 24.0, 72.0, 168.0).filter { it * 3600 <= o.result.endS + 1 }.mapNotNull { h ->
            val hp = o.result.stateTeme(h * 3600) ?: return@mapNotNull null
            val r = DoubleArray(3); val v = DoubleArray(3)
            if (!sgp.propagateJd(Astro.jdFromMillis(o.input.epochMs + (h * 3600000).toLong()), r, v)) return@mapNotNull null
            h to kotlin.math.sqrt((r[0] - hp[0]).let { it * it } + (r[1] - hp[1]).let { it * it } + (r[2] - hp[2]).let { it * it })
        }
    }
    HudPanel(Modifier.fillMaxWidth().padding(top = 12.dp), accent = color) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(o.input.name, style = MaterialTheme.typography.titleMedium, color = X.Text, modifier = Modifier.weight(1f))
            com.dhruvaxtechnologies.xcosmo.ui.components.TagPill(o.cls.name, color)
        }
        Text(t("hpop_elements"), style = MaterialTheme.typography.labelMedium, color = X.TextDim, modifier = Modifier.padding(top = 6.dp))
        KeyValue("a", fmt(el.a, 3) + " km")
        KeyValue("e", fmt(el.e, 7))
        KeyValue("i", fmt(el.iDeg, 4) + "°")
        KeyValue("Ω (RAAN)", fmt(el.raanDeg, 4) + "°")
        KeyValue("ω", fmt(el.argpDeg, 4) + "°")
        KeyValue("ν / M", fmt(el.trueAnomDeg, 4) + "° / " + fmt(el.meanAnomDeg, 4) + "°")
        KeyValue(t("hpop_period"), fmt(el.periodMin, 3) + " min")
        KeyValue(t("hpop_perigee"), Fmt.km(el.perigeeAltKm))
        KeyValue(t("hpop_apogee"), Fmt.km(el.apogeeAltKm))
        KeyValue(t("hpop_alt_range"), Fmt.km(o.minAltKm) + " – " + Fmt.km(o.maxAltKm))
        Text("r = (" + o.stateJ2000.take(3).joinToString(", ") { fmt(it, 3) } + ") km\nv = (" +
            o.stateJ2000.drop(3).joinToString(", ") { fmt(it, 6) } + ") km/s  [J2000]",
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace), color = X.TextDim, modifier = Modifier.padding(top = 4.dp))
        o.reentryMs?.let { Text(t("hpop_reentry", Fmt.dateTime(it)), color = X.Rose, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 6.dp)) }
        Text(t("hpop_end", Fmt.dateTime(o.endMs)), style = MaterialTheme.typography.labelMedium, color = X.TextDim, modifier = Modifier.padding(top = 8.dp))
        KeyValue("Δa", String.format(Locale.US, "%+.3f km", o.endElements.a - el.a))
        KeyValue("Δi / ΔΩ", String.format(Locale.US, "%+.4f° / %+.4f°", o.endElements.iDeg - el.iDeg,
            ((o.endElements.raanDeg - el.raanDeg + 540) % 360) - 180))
        if (diffs.isNotEmpty()) {
            Text(t("hpop_vs_tle"), style = MaterialTheme.typography.labelMedium, color = X.TextDim, modifier = Modifier.padding(top = 8.dp))
            Text(diffs.joinToString("  ·  ") { (h, d) -> "+${h.toInt()} h: ${fmt(d, 2)} km" }, style = MaterialTheme.typography.bodySmall, color = X.Text)
        }
        Text(t("hpop_stats", o.steps.toString(), o.evals.toString(), fmt(o.computeMs / 1000.0, 2)),
            style = MaterialTheme.typography.labelSmall, color = X.TextFaint, modifier = Modifier.padding(top = 6.dp))
    }
    Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        HudButton(t("hpop_show_globe"), {
            HpopService.showOnGlobe(o); nav.stack.clear(); nav.tab = Tab.ORBIT
        }, Modifier.weight(1f))
        val copied = t("hpop_copied")
        val summary = summaryText(o)
        HudButton(t("hpop_copy"), {
            (ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("XCosmo HPOP", summary))
            Toast.makeText(ctx, copied, Toast.LENGTH_SHORT).show()
        }, Modifier.weight(1f))
    }
    // keep this object: HPOP → SGP4 fit → appears in passes, schedules, globe, screening
    val scopeSave = androidx.compose.runtime.rememberCoroutineScope()
    var saving by remember(o.version) { mutableStateOf(false) }
    var savedId by remember(o.version) { mutableStateOf<Int?>(null) }
    val savedMsg = t("saved_to_my_objects")
    if (savedId == null) HudButton(if (saving) t("computing") else t("save_to_my_objects"), {
        if (saving) return@HudButton
        saving = true
        scopeSave.launch {
            runCatching { com.dhruvaxtechnologies.xcosmo.data.CustomObjects.fromHpop(ctx, o) }
                .onSuccess { savedId = it.id; Graph.catalog.reloadCustom(); Toast.makeText(ctx, savedMsg, Toast.LENGTH_SHORT).show() }
                .onFailure { Toast.makeText(ctx, it.message ?: "error", Toast.LENGTH_LONG).show() }
            saving = false
        }
    }, Modifier.fillMaxWidth().padding(top = 8.dp), filled = false, accent = X.Rose)
    else HudButton(t("open_my_objects"), { nav.push(Route.MyObjects) }, Modifier.fillMaxWidth().padding(top = 8.dp), filled = false, accent = X.Rose)
    // passes over the user's location
    val minEl by Graph.prefs.minElevation.collectAsStateWithLifecycle()
    if (o.observer.isBlank()) {
        Text(t("hpop_set_location"), style = MaterialTheme.typography.bodySmall, color = X.TextDim, modifier = Modifier.padding(top = 10.dp))
    } else {
        SectionHeader(t("hpop_passes", o.observer) + " · ${o.passes.size}", accent = X.Yellow)
        if (o.passes.isEmpty()) Text(t("hpop_no_passes", minEl.toString()), style = MaterialTheme.typography.bodySmall, color = X.TextDim)
        for (p in o.passes.take(25)) {
            Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text((if (p.aosAtStart) "≤ " else "") + Fmt.dateTime(p.aosMs) + " → " + (if (p.losAtEnd) "≥ " else "") + Fmt.time(p.losMs),
                        style = MaterialTheme.typography.bodyMedium, color = X.Text)
                    Text(Astro.compass(p.aosAz) + " → " + Astro.compass(p.losAz) + " · TCA " + Fmt.timeSec(p.tcaMs),
                        style = MaterialTheme.typography.labelSmall, color = X.TextDim)
                }
                Text(Fmt.deg(p.maxEl), style = MaterialTheme.typography.titleMedium, color = if (p.maxEl > 45) X.Lime else X.Cyan)
            }
        }
    }
}

private fun summaryText(o: HpopOutput): String {
    val el = o.elements
    val sb = StringBuilder()
    sb.append("XCosmo HPOP — ").append(o.input.name).append('\n')
    sb.append("Epoch (UTC): ").append(EPOCH_FMT.format(Instant.ofEpochMilli(o.input.epochMs))).append('\n')
    sb.append("Input frame: ").append(o.input.frame).append(if (o.input.cartesian) " Cartesian" else " classical").append('\n')
    sb.append("J2000 r (km): ").append(o.stateJ2000.take(3).joinToString(" ") { fmt(it, 4) }).append('\n')
    sb.append("J2000 v (km/s): ").append(o.stateJ2000.drop(3).joinToString(" ") { fmt(it, 7) }).append('\n')
    sb.append("Osculating (J2000): a=${fmt(el.a, 4)} km e=${fmt(el.e, 8)} i=${fmt(el.iDeg, 5)} RAAN=${fmt(el.raanDeg, 5)} argp=${fmt(el.argpDeg, 5)} nu=${fmt(el.trueAnomDeg, 5)} M=${fmt(el.meanAnomDeg, 5)}\n")
    sb.append("Period ${fmt(el.periodMin, 4)} min, perigee ${fmt(el.perigeeAltKm, 2)} km, apogee ${fmt(el.apogeeAltKm, 2)} km\n")
    val f = o.input.fm
    sb.append("Forces: EGM96 ${f.degree}x${f.degree}").append(if (f.sunMoon) ", Sun+Moon" else "").append(if (f.drag) ", drag Cd=${f.cd} A=${f.dragAreaM2} m2" else "")
        .append(if (f.srp) ", SRP Cr=${f.cr} A=${f.srpAreaM2} m2" else "").append(", m=${f.massKg} kg\n")
    sb.append("Span: ").append(EPOCH_FMT.format(Instant.ofEpochMilli(o.startMs))).append(" to ").append(EPOCH_FMT.format(Instant.ofEpochMilli(o.endMs))).append(" UTC\n")
    o.reentryMs?.let { sb.append("Re-entry (<100 km): ").append(EPOCH_FMT.format(Instant.ofEpochMilli(it))).append(" UTC\n") }
    sb.append("End J2000 r (km): ").append(o.endState.take(3).joinToString(" ") { fmt(it, 4) }).append('\n')
    sb.append("End J2000 v (km/s): ").append(o.endState.drop(3).joinToString(" ") { fmt(it, 7) }).append('\n')
    if (o.passes.isNotEmpty()) {
        sb.append("Passes over ").append(o.observer).append(" (UTC):\n")
        for (p in o.passes) sb.append("  AOS ").append(EPOCH_FMT.format(Instant.ofEpochMilli(p.aosMs))).append("  TCA ").append(EPOCH_FMT.format(Instant.ofEpochMilli(p.tcaMs)))
            .append("  LOS ").append(EPOCH_FMT.format(Instant.ofEpochMilli(p.losMs))).append("  max el ").append(fmt(p.maxEl, 1)).append("°\n")
    }
    return sb.toString()
}
