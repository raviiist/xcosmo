package com.dhruvaxtechnologies.xcosmo.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dhruvaxtechnologies.xcosmo.Graph
import com.dhruvaxtechnologies.xcosmo.data.Sources
import com.dhruvaxtechnologies.xcosmo.i18n.t
import com.dhruvaxtechnologies.xcosmo.orbit.Astro
import com.dhruvaxtechnologies.xcosmo.orbit.Observer
import com.dhruvaxtechnologies.xcosmo.orbit.Pass
import com.dhruvaxtechnologies.xcosmo.orbit.PassFinder
import com.dhruvaxtechnologies.xcosmo.orbit.SkyPoint
import com.dhruvaxtechnologies.xcosmo.ui.Fmt
import com.dhruvaxtechnologies.xcosmo.ui.Nav
import com.dhruvaxtechnologies.xcosmo.ui.Route
import com.dhruvaxtechnologies.xcosmo.ui.components.HudButton
import com.dhruvaxtechnologies.xcosmo.ui.components.HudPanel
import com.dhruvaxtechnologies.xcosmo.ui.components.KeyValue
import com.dhruvaxtechnologies.xcosmo.ui.components.ScreenHeader
import com.dhruvaxtechnologies.xcosmo.ui.components.SectionHeader
import com.dhruvaxtechnologies.xcosmo.ui.components.SourceChip
import com.dhruvaxtechnologies.xcosmo.ui.components.TagPill
import com.dhruvaxtechnologies.xcosmo.ui.theme.Mono
import com.dhruvaxtechnologies.xcosmo.ui.theme.X
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun PassDetailScreen(nav: Nav, pass: Pass, observerOverride: Observer? = null, placeName: String? = null) {
    val place by Graph.prefs.place.collectAsStateWithLifecycle()
    val q = Graph.passes.state.value.query
    val obs = observerOverride ?: q?.let { Observer(it.lat, it.lon, it.altM / 1000) } ?: place?.let { Observer(it.lat, it.lon, it.altM / 1000) }
    val entry = remember(pass.noradId) { Graph.catalog.get(pass.noradId) }
    val track = remember(pass, obs) {
        if (entry == null || obs == null) emptyList()
        else PassFinder.skyTrack(entry.el, obs, pass.aosJd, pass.losJd, if (pass.stationary) 24 else 80)
    }
    Column(Modifier.fillMaxSize()) {
        val pn = placeName ?: q?.placeName ?: place?.name ?: ""
        ScreenHeader(pass.name, t("pass_over", pn), onBack = { nav.pop() }) {
            com.dhruvaxtechnologies.xcosmo.ui.export.ExportAction(pass.name + " — " + pn, "pass-" + pass.name) {
                listOf(com.dhruvaxtechnologies.xcosmo.ui.export.Tables.passTrack(pass, if (entry != null && obs != null) PassFinder.skyTrack(entry.el, obs, pass.aosJd, pass.losJd, 200) else track, obs, pn))
            }
        }
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 14.dp)) {
            HudPanel(Modifier.fillMaxWidth()) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (pass.visible) TagPill(t("visible_naked_eye"), X.Yellow)
                    if (pass.stationary) TagPill(t("stays_up"), X.Violet)
                    entry?.let { TagPill(it.cls.name, X.forClass(it.cls)); TagPill(kindLabel(it.kind), X.forKind(it.kind, it.cls)) }
                }
                Spacer(Modifier.height(8.dp))
                SkyPlot(track, Modifier.fillMaxWidth().aspectRatio(1f))
                Spacer(Modifier.height(6.dp))
                Text(t("sky_plot_hint"), style = MaterialTheme.typography.labelSmall, color = X.TextFaint)
            }
            SectionHeader(t("pass_timing"))
            HudPanel(Modifier.fillMaxWidth()) {
                val aos = Astro.millisFromJd(pass.aosJd); val tca = Astro.millisFromJd(pass.tcaJd); val los = Astro.millisFromJd(pass.losJd)
                // live status line
                var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
                LaunchedEffect(Unit) { while (true) { kotlinx.coroutines.delay(1000); nowMs = System.currentTimeMillis() } }
                val liveEl = remember(nowMs / 2000) {
                    if (nowMs in aos..los && entry != null && obs != null)
                        runCatching { com.dhruvaxtechnologies.xcosmo.orbit.Live.state(entry.sgp4(), Astro.jdFromMillis(nowMs), obs)?.el }.getOrNull()
                    else null
                }
                val status = when {
                    pass.stationary -> null
                    nowMs < aos -> t("rises_in", Fmt.duration(aos - nowMs))
                    nowMs <= los -> t("pass_now", liveEl?.let { Fmt.deg(it, 1) } ?: "—", Fmt.duration(los - nowMs))
                    else -> t("pass_over_ago", Fmt.duration(nowMs - los))
                }
                status?.let { Text(it, style = MaterialTheme.typography.titleMedium, color = if (nowMs in aos..los) X.Lime else X.Cyan, modifier = Modifier.padding(bottom = 6.dp)) }
                KeyValue(t("rise_aos"), if (pass.startsBeforeWindow) "≤ " + Fmt.timeSec(aos) else Fmt.timeSec(aos) + " · " + Astro.compass(pass.aosAz) + " " + Fmt.deg(pass.aosAz))
                KeyValue(t("highest_tca"), Fmt.timeSec(tca) + " · " + Fmt.deg(pass.maxElDeg, 1) + " · " + Astro.compass(pass.tcaAz))
                KeyValue(t("set_los"), if (pass.endsAfterWindow) "≥ " + Fmt.timeSec(los) else Fmt.timeSec(los) + " · " + Astro.compass(pass.losAz) + " " + Fmt.deg(pass.losAz))
                KeyValue(t("duration"), Fmt.duration(los - aos))
                KeyValue(t("closest_range"), Fmt.km(pass.minRangeKm))
                KeyValue(t("altitude"), Fmt.km(pass.altKmAtMax))
                KeyValue(t("date"), Fmt.date(tca) + " (" + Fmt.zoneLabel + ")")
                if (pass.visible) KeyValue(t("visible_window"), Fmt.timeSec(Astro.millisFromJd(pass.visStartJd)) + " – " + Fmt.timeSec(Astro.millisFromJd(pass.visEndJd)), X.Yellow)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { SourceChip(Sources.sgp4, label = t("computed_on_phone")); SourceChip(Sources.celestrakGp) }
            }
            if (track.isNotEmpty() && !pass.stationary) {
                SectionHeader(t("where_to_look"))
                HudPanel(Modifier.fillMaxWidth()) {
                    track.filterIndexed { i, _ -> i % 8 == 0 || i == track.lastIndex }.forEach { sp ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                            Text(Fmt.timeSec(Astro.millisFromJd(sp.jd)), style = MaterialTheme.typography.bodySmall.copy(fontFamily = Mono), color = X.Text, modifier = Modifier.weight(1f))
                            Text("az " + Fmt.deg(sp.az) + " " + Astro.compass(sp.az), style = MaterialTheme.typography.bodySmall.copy(fontFamily = Mono), color = X.TextDim, modifier = Modifier.weight(1.1f))
                            Text("el " + Fmt.deg(sp.el), style = MaterialTheme.typography.bodySmall.copy(fontFamily = Mono), color = if (sp.sunlit) X.Yellow else X.TextDim, modifier = Modifier.weight(0.8f))
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                HudButton(t("object_details"), { nav.push(Route.Sat(pass.noradId)) }, Modifier.weight(1f))
                HudButton(t("show_on_globe"), { nav.showOnGlobe(pass.noradId) }, Modifier.weight(1f), filled = false)
            }
            Spacer(Modifier.height(8.dp))
            HudButton(t("sky_view"), { nav.push(Route.SkyView(pass.noradId)) }, Modifier.fillMaxWidth(), filled = false, accent = X.Violet)
            if (!pass.stationary && Astro.millisFromJd(pass.losJd) > System.currentTimeMillis()) {
                Spacer(Modifier.height(8.dp))
                val ctx = androidx.compose.ui.platform.LocalContext.current
                val desc = t("cal_pass_desc", Fmt.deg(pass.maxElDeg, 0), Astro.compass(pass.aosAz), Astro.compass(pass.tcaAz), Astro.compass(pass.losAz)) +
                    (if (pass.visible) " · " + t("visible_naked_eye") else "")
                HudButton(t("add_to_calendar"), {
                    com.dhruvaxtechnologies.xcosmo.ui.CalendarAdd.open(ctx, "🛰 " + pass.name, Astro.millisFromJd(pass.aosJd), Astro.millisFromJd(pass.losJd),
                        desc + "\n— XCosmo", pn)
                }, Modifier.fillMaxWidth(), filled = false, accent = X.Lime)
            }
            Spacer(Modifier.height(30.dp))
        }
    }
}

/** Polar plot of the sky: centre = straight up (zenith), edge = horizon, N at top. */
@Composable
fun SkyPlot(track: List<SkyPoint>, modifier: Modifier = Modifier, livePoint: Pair<Double, Double>? = null) {
    val tm = rememberTextMeasurer()
    val labelStyle = TextStyle(color = X.CyanDim, fontSize = 11.sp, fontFamily = Mono)
    Canvas(modifier) {
        val c = Offset(size.width / 2, size.height / 2)
        val R = size.minDimension / 2 * 0.9f
        fun pt(az: Double, el: Double): Offset {
            val r = (1 - el.coerceIn(0.0, 90.0) / 90.0) * R
            val a = Math.toRadians(az)
            return Offset(c.x + (r * sin(a)).toFloat(), c.y - (r * cos(a)).toFloat())
        }
        for (el in listOf(0, 30, 60)) drawCircle(X.Line, R * (1 - el / 90f), c, style = Stroke(if (el == 0) 2.5f else 1.2f,
            pathEffect = if (el == 0) null else PathEffect.dashPathEffect(floatArrayOf(8f, 8f))))
        for (az in 0 until 360 step 45) drawLine(X.Line, c, pt(az.toDouble(), 0.0), 1f)
        for ((lab, az) in listOf("N" to 0.0, "E" to 90.0, "S" to 180.0, "W" to 270.0)) {
            val p = pt(az, -6.0)
            val m = tm.measure(lab, labelStyle)
            val o = Offset(c.x + (p.x - c.x) * 1.06f - m.size.width / 2, c.y + (p.y - c.y) * 1.06f - m.size.height / 2)
            drawText(m, topLeft = o)
        }
        if (track.size >= 2) {
            val above = track.filter { it.el >= 0 }
            for (i in 1 until above.size) {
                val a = above[i - 1]; val b = above[i]
                drawLine(if (b.sunlit) X.Yellow else X.Cyan.copy(alpha = 0.6f), pt(a.az, a.el), pt(b.az, b.el), 5f)
            }
            above.firstOrNull()?.let { drawCircle(X.Lime, 8f, pt(it.az, it.el)) }
            above.lastOrNull()?.let { drawCircle(X.Rose, 8f, pt(it.az, it.el)) }
            above.maxByOrNull { it.el }?.let { drawCircle(X.Text, 6f, pt(it.az, it.el), style = Stroke(2f)) }
        } else if (track.size == 1) drawCircle(X.Violet, 9f, pt(track[0].az, track[0].el))
        livePoint?.let { (az, el) -> if (el >= 0) { drawCircle(X.Yellow, 11f, pt(az, el)); drawCircle(X.Yellow.copy(alpha = 0.3f), 22f, pt(az, el)) } }
        drawCircle(X.Cyan, 3f, c)
    }
}
