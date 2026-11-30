package com.dhruvaxtechnologies.xcosmo.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FilterAlt
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dhruvaxtechnologies.xcosmo.Graph
import com.dhruvaxtechnologies.xcosmo.data.Sources
import com.dhruvaxtechnologies.xcosmo.i18n.t
import com.dhruvaxtechnologies.xcosmo.orbit.Astro
import com.dhruvaxtechnologies.xcosmo.orbit.Live
import com.dhruvaxtechnologies.xcosmo.orbit.LiveState
import com.dhruvaxtechnologies.xcosmo.orbit.Observer
import com.dhruvaxtechnologies.xcosmo.ui.Fmt
import com.dhruvaxtechnologies.xcosmo.ui.Nav
import com.dhruvaxtechnologies.xcosmo.ui.Route
import com.dhruvaxtechnologies.xcosmo.ui.Tab
import com.dhruvaxtechnologies.xcosmo.ui.components.GlyphRing
import com.dhruvaxtechnologies.xcosmo.ui.components.HudChip
import com.dhruvaxtechnologies.xcosmo.ui.components.HudPanel
import com.dhruvaxtechnologies.xcosmo.ui.components.SourceChip
import com.dhruvaxtechnologies.xcosmo.ui.components.Stat
import com.dhruvaxtechnologies.xcosmo.ui.components.TagPill
import com.dhruvaxtechnologies.xcosmo.ui.globe.GlobeHost
import com.dhruvaxtechnologies.xcosmo.ui.theme.Mono
import com.dhruvaxtechnologies.xcosmo.ui.theme.X
import kotlinx.coroutines.delay
import org.json.JSONObject
import kotlin.math.roundToInt

@Composable
fun OrbitScreen(nav: Nav) {
    val p = Graph.prefs
    val catVersion by Graph.catalog.version.collectAsStateWithLifecycle()
    val catStatus by Graph.catalog.status.collectAsStateWithLifecycle()
    val stats by GlobeHost.stats.collectAsStateWithLifecycle()
    val loaded by GlobeHost.loaded.collectAsStateWithLifecycle()
    val selected by GlobeHost.selected.collectAsStateWithLifecycle()
    val simMs by GlobeHost.simTimeMs.collectAsStateWithLifecycle()
    val place by p.place.collectAsStateWithLifecycle()
    val pins by p.pins.collectAsStateWithLifecycle()
    val above by Graph.passes.above.collectAsStateWithLifecycle()
    val fLeo by p.filterLeo.collectAsStateWithLifecycle()
    val fMeo by p.filterMeo.collectAsStateWithLifecycle()
    val fGeo by p.filterGeo.collectAsStateWithLifecycle()
    val fHeo by p.filterHeo.collectAsStateWithLifecycle()
    val fPay by p.filterPayload.collectAsStateWithLifecycle()
    val fDeb by p.filterDebris.collectAsStateWithLifecycle()
    val fRb by p.filterRocket.collectAsStateWithLifecycle()
    val fSta by p.filterStation.collectAsStateWithLifecycle()
    val borders by p.globeBorders.collectAsStateWithLifecycle()
    val rings by p.globeRings.collectAsStateWithLifecycle()
    var showFilters by remember { mutableStateOf(false) }
    var offsetMin by remember { mutableFloatStateOf(0f) }
    var speed by remember { mutableIntStateOf(1) }
    var group by remember { mutableStateOf<String?>(null) }
    val custom by com.dhruvaxtechnologies.xcosmo.data.HpopService.onGlobe.collectAsStateWithLifecycle()
    val onlyCustom by com.dhruvaxtechnologies.xcosmo.data.HpopService.onlyCustom.collectAsStateWithLifecycle()
    val jump by com.dhruvaxtechnologies.xcosmo.data.HpopService.jump.collectAsStateWithLifecycle()
    LaunchedEffect(jump) {
        jump?.let { j ->
            offsetMin = ((j - System.currentTimeMillis()) / 60000.0).roundToInt().toFloat()
            GlobeHost.js("XCG.setTime(${offsetMin.roundToInt()},$speed)")
            com.dhruvaxtechnologies.xcosmo.data.HpopService.jump.value = null
        }
    }

    // ---- push state into the globe ----
    LaunchedEffect(catVersion) { GlobeHost.loadCatalog(catVersion, Graph.catalog.globeFile) }
    LaunchedEffect(fLeo, fMeo, fGeo, fHeo, fPay, fDeb, fRb, fSta, group) {
        val o = JSONObject().put("LEO", fLeo).put("MEO", fMeo).put("GEO", fGeo).put("HEO", fHeo)
            .put("payload", fPay).put("debris", fDeb).put("rocket", fRb).put("station", fSta).put("group", group ?: JSONObject.NULL)
        GlobeHost.jsSticky("filter", "XCG.setFilter($o)")
    }
    LaunchedEffect(pins) { GlobeHost.jsSticky("pins", "XCG.setPinned([${pins.joinToString(",")}])") }
    LaunchedEffect(place) {
        place?.let {
            val r = Astro.visibilityRadiusDeg(550.0, 10.0)
            GlobeHost.jsSticky("obs", "XCG.setObserver(${it.lat},${it.lon},$r)")
        }
    }
    LaunchedEffect(borders, rings) { GlobeHost.jsSticky("borders", "XCG.setBorders($borders);XCG.setRings($rings)") }
    LaunchedEffect(nav.globeFocus, loaded) {
        val f = nav.globeFocus
        if (f != null && loaded > 0) {
            if (nav.globeSolo) { nav.soloId = f; nav.soloLabel = null; GlobeHost.jsSticky("solo", "XCG.setFilter({onlyIds:[$f]})") }
            else if (nav.soloId != null) { nav.soloId = null; GlobeHost.jsSticky("solo", "XCG.setFilter({onlyIds:null})") }
            GlobeHost.js("XCG.select($f,true)"); GlobeHost.selected.value = f; nav.globeFocus = null
        }
    }
    LaunchedEffect(catVersion, place) {
        while (true) {
            if (Graph.catalog.size > 0) place?.let { runCatching { Graph.passes.aboveNow(Observer(it.lat, it.lon, it.altM / 1000)) } }
            delay(60_000)
        }
    }

    Box(Modifier.fillMaxSize()) {

        val gone by GlobeHost.failures.collectAsStateWithLifecycle()
        // loading veil until the globe has its objects
        if (gone >= 3) {
            Column(Modifier.align(Alignment.Center).padding(30.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                GlyphRing(90.dp, color = X.Amber, speedMs = 8000)
                Text(t("globe_unavailable"), style = MaterialTheme.typography.bodyMedium, color = X.TextDim)
            }
        } else if (loaded == 0) {
            Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                GlyphRing(120.dp, speedMs = 5000)
                Spacer(Modifier.height(12.dp))
                Text(if (catStatus.loading) t("downloading_orbits") + " " + catStatus.message else t("initialising_globe"),
                    style = MaterialTheme.typography.bodyMedium, color = X.TextDim)
                catStatus.error?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = X.Rose) }
            }
        }

        // ---- top HUD ----
        Column(Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(X.Void.copy(alpha = 0.85f), Color.Transparent))).padding(horizontal = 14.dp, vertical = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                GlyphRing(30.dp, speedMs = 16000)
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    Text("XCOSMO", style = MaterialTheme.typography.headlineSmall, color = X.Text)
                    val live = offsetMin == 0f && speed == 1
                    Text((if (live) "● LIVE  " else "◌ SIM  ") + Fmt.timeSec(simMs) + " " + Fmt.zoneLabel + "  ·  " + Fmt.date(simMs),
                        style = MaterialTheme.typography.labelSmall, color = if (live) X.Lime else X.Amber)
                }
                IconButton(onClick = { showFilters = !showFilters }) { Icon(Icons.Filled.FilterAlt, t("filters"), tint = if (showFilters) X.Cyan else X.TextDim) }
                IconButton(onClick = { GlobeHost.js("XCG.resetView()") }) { Icon(Icons.Filled.CenterFocusStrong, t("reset_view"), tint = X.TextDim) }
                com.dhruvaxtechnologies.xcosmo.ui.export.ExportAction("XCosmo — 3-D globe", "globe", null)
                IconButton(onClick = { nav.push(Route.Settings) }) { Icon(Icons.Filled.Settings, t("settings"), tint = X.TextDim) }
            }
            // regime counters (also act as quick filters)
            Row(Modifier.fillMaxWidth().padding(top = 6.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                HudChip("LEO ${stats.leo}", fLeo, { p.setFilter("LEO", !fLeo) }, X.Cyan)
                HudChip("MEO ${stats.meo}", fMeo, { p.setFilter("MEO", !fMeo) }, X.Amber)
                HudChip("GEO ${stats.geo}", fGeo, { p.setFilter("GEO", !fGeo) }, X.Violet)
                HudChip("HEO ${stats.heo}", fHeo, { p.setFilter("HEO", !fHeo) }, X.Lime)
            }
            custom?.let { c ->
                Row(Modifier.padding(top = 6.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    HudChip("◆ " + c.input.name, true, { GlobeHost.js("XCG.focusCustom()") }, X.Rose)
                    HudChip(t("hide_catalog"), onlyCustom, { com.dhruvaxtechnologies.xcosmo.data.HpopService.setOnlyCustom(!onlyCustom) }, X.Violet)
                    HudChip(t("remove"), false, { com.dhruvaxtechnologies.xcosmo.data.HpopService.removeFromGlobe() }, X.TextDim)
                }
            }
            nav.soloId?.let { sid ->
                Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    HudChip(nav.soloLabel ?: t("only_this", Graph.catalog.get(sid)?.name ?: "#$sid"), true, {}, X.Yellow)
                    HudChip(t("show_all"), false, {
                        nav.soloId = null; nav.soloLabel = null; GlobeHost.jsSticky("solo", "XCG.setFilter({onlyIds:null})")
                    }, X.Cyan)
                }
            }
            AnimatedVisibility(showFilters) {
                HudPanel(Modifier.fillMaxWidth().padding(top = 8.dp), padding = androidx.compose.foundation.layout.PaddingValues(10.dp)) {
                    Text(t("object_types").uppercase(), style = MaterialTheme.typography.labelSmall, color = X.TextFaint)
                    Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        HudChip(t("payloads"), fPay, { p.setFilter("payload", !fPay) }, X.Cyan)
                        HudChip(t("debris") + " ${stats.debris}", fDeb, { p.setFilter("debris", !fDeb) }, X.Rose)
                        HudChip(t("rocket_bodies") + " ${stats.rocket}", fRb, { p.setFilter("rocket", !fRb) }, X.Orange)
                        HudChip(t("stations"), fSta, { p.setFilter("station", !fSta) }, Color.White)
                    }
                    Text(t("families").uppercase(), style = MaterialTheme.typography.labelSmall, color = X.TextFaint)
                    Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        for ((g, label) in listOf(null to t("all"), "isro" to "ISRO", "starlink" to "Starlink", "oneweb" to "OneWeb",
                            "gnss" to t("navigation"), "weather" to t("weather"), "stations" to t("stations"), "last-30-days" to t("new_launches"))) {
                            HudChip(label, group == g, { group = g }, X.Violet)
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        HudChip(t("borders"), borders, { p.setGlobeBorders(!borders) }, X.Indigo)
                        HudChip(t("orbit_rings"), rings, { p.setGlobeRings(!rings) }, X.Indigo)
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(t("shown_of", stats.shown.toString(), stats.total.toString()), style = MaterialTheme.typography.labelSmall, color = X.CyanDim)
                    Spacer(Modifier.height(4.dp))
                    SourceChip(Sources.celestrakGp)
                }
            }
        }

        // ---- right column: location + above-me ----
        Column(Modifier.align(Alignment.CenterEnd).padding(end = 10.dp), horizontalAlignment = Alignment.End) {
            RoundTool(Icons.Filled.MyLocation, t("my_location")) {
                if (place != null) GlobeHost.js("XCG.focusObserver()") else nav.tab = Tab.PASSES
            }
            Spacer(Modifier.height(10.dp))
            RoundTool(Icons.Filled.Visibility, t("sky_view")) { nav.push(Route.SkyView(selected)) }
        }

        // ---- bottom: selected object or above-me + time machine ----
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp)) {
            val sel = selected
            AnimatedVisibility(sel != null, enter = slideInVertically { it } + fadeIn(), exit = slideOutVertically { it } + fadeOut()) {
                if (sel != null) SelectedCard(nav, sel, simMs, onClose = { GlobeHost.js("XCG.clearSelection()"); GlobeHost.selected.value = null })
            }
            if (sel == null && place != null && above != null) {
                val a = above!!
                HudPanel(Modifier.fillMaxWidth(), onClick = { nav.tab = Tab.PASSES }, padding = androidx.compose.foundation.layout.PaddingValues(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(t("above_you_now", place!!.name).uppercase(), style = MaterialTheme.typography.labelSmall, color = X.CyanDim, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(t("objects_count", a.count.toString()), style = MaterialTheme.typography.titleLarge, color = X.Text)
                            Text("LEO ${a.leo} · MEO ${a.meo} · GEO ${a.geo} · ${t("debris")} ${a.debris}" +
                                if (a.visibleNow > 0) " · ${t("sunlit_now", a.visibleNow.toString())}" else "",
                                style = MaterialTheme.typography.bodySmall, color = X.TextDim)
                        }
                        Text("›", style = MaterialTheme.typography.displaySmall, color = X.Cyan)
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            val now0 = System.currentTimeMillis()
            val range = custom?.let { c ->
                minOf(-720f, ((c.startMs - now0) / 60000f)) .. maxOf(720f, ((c.endMs - now0) / 60000f))
            } ?: (-720f..720f)
            TimeMachine(offsetMin, speed, range,
                onOffset = { offsetMin = it; GlobeHost.js("XCG.setTime(${it.roundToInt()},${speed})") },
                onSpeed = { speed = it; GlobeHost.js("XCG.setTime(${offsetMin.roundToInt()},$it)") },
                onLive = { offsetMin = 0f; speed = 1; GlobeHost.js("XCG.setTime(0,1)") })
        }
    }
}

@Composable
private fun RoundTool(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    Box(Modifier.size(46.dp).clip(CircleShape).background(X.Panel.copy(alpha = 0.85f)).border(1.dp, X.Cyan.copy(alpha = 0.6f), CircleShape)
        .clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(icon, label, tint = X.Cyan, modifier = Modifier.size(22.dp))
    }
}

/** ±12 h time scrubber with playback speeds. */
@Composable
private fun TimeMachine(offsetMin: Float, speed: Int, range: ClosedFloatingPointRange<Float>, onOffset: (Float) -> Unit, onSpeed: (Int) -> Unit, onLive: () -> Unit) {
    HudPanel(Modifier.fillMaxWidth(), accent = X.Violet, padding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(t("time_machine").uppercase(), style = MaterialTheme.typography.labelSmall, color = X.Violet, modifier = Modifier.weight(1f))
            val h = (offsetMin / 60f)
            Text(if (offsetMin == 0f) "NOW" else if (kotlin.math.abs(h) > 48f) String.format(java.util.Locale.US, "%+.1f d", h / 24f) else String.format(java.util.Locale.US, "%+.1f h", h), style = MaterialTheme.typography.labelSmall.copy(fontFamily = Mono), color = X.Text)
            Spacer(Modifier.width(10.dp))
            for (s in listOf(1, 60, 600)) {
                Text("${s}×", style = MaterialTheme.typography.labelSmall, color = if (speed == s) X.Void else X.TextDim,
                    modifier = Modifier.padding(horizontal = 2.dp).clip(RoundedCornerShape(3.dp))
                        .background(if (speed == s) X.Violet else Color.Transparent).clickable { onSpeed(s) }.padding(horizontal = 6.dp, vertical = 2.dp))
            }
            Spacer(Modifier.width(6.dp))
            Text("LIVE", style = MaterialTheme.typography.labelSmall, color = X.Lime,
                modifier = Modifier.clip(RoundedCornerShape(3.dp)).border(1.dp, X.Lime, RoundedCornerShape(3.dp)).clickable { onLive() }.padding(horizontal = 6.dp, vertical = 2.dp))
        }
        Slider(value = offsetMin, onValueChange = { onOffset((it / 10f).roundToInt() * 10f) }, valueRange = range,
            colors = SliderDefaults.colors(thumbColor = X.Cyan, activeTrackColor = X.Violet, inactiveTrackColor = X.Line),
            modifier = Modifier.height(30.dp))
    }
}

@Composable
private fun SelectedCard(nav: Nav, id: Int, simMs: Long, onClose: () -> Unit) {
    val e = remember(id, Graph.catalog.version.value) { Graph.catalog.get(id) }
    val place by Graph.prefs.place.collectAsStateWithLifecycle()
    val pins by Graph.prefs.pins.collectAsStateWithLifecycle()
    var live by remember(id) { mutableStateOf<LiveState?>(null) }
    val sgp = remember(id, e) { e?.let { runCatching { it.sgp4() }.getOrNull() } }
    LaunchedEffect(id, simMs / 1000) {
        val obs = place?.let { Observer(it.lat, it.lon, it.altM / 1000) }
        live = sgp?.let { Live.state(it, Astro.jdFromMillis(simMs), obs) }
    }
    if (e == null) return
    val color = X.forKind(e.kind, e.cls)
    HudPanel(Modifier.fillMaxWidth(), accent = color, padding = androidx.compose.foundation.layout.PaddingValues(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(e.name, style = MaterialTheme.typography.titleMedium, color = X.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("NORAD ${e.id}", style = MaterialTheme.typography.labelSmall, color = X.TextDim)
                    TagPill(e.cls.name, X.forClass(e.cls))
                    TagPill(kindLabel(e.kind), color)
                }
            }
            IconButton(onClick = { Graph.prefs.togglePin(id) }) {
                Icon(if (id in pins) Icons.Filled.PushPin else Icons.Outlined.PushPin, t("pin"), tint = if (id in pins) X.Yellow else X.TextDim)
            }
            IconButton(onClick = onClose) { Icon(Icons.Filled.Close, t("close"), tint = X.TextDim) }
        }
        val l = live
        if (l != null) {
            Row(Modifier.fillMaxWidth().padding(top = 6.dp)) {
                Stat(t("altitude"), Fmt.km(l.altKm), Modifier.weight(1f))
                Stat(t("speed"), Fmt.speed(l.speedKmS), Modifier.weight(1f))
                Stat(t("over"), Fmt.latLon(l.latDeg, l.lonDeg), Modifier.weight(1.4f))
            }
            if (l.el != null) Text(
                (if (l.el > 0) t("up_now", Fmt.deg(l.el), Astro.compass(l.az ?: 0.0)) else t("below_horizon")) +
                    " · " + (if (l.sunlit) t("sunlit") else t("in_shadow")),
                style = MaterialTheme.typography.bodySmall, color = if (l.el > 0) X.Lime else X.TextDim, modifier = Modifier.padding(top = 4.dp))
        }
        Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            com.dhruvaxtechnologies.xcosmo.ui.components.HudButton(t("details"), { nav.push(Route.Sat(id)) }, Modifier.weight(1f))
            com.dhruvaxtechnologies.xcosmo.ui.components.HudButton(t("sky_view"), { nav.push(Route.SkyView(id)) }, Modifier.weight(1f), filled = false)
        }
    }
}

@Composable
fun kindLabel(k: com.dhruvaxtechnologies.xcosmo.orbit.ObjectKind): String = when (k) {
    com.dhruvaxtechnologies.xcosmo.orbit.ObjectKind.PAYLOAD -> t("payload")
    com.dhruvaxtechnologies.xcosmo.orbit.ObjectKind.ROCKET_BODY -> t("rocket_body")
    com.dhruvaxtechnologies.xcosmo.orbit.ObjectKind.DEBRIS -> t("debris")
    com.dhruvaxtechnologies.xcosmo.orbit.ObjectKind.STATION -> t("station")
    com.dhruvaxtechnologies.xcosmo.orbit.ObjectKind.UNKNOWN -> t("unknown")
}
