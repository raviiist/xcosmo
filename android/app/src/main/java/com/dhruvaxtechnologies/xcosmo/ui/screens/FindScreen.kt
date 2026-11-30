package com.dhruvaxtechnologies.xcosmo.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dhruvaxtechnologies.xcosmo.Graph
import com.dhruvaxtechnologies.xcosmo.data.CatalogEntry
import com.dhruvaxtechnologies.xcosmo.data.Sources
import com.dhruvaxtechnologies.xcosmo.i18n.t
import com.dhruvaxtechnologies.xcosmo.ui.Fmt
import com.dhruvaxtechnologies.xcosmo.ui.Nav
import com.dhruvaxtechnologies.xcosmo.ui.Route
import com.dhruvaxtechnologies.xcosmo.ui.components.EmptyState
import com.dhruvaxtechnologies.xcosmo.ui.components.HudChip
import com.dhruvaxtechnologies.xcosmo.ui.components.Loading
import com.dhruvaxtechnologies.xcosmo.ui.components.ScreenHeader
import com.dhruvaxtechnologies.xcosmo.ui.components.SectionHeader
import com.dhruvaxtechnologies.xcosmo.ui.components.SourceChip
import com.dhruvaxtechnologies.xcosmo.ui.components.TagPill
import com.dhruvaxtechnologies.xcosmo.ui.theme.X

private val QUICK = listOf(
    "custom" to "tag_custom", "isro" to "ISRO", "stations" to "tag_stations", "starlink" to "Starlink", "oneweb" to "OneWeb", "kuiper" to "Kuiper",
    "qianfan" to "Qianfan", "gnss" to "tag_gnss", "weather" to "tag_weather", "visual" to "tag_bright", "last-30-days" to "tag_new",
    "cosmos-1408-debris" to "COSMOS 1408 DEB", "fengyun-1c-debris" to "FENGYUN 1C DEB", "iridium-33-debris" to "IRIDIUM 33 DEB",
    "cosmos-2251-debris" to "COSMOS 2251 DEB",
)

@Composable
fun FindScreen(nav: Nav) {
    var query by rememberSaveable { mutableStateOf("") }
    var tag by rememberSaveable { mutableStateOf<String?>(null) }
    val version by Graph.catalog.version.collectAsStateWithLifecycle()
    val status by Graph.catalog.status.collectAsStateWithLifecycle()
    val pins by Graph.prefs.pins.collectAsStateWithLifecycle()
    val results = remember(query, tag, version) { Graph.catalog.search(query, if (tag != null && query.isBlank()) 400 else 80, tag) }
    val series = remember(query, version) { Graph.catalog.seriesSuggestions(query) }
    val pinned = remember(pins, version) { pins.mapNotNull { Graph.catalog.get(it) } }

    Column(Modifier.fillMaxSize()) {
        ScreenHeader(t("find_title"), t("catalog_count", status.count.toString()) +
            (if (status.updatedAtMs > 0) " · " + t("updated_at", Fmt.dateTime(status.updatedAtMs)) else "")) {
            com.dhruvaxtechnologies.xcosmo.ui.export.ExportAction(t("find_title") + (if (query.isNotBlank()) " — $query" else tag?.let { " — $it" } ?: ""), "catalog-" + (query.ifBlank { tag ?: "pinned" })) {
                listOf(com.dhruvaxtechnologies.xcosmo.ui.export.Tables.catalog(if (query.isBlank() && tag == null) pinned else Graph.catalog.search(query, 5000, tag), "Objects"))
            }
        }
        OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth().padding(horizontal = 14.dp), singleLine = true,
            leadingIcon = { Icon(Icons.Filled.Search, null, tint = X.Cyan) },
            trailingIcon = { if (query.isNotEmpty()) IconButton(onClick = { query = "" }) { Icon(Icons.Filled.Clear, t("clear"), tint = X.TextDim) } },
            label = { Text(t("search_hint")) }, colors = xFieldColors())
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 14.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (series.isNotEmpty() && query.isNotBlank()) {
                series.forEach { (s, n) -> HudChip("$s · $n", false, { query = "$s " }, X.Violet) }
            } else {
                QUICK.forEach { (k, label) ->
                    HudChip(if (label.startsWith("tag_")) t(label) else label, tag == k, { tag = if (tag == k) null else k; query = "" },
                        if (k.endsWith("-debris")) X.Rose else X.Cyan)
                }
            }
        }
        if (Graph.catalog.size == 0) { Loading(if (status.loading) t("downloading_orbits") else t("no_data_yet")); return@Column }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp)) {
            if (query.isBlank() && tag == null) {
                item {
                    val nMy = com.dhruvaxtechnologies.xcosmo.data.CustomObjects.objects.collectAsStateWithLifecycle().value.size
                    com.dhruvaxtechnologies.xcosmo.ui.components.HudPanel(Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 4.dp), accent = X.Violet,
                        onClick = { nav.push(Route.MyObjects) }) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(t("my_objects") + if (nMy > 0) " · $nMy" else "", style = MaterialTheme.typography.titleSmall, color = X.Text)
                                Text(t("my_objects_card"), style = MaterialTheme.typography.bodySmall, color = X.TextDim)
                            }
                            Text("›", style = MaterialTheme.typography.headlineSmall, color = X.Violet)
                        }
                    }
                }
                item {
                    com.dhruvaxtechnologies.xcosmo.ui.components.HudPanel(Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 4.dp), accent = X.Rose,
                        onClick = { nav.push(Route.Hpop) }) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(t("hpop_title"), style = MaterialTheme.typography.titleSmall, color = X.Text)
                                Text(t("hpop_card_text"), style = MaterialTheme.typography.bodySmall, color = X.TextDim)
                            }
                            Text("›", style = MaterialTheme.typography.headlineSmall, color = X.Rose)
                        }
                    }
                }
                item { SectionHeader(t("pinned") + " · ${pinned.size}", accent = X.Yellow) }
                if (pinned.isEmpty()) item { Text(t("pinned_empty"), style = MaterialTheme.typography.bodyMedium, color = X.TextDim) }
                items(pinned, key = { "p${it.id}" }) { ObjectRow(it, true, nav) }
                item {
                    SectionHeader(t("try_searching"))
                    Text(t("search_examples"), style = MaterialTheme.typography.bodyMedium, color = X.TextDim)
                    Spacer(Modifier.height(10.dp))
                    SourceChip(Sources.celestrakGp)
                }
            } else {
                if (results.isEmpty()) item {
                    if (tag == "custom") EmptyState(t("my_objects_empty"), t("my_objects_card")) {
                        com.dhruvaxtechnologies.xcosmo.ui.components.HudButton(t("open_my_objects"), { nav.push(Route.MyObjects) })
                    } else EmptyState(t("no_match"), t("no_match_text"))
                }
                items(results, key = { it.id }) { ObjectRow(it, it.id in pins, nav) }
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }
}

@Composable
fun ObjectRow(e: CatalogEntry, pinned: Boolean, nav: Nav) {
    val color = X.forKind(e.kind, e.cls)
    Row(Modifier.fillMaxWidth().clickable { nav.push(Route.Sat(e.id)) }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(e.name, style = MaterialTheme.typography.titleSmall, color = X.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("#${e.id}" + (if (e.el.objectId.isNotBlank()) " · ${e.el.objectId}" else ""), style = MaterialTheme.typography.labelSmall, color = X.TextDim)
                TagPill(e.cls.name, X.forClass(e.cls))
                if (e.kind != com.dhruvaxtechnologies.xcosmo.orbit.ObjectKind.PAYLOAD) TagPill(kindLabel(e.kind), color)
            }
            Text(Fmt.km(e.perigeeKm) + " × " + Fmt.km(e.apogeeKm) + " · " + Fmt.deg(e.el.inclinationDeg, 1) + " · " +
                String.format(java.util.Locale.US, "%.1f min", e.periodMin), style = MaterialTheme.typography.labelSmall, color = X.TextFaint, maxLines = 1)
        }
        IconButton(onClick = { Graph.prefs.togglePin(e.id) }) {
            Icon(if (pinned) Icons.Filled.PushPin else Icons.Outlined.PushPin, t("pin"), tint = if (pinned) X.Yellow else X.TextFaint, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.width(2.dp))
    }
}
