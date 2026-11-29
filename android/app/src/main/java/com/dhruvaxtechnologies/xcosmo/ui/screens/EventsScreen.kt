package com.dhruvaxtechnologies.xcosmo.ui.screens

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dhruvaxtechnologies.xcosmo.Graph
import com.dhruvaxtechnologies.xcosmo.data.Launch
import com.dhruvaxtechnologies.xcosmo.data.Net
import com.dhruvaxtechnologies.xcosmo.data.SkyEvents
import com.dhruvaxtechnologies.xcosmo.data.Sources
import com.dhruvaxtechnologies.xcosmo.i18n.LocalLang
import com.dhruvaxtechnologies.xcosmo.i18n.t
import com.dhruvaxtechnologies.xcosmo.orbit.Astro
import com.dhruvaxtechnologies.xcosmo.orbit.Observer
import com.dhruvaxtechnologies.xcosmo.ui.Fmt
import com.dhruvaxtechnologies.xcosmo.ui.Nav
import com.dhruvaxtechnologies.xcosmo.ui.Route
import com.dhruvaxtechnologies.xcosmo.ui.components.EmptyState
import com.dhruvaxtechnologies.xcosmo.ui.components.ExplainerCard
import com.dhruvaxtechnologies.xcosmo.ui.components.HudChip
import com.dhruvaxtechnologies.xcosmo.ui.components.HudPanel
import com.dhruvaxtechnologies.xcosmo.ui.components.KeyValue
import com.dhruvaxtechnologies.xcosmo.ui.components.Loading
import com.dhruvaxtechnologies.xcosmo.ui.components.ScreenHeader
import com.dhruvaxtechnologies.xcosmo.ui.components.SectionHeader
import com.dhruvaxtechnologies.xcosmo.ui.components.SourceChip
import com.dhruvaxtechnologies.xcosmo.ui.components.Stat
import com.dhruvaxtechnologies.xcosmo.ui.components.TagPill
import com.dhruvaxtechnologies.xcosmo.ui.components.openUrl
import com.dhruvaxtechnologies.xcosmo.ui.theme.Mono
import com.dhruvaxtechnologies.xcosmo.ui.theme.X
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

@Composable
fun EventsScreen(nav: Nav) {
    var sub by rememberSaveable { mutableStateOf(0) }
    val scope = rememberCoroutineScope()
    Column(Modifier.fillMaxSize()) {
        ScreenHeader(t("space_title"), t("space_sub")) {
            val pl = Graph.prefs.place.value
            com.dhruvaxtechnologies.xcosmo.ui.export.ExportAction(t("space_title"), listOf("launches", "sky-events", "deep-space", "space-weather")[sub.coerceIn(0, 3)]) {
                when (sub) {
                    0 -> Graph.launches.state.value.let { st -> listOf(com.dhruvaxtechnologies.xcosmo.ui.export.Tables.launches(st.upcoming, "Upcoming launches"), com.dhruvaxtechnologies.xcosmo.ui.export.Tables.launches(st.previous, "Recent launches")) }
                    1 -> listOf(com.dhruvaxtechnologies.xcosmo.ui.export.Tables.skyEvents(SkyEvents.upcoming(System.currentTimeMillis(), 400, pl?.let { com.dhruvaxtechnologies.xcosmo.orbit.Observer(it.lat, it.lon, it.altM / 1000) })))
                    2 -> Graph.deep.state.value.let { d -> com.dhruvaxtechnologies.xcosmo.ui.export.Tables.deepSpace(d.approaches, d.sentry, d.fireballs, d.comets) }
                    else -> com.dhruvaxtechnologies.xcosmo.ui.export.Tables.weather(Graph.deep.state.value.weather)
                }
            }
            IconButton(onClick = { scope.launch { Graph.launches.load(force = true) }; scope.launch { Graph.deep.load(force = true) } }) {
                Icon(Icons.Filled.Refresh, t("refresh"), tint = X.TextDim)
            }
        }
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 14.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("launches", "sky_events", "deep_space", "space_weather").forEachIndexed { i, k -> HudChip(t(k), sub == i, { sub = i }, X.Cyan) }
        }
        when (sub) {
            0 -> LaunchesTab(nav)
            1 -> SkyEventsTab()
            2 -> DeepSpaceTab()
            else -> WeatherTab()
        }
    }
}

// ------------------------------------------------------------------ launches
@Composable
private fun LaunchesTab(nav: Nav) {
    val st by Graph.launches.state.collectAsStateWithLifecycle()
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var onlyIndia by rememberSaveable { mutableStateOf(false) }
    var showPast by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) { while (true) { delay(1000); now = System.currentTimeMillis() } }
    val list = (if (showPast) st.previous else st.upcoming).filter { !onlyIndia || it.isIndian }
    val byDay = list.groupBy { Fmt.dayKey(it.netMs) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)) {
        item {
            val today = st.upcoming.count { Fmt.dayKey(it.netMs) == Fmt.dayKey(now) } + st.previous.count { Fmt.dayKey(it.netMs) == Fmt.dayKey(now) }
            val week = st.upcoming.count { it.netMs < now + 7 * 86400_000L }
            HudPanel(Modifier.fillMaxWidth()) {
                Row(Modifier.fillMaxWidth()) {
                    Stat(t("today"), today.toString(), Modifier.weight(1f), X.Cyan)
                    Stat(t("next_7_days"), week.toString(), Modifier.weight(1f), X.Violet)
                    Stat(t("this_year"), st.yearCount?.toString() ?: "—", Modifier.weight(1f), X.Amber)
                }
                Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    HudChip(t("upcoming"), !showPast, { showPast = false })
                    HudChip(t("recent_launches"), showPast, { showPast = true })
                    HudChip("🇮🇳 " + t("india"), onlyIndia, { onlyIndia = !onlyIndia }, X.Amber)
                }
                Spacer(Modifier.height(6.dp))
                SourceChip(Sources.launchLibrary, label = t("source") + ": Launch Library 2" + if (st.fromMirror) " (mirror)" else "")
            }
        }
        if (st.loading && list.isEmpty()) item { Loading(t("loading_launches")) }
        st.error?.let { e -> if (list.isEmpty()) item { EmptyState(t("launches_unavailable"), e) } }
        byDay.forEach { (day, ls) ->
            item(key = "d$day") { SectionHeader(Fmt.date(ls.first().netMs) + " · " + t("launch_count", ls.size.toString())) }
            items(ls, key = { it.id }) { l -> LaunchCard(l, now) { nav.push(Route.LaunchDetail(l.id)) } }
        }
        item { Spacer(Modifier.height(30.dp)) }
    }
}

@Composable
private fun LaunchCard(l: Launch, now: Long, onClick: () -> Unit) {
    val statusColor = when (l.statusAbbrev.lowercase()) {
        "go" -> X.Lime; "success" -> X.Lime; "failure", "partial failure" -> X.Rose; "hold" -> X.Amber; "in flight" -> X.Cyan
        else -> X.TextDim
    }
    HudPanel(Modifier.fillMaxWidth().padding(vertical = 5.dp), accent = if (l.isIndian) X.Amber else X.Cyan, onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            RemoteImage(l.imageUrl, Modifier.size(56.dp).clip(RoundedCornerShape(6.dp)))
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(l.name, style = MaterialTheme.typography.titleSmall, color = X.Text, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(l.provider + " · " + l.location.substringBefore(","), style = MaterialTheme.typography.bodySmall, color = X.TextDim, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    TagPill(l.statusAbbrev.ifBlank { l.status }, statusColor)
                    if (l.orbit.isNotBlank()) TagPill(l.orbit, X.Violet)
                    if (l.webcastLive) TagPill("LIVE", X.Rose)
                }
            }
        }
        Row(Modifier.padding(top = 6.dp)) {
            Text(Fmt.dateTime(l.netMs) + if (l.netPrecision.isNotBlank() && !l.netPrecision.contains("Second", true) && !l.netPrecision.contains("Minute", true)) " (${l.netPrecision})" else "",
                style = MaterialTheme.typography.labelSmall, color = X.TextDim, modifier = Modifier.weight(1f))
            Text(Fmt.countdown(l.netMs, now), style = MaterialTheme.typography.labelSmall.copy(fontFamily = Mono), color = if (l.netMs > now) X.Cyan else X.TextFaint)
        }
    }
}

@Composable
fun LaunchDetailScreen(nav: Nav, id: String) {
    val st by Graph.launches.state.collectAsStateWithLifecycle()
    val l = (st.upcoming + st.previous).firstOrNull { it.id == id }
    val lang = LocalLang.current
    val ctx = androidx.compose.ui.platform.LocalContext.current
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { delay(1000); now = System.currentTimeMillis() } }
    Column(Modifier.fillMaxSize()) {
        ScreenHeader(l?.name ?: t("launch"), l?.provider, onBack = { nav.pop() })
        if (l == null) { EmptyState(t("launch"), t("launch_gone")); return@Column }
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 14.dp)) {
            if (l.imageUrl != null) RemoteImage(l.imageUrl, Modifier.fillMaxWidth().height(190.dp).clip(RoundedCornerShape(10.dp)), ContentScale.Crop)
            HudPanel(Modifier.fillMaxWidth().padding(top = 10.dp)) {
                Text(Fmt.countdown(l.netMs, now), style = MaterialTheme.typography.displaySmall.copy(fontFamily = Mono), color = X.Cyan)
                Text(Fmt.dateTime(l.netMs) + " " + Fmt.zoneLabel, style = MaterialTheme.typography.bodyMedium, color = X.TextDim)
                if (l.windowEndMs > l.windowStartMs) Text(t("window") + ": " + Fmt.time(l.windowStartMs) + " – " + Fmt.time(l.windowEndMs),
                    style = MaterialTheme.typography.bodySmall, color = X.TextDim)
            }
            ExplainerCard(Graph.feed.explainer("launch:${l.id}", lang), Modifier.padding(top = 10.dp))
            SectionHeader(t("mission"))
            HudPanel(Modifier.fillMaxWidth()) {
                KeyValue(t("rocket"), l.rocket)
                KeyValue(t("mission"), l.mission.ifBlank { "—" })
                KeyValue(t("mission_type"), l.missionType.ifBlank { "—" })
                KeyValue(t("orbit"), l.orbit.ifBlank { "—" })
                KeyValue(t("status"), l.status)
                l.probability?.let { if (it >= 0) KeyValue(t("weather_go"), "$it%") }
                KeyValue(t("pad"), l.pad)
                KeyValue(t("location"), l.location)
                if (l.missionDesc.isNotBlank()) { Spacer(Modifier.height(8.dp)); Text(l.missionDesc, style = MaterialTheme.typography.bodyMedium, color = X.Text) }
                Spacer(Modifier.height(8.dp))
                SourceChip(Sources.launchLibrary)
            }
            val pl = Graph.prefs.place.value
            if (pl != null && l.padLat != null && l.padLon != null) {
                SectionHeader(t("from_you"))
                HudPanel(Modifier.fillMaxWidth()) {
                    val ang = Astro.centralAngle(pl.lat, pl.lon, l.padLat, l.padLon)
                    val km = ang * Math.PI / 180 * 6371
                    val brg = bearing(pl.lat, pl.lon, l.padLat, l.padLon)
                    KeyValue(t("distance"), Fmt.km(km))
                    KeyValue(t("direction"), Astro.compass(brg) + " (" + Fmt.deg(brg) + ")")
                    if (km < 1200) Text(t("launch_maybe_visible"), style = MaterialTheme.typography.bodySmall, color = X.Lime)
                }
            }
            Spacer(Modifier.height(10.dp))
            if (l.netMs > now) {
                com.dhruvaxtechnologies.xcosmo.ui.components.HudButton(t("add_to_calendar"), {
                    com.dhruvaxtechnologies.xcosmo.ui.CalendarAdd.open(ctx, "🚀 " + l.name, l.netMs, maxOf(l.windowEndMs, l.netMs + 30 * 60_000),
                        listOf(l.provider, l.rocket, l.mission, l.orbit, l.pageUrl).filter { it.isNotBlank() }.joinToString("\n") + "\n— XCosmo", l.location)
                }, Modifier.fillMaxWidth(), accent = X.Lime)
                Spacer(Modifier.height(8.dp))
            }
            com.dhruvaxtechnologies.xcosmo.ui.components.HudButton(t("search_webcast"), {
                openUrl(ctx, "https://www.youtube.com/results?search_query=" + java.net.URLEncoder.encode(l.name + " launch live", "UTF-8"))
            }, Modifier.fillMaxWidth(), filled = false)
            Spacer(Modifier.height(30.dp))
        }
    }
}

private fun bearing(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
    val p1 = Math.toRadians(lat1); val p2 = Math.toRadians(lat2); val dl = Math.toRadians(lon2 - lon1)
    val y = Math.sin(dl) * Math.cos(p2)
    val x = Math.cos(p1) * Math.sin(p2) - Math.sin(p1) * Math.cos(p2) * Math.cos(dl)
    return (Math.toDegrees(Math.atan2(y, x)) + 360) % 360
}

// ------------------------------------------------------------------ sky events
@Composable
private fun SkyEventsTab() {
    val place by Graph.prefs.place.collectAsStateWithLifecycle()
    val lang = LocalLang.current
    val obs = place?.let { Observer(it.lat, it.lon, it.altM / 1000) }
    val now = System.currentTimeMillis()
    val events = remember(place) { SkyEvents.upcoming(now, 400, obs) }
    val jd = Astro.jdFromMillis(now)
    val age = Astro.moonAgeDays(jd)
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)) {
        item {
            HudPanel(Modifier.fillMaxWidth(), accent = X.Violet) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    MoonGlyph(Astro.moonIllumination(jd), age < 14.77, Modifier.size(54.dp))
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(t("moon_tonight"), style = MaterialTheme.typography.labelSmall, color = X.TextFaint)
                        Text(SkyEvents.moonPhaseName(age), style = MaterialTheme.typography.titleMedium, color = X.Text)
                        Text(String.format(Locale.US, "%.0f%% · %.1f d", Astro.moonIllumination(jd) * 100, age), style = MaterialTheme.typography.bodySmall, color = X.TextDim)
                    }
                }
                if (obs != null) {
                    val sunEl = Astro.sunElevation(obs, jd)
                    Text(t("sun_now", Fmt.deg(sunEl, 1)) + " · " + if (sunEl < -18) t("astro_dark") else if (sunEl < -6) t("twilight") else t("daylight"),
                        style = MaterialTheme.typography.bodySmall, color = X.TextDim, modifier = Modifier.padding(top = 6.dp))
                }
            }
        }
        items(events, key = { it.id }) { ev ->
            HudPanel(Modifier.fillMaxWidth().padding(vertical = 5.dp), accent = if (ev.kind == "meteor") X.Cyan else X.Amber) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(ev.title, style = MaterialTheme.typography.titleSmall, color = X.Text, modifier = Modifier.weight(1f))
                    Text(Fmt.dateYear(ev.timeMs), style = MaterialTheme.typography.labelSmall, color = X.Cyan)
                }
                Text(ev.detail, style = MaterialTheme.typography.bodySmall, color = X.TextDim)
                ev.shower?.let { s ->
                    Text(t("active_between", s.activeFrom, s.activeTo) + " · " + t("moon_lit", String.format(Locale.US, "%.0f%%", ev.moonIllum * 100)),
                        style = MaterialTheme.typography.bodySmall, color = X.TextDim)
                    ev.radiantAltAtPeak?.let { alt ->
                        Text(if (alt > 0) t("radiant_alt", Fmt.deg(alt)) else t("radiant_below"), style = MaterialTheme.typography.bodySmall,
                            color = if (alt > 20) X.Lime else X.Amber)
                    }
                }
                ev.eclipse?.let { e -> Text(t("greatest_eclipse", e.timeUtc + " UTC"), style = MaterialTheme.typography.bodySmall, color = X.TextDim) }
                ExplainerCard(Graph.feed.explainer("event:${ev.id}", lang), Modifier.padding(top = 6.dp))
                Spacer(Modifier.height(6.dp))
                SourceChip(ev.source)
            }
        }
        item { Spacer(Modifier.height(30.dp)) }
    }
}

@Composable
private fun MoonGlyph(illum: Double, waxing: Boolean, modifier: Modifier) {
    Canvas(modifier) {
        val r = size.minDimension / 2
        drawCircle(X.Deep, r)
        drawCircle(X.TextFaint, r, style = Stroke(1.5f))
        // lit disc, then a dark disc slid sideways: overlap shrinks as illumination grows
        drawCircle(X.Text.copy(alpha = 0.9f), r * 0.98f)
        val d = (2 * r * illum).toFloat() * (if (waxing) -1f else 1f)
        drawCircle(X.Deep, r * 0.98f, Offset(center.x + d, center.y))
        drawCircle(X.TextFaint, r, style = Stroke(1.5f))
    }
}

// ------------------------------------------------------------------ deep space
@Composable
private fun DeepSpaceTab() {
    val st by Graph.deep.state.collectAsStateWithLifecycle()
    val now = System.currentTimeMillis()
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)) {
        item {
            HudPanel(Modifier.fillMaxWidth(), accent = X.Violet) {
                Text(t("deep_explain"), style = MaterialTheme.typography.bodyMedium, color = X.TextDim)
            }
        }
        if (st.loading && st.approaches.isEmpty()) item { Loading(t("loading")) }
        if (st.errors.isNotEmpty()) item { Text(t("some_sources_failed") + ": " + st.errors.joinToString("; ").take(300), style = MaterialTheme.typography.bodySmall, color = X.Amber, modifier = Modifier.padding(top = 6.dp)) }
        item { SectionHeader(t("close_approaches"), accent = X.Violet) }
        val upcoming = st.approaches.filter { it.timeMs >= now - 86400_000L }
        if (upcoming.isEmpty() && !st.loading) item { Text(t("none_listed"), color = X.TextDim) }
        items(upcoming.take(40), key = { "ca" + it.des + it.timeMs }) { a ->
            Row(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
                Column(Modifier.weight(1f)) {
                    Text(a.fullName, style = MaterialTheme.typography.titleSmall, color = X.Text, maxLines = 1)
                    Text(Fmt.dateTime(a.timeMs) + " · " + Fmt.speed(a.vRelKmS) + " · " + t("size") + " " + a.sizeLabel,
                        style = MaterialTheme.typography.bodySmall, color = X.TextDim)
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(String.format(Locale.US, "%.2f LD", a.distLd), style = MaterialTheme.typography.titleSmall.copy(fontFamily = Mono),
                        color = if (a.distLd < 1) X.Rose else if (a.distLd < 5) X.Amber else X.Cyan)
                    Text(Fmt.km(a.distKm), style = MaterialTheme.typography.labelSmall, color = X.TextFaint)
                }
            }
        }
        item { SourceChip(Sources.jplCad, Modifier.padding(vertical = 4.dp)); Text(t("ld_explain"), style = MaterialTheme.typography.bodySmall, color = X.TextFaint) }

        item { SectionHeader(t("comets"), accent = X.Lime) }
        if (st.comets.isEmpty() && !st.loading) item { Text(t("none_listed"), color = X.TextDim) }
        items(st.comets, key = { "co" + it.name }) { c ->
            Row(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
                Column(Modifier.weight(1f)) {
                    Text(c.name, style = MaterialTheme.typography.titleSmall, color = X.Text, maxLines = 1)
                    Text(t("perihelion") + " " + Fmt.dateYear(c.perihelionMs) + String.format(Locale.US, " · q %.2f AU", c.qAu),
                        style = MaterialTheme.typography.bodySmall, color = X.TextDim)
                }
                c.m1?.let { Text(String.format(Locale.US, "M1 %.1f", it), style = MaterialTheme.typography.labelSmall, color = X.Lime) }
            }
        }
        item { SourceChip(Sources.jplSbdb, Modifier.padding(vertical = 4.dp)) }

        item { SectionHeader(t("impact_watch"), accent = X.Rose) }
        items(st.sentry, key = { "se" + it.des }) { s ->
            Row(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
                Column(Modifier.weight(1f)) {
                    Text(s.fullName, style = MaterialTheme.typography.titleSmall, color = X.Text, maxLines = 1)
                    Text(t("years") + " " + s.range + (s.diameterKm?.let { " · " + String.format(Locale.US, "%.0f m", it * 1000) } ?: ""),
                        style = MaterialTheme.typography.bodySmall, color = X.TextDim)
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(Fmt.prob(s.impactProb), style = MaterialTheme.typography.labelSmall, color = X.Amber)
                    Text("Torino ${s.torinoMax}", style = MaterialTheme.typography.labelSmall, color = if (s.torinoMax > 0) X.Rose else X.TextFaint)
                }
            }
        }
        item { SourceChip(Sources.jplSentry, Modifier.padding(vertical = 4.dp)) }

        item { SectionHeader(t("fireballs"), accent = X.Orange) }
        items(st.fireballs.take(15), key = { "fb" + it.timeMs }) { f ->
            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                Text(Fmt.dateYear(f.timeMs), style = MaterialTheme.typography.bodySmall, color = X.Text, modifier = Modifier.weight(1f))
                Text(if (f.lat != null && f.lon != null) Fmt.latLon(f.lat, f.lon) else t("location_unknown"), style = MaterialTheme.typography.bodySmall,
                    color = X.TextDim, modifier = Modifier.weight(1.4f))
                Text(f.energyKt?.let { String.format(Locale.US, "%.2f kt", it) } ?: "", style = MaterialTheme.typography.bodySmall, color = X.Orange)
            }
        }
        item { SourceChip(Sources.jplFireball, Modifier.padding(vertical = 4.dp)) }
        item { Spacer(Modifier.height(30.dp)) }
    }
}

// ------------------------------------------------------------------ space weather
@Composable
private fun WeatherTab() {
    val st by Graph.deep.state.collectAsStateWithLifecycle()
    val w = st.weather
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 14.dp, vertical = 6.dp)) {
        if (w == null) { if (st.loading) Loading(t("loading")) else EmptyState(t("no_data_yet"), t("pull_refresh")); return@Column }
        HudPanel(Modifier.fillMaxWidth(), accent = kpColor(w.kpNow ?: 0.0)) {
            Text(t("kp_index"), style = MaterialTheme.typography.labelSmall, color = X.TextFaint)
            Text(w.kpNow?.let { String.format(Locale.US, "Kp %.1f", it) } ?: "—", style = MaterialTheme.typography.displaySmall, color = kpColor(w.kpNow ?: 0.0))
            Text(kpLabel(w.kpNow ?: 0.0), style = MaterialTheme.typography.bodyMedium, color = X.Text)
            if (w.kpTime > 0) Text(Fmt.dateTime(w.kpTime), style = MaterialTheme.typography.labelSmall, color = X.TextFaint)
            Canvas(Modifier.fillMaxWidth().height(80.dp).padding(top = 8.dp)) {
                val pts = w.kpRecent
                if (pts.size > 1) {
                    val t0 = pts.first().first; val t1 = pts.last().first
                    for (i in 1 until pts.size) {
                        val a = pts[i - 1]; val b = pts[i]
                        fun x(t: Long) = ((t - t0).toFloat() / (t1 - t0).coerceAtLeast(1)) * size.width
                        fun y(v: Double) = size.height - (v / 9.0).toFloat() * size.height
                        drawLine(kpColor(b.second), Offset(x(a.first), y(a.second)), Offset(x(b.first), y(b.second)), 3f)
                    }
                    drawLine(X.Amber.copy(alpha = 0.5f), Offset(0f, size.height - 5 / 9f * size.height), Offset(size.width, size.height - 5 / 9f * size.height), 1f)
                }
            }
            Text(t("kp_explain"), style = MaterialTheme.typography.bodySmall, color = X.TextDim)
            Spacer(Modifier.height(6.dp)); SourceChip(Sources.swpc)
        }
        SectionHeader(t("solar_flares"), accent = X.Amber)
        HudPanel(Modifier.fillMaxWidth(), accent = X.Amber) {
            if (w.flares.isEmpty()) Text(t("no_flares"), color = X.TextDim)
            w.flares.take(12).forEach { (_, c, m) ->
                Row(Modifier.padding(vertical = 3.dp)) {
                    Text(Fmt.dateTime(m), style = MaterialTheme.typography.bodySmall, color = X.Text, modifier = Modifier.weight(1f))
                    Text(c, style = MaterialTheme.typography.bodySmall.copy(fontFamily = Mono), color = when (c.firstOrNull()) { 'X' -> X.Rose; 'M' -> X.Amber; else -> X.TextDim })
                }
            }
            Text(t("flare_explain"), style = MaterialTheme.typography.bodySmall, color = X.TextDim, modifier = Modifier.padding(top = 6.dp))
            Spacer(Modifier.height(6.dp)); SourceChip(Sources.swpc)
        }
        Spacer(Modifier.height(30.dp))
    }
}

private fun kpColor(kp: Double) = when { kp >= 7 -> X.Rose; kp >= 5 -> X.Amber; kp >= 4 -> X.Yellow; else -> X.Lime }

@Composable
private fun kpLabel(kp: Double): String = when {
    kp >= 8 -> t("kp_severe"); kp >= 7 -> t("kp_strong"); kp >= 6 -> t("kp_moderate"); kp >= 5 -> t("kp_minor"); kp >= 4 -> t("kp_active"); else -> t("kp_quiet")
}

// ------------------------------------------------------------------ tiny image loader
private object ImageCache {
    val mem = object : LruCache<String, Bitmap>(24 * 1024 * 1024) { override fun sizeOf(key: String, value: Bitmap) = value.byteCount }
}

@Composable
fun RemoteImage(url: String?, modifier: Modifier, scale: ContentScale = ContentScale.Crop) {
    val bmp by produceState<Bitmap?>(initialValue = url?.let { ImageCache.mem.get(it) }, url) {
        if (url == null || value != null) return@produceState
        value = withContext(Dispatchers.IO) {
            runCatching {
                val c = URL(url).openConnection() as HttpURLConnection
                c.connectTimeout = 10000; c.readTimeout = 15000
                c.setRequestProperty("User-Agent", Net.userAgent)
                val bytes = c.inputStream.use { it.readBytes() }
                c.disconnect()
                val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
                var sample = 1
                while (opts.outWidth / sample > 900) sample *= 2
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
            }.getOrNull()?.also { ImageCache.mem.put(url, it) }
        }
    }
    Box(modifier.background(X.Deep), contentAlignment = Alignment.Center) {
        val b = bmp
        if (b != null) Image(b.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = scale)
        else com.dhruvaxtechnologies.xcosmo.ui.components.GlyphRing(28.dp, color = X.CyanDim)
    }
}
