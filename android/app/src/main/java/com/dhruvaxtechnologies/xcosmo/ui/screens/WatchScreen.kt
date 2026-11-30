package com.dhruvaxtechnologies.xcosmo.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dhruvaxtechnologies.xcosmo.Graph
import com.dhruvaxtechnologies.xcosmo.data.Sources
import com.dhruvaxtechnologies.xcosmo.i18n.t
import com.dhruvaxtechnologies.xcosmo.ui.Fmt
import com.dhruvaxtechnologies.xcosmo.ui.Nav
import com.dhruvaxtechnologies.xcosmo.ui.Route
import com.dhruvaxtechnologies.xcosmo.ui.Tab
import com.dhruvaxtechnologies.xcosmo.ui.components.EmptyState
import com.dhruvaxtechnologies.xcosmo.ui.components.HudButton
import com.dhruvaxtechnologies.xcosmo.ui.components.HudPanel
import com.dhruvaxtechnologies.xcosmo.ui.components.LockedCard
import com.dhruvaxtechnologies.xcosmo.ui.components.ScreenHeader
import com.dhruvaxtechnologies.xcosmo.ui.components.SectionHeader
import com.dhruvaxtechnologies.xcosmo.ui.components.SourceChip
import com.dhruvaxtechnologies.xcosmo.ui.components.TagPill
import com.dhruvaxtechnologies.xcosmo.ui.theme.X
import kotlinx.coroutines.launch

@Composable
fun WatchScreen(nav: Nav) {
    val p = Graph.prefs
    val pins by p.pins.collectAsStateWithLifecycle()
    val watch by Graph.watch.state.collectAsStateWithLifecycle()
    val version by Graph.catalog.version.collectAsStateWithLifecycle()
    val collAlerts by p.collisionAlerts.collectAsStateWithLifecycle()
    val passAlerts by p.passAlerts.collectAsStateWithLifecycle()
    val unlocked by Graph.billing.unlocked.collectAsStateWithLifecycle()
    val full = unlocked || Graph.billing.trialActive
    val scope = rememberCoroutineScope()
    val entries = pins.mapNotNull { Graph.catalog.get(it) }.sortedBy { it.name }
    @Suppress("UNUSED_VARIABLE") val v = version

    Column(Modifier.fillMaxSize()) {
        ScreenHeader(t("watch_title"), t("watch_sub", pins.size.toString()) +
            (if (watch.updatedMs > 0) " · " + t("checked_at", Fmt.dateTime(watch.updatedMs)) else "")) {
            com.dhruvaxtechnologies.xcosmo.ui.export.ExportAction(t("watch_title"), "collision-watch") {
                listOf(com.dhruvaxtechnologies.xcosmo.ui.export.Tables.conjunctions(watch.conjunctions), com.dhruvaxtechnologies.xcosmo.ui.export.Tables.catalog(entries, "Pinned objects"))
            }
            IconButton(onClick = { scope.launch { Graph.watch.refresh(force = true); Graph.watch.checkOrbitChanges(Graph.catalog) } }) {
                Icon(Icons.Filled.Refresh, t("refresh"), tint = X.TextDim)
            }
        }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)) {
            if (!full) { item { LockedCard(t("lock_watch"), { nav.push(Route.Unlock) }) }; return@LazyColumn }
            item {
                com.dhruvaxtechnologies.xcosmo.ui.components.HudPanel(Modifier.fillMaxWidth().padding(bottom = 6.dp), accent = X.Rose, onClick = { nav.push(Route.MyObjects) }) {
                    Text(t("screening_title"), style = MaterialTheme.typography.titleSmall, color = X.Text)
                    Text(t("my_objects_card"), style = MaterialTheme.typography.bodySmall, color = X.TextDim)
                }
            }
            item {
                HudPanel(Modifier.fillMaxWidth(), accent = X.Rose) {
                    Text(t("watch_explain"), style = MaterialTheme.typography.bodyMedium, color = X.TextDim)
                    Spacer(Modifier.height(8.dp))
                    ToggleRow(t("alert_collisions"), collAlerts) { p.setCollisionAlerts(it) }
                    ToggleRow(t("alert_passes_pinned"), passAlerts) { p.setPassAlerts(it); com.dhruvaxtechnologies.xcosmo.alerts.Workers.replanSoon(Graph.app) }
                    Spacer(Modifier.height(4.dp))
                    SourceChip(Sources.socrates)
                }
            }
            if (watch.error != null) item { Text(watch.error ?: "", color = X.Amber, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 6.dp)) }
            if (watch.notes.isNotEmpty()) {
                item { SectionHeader(t("orbit_changes"), accent = X.Amber) { TextButton(onClick = { Graph.watch.clearNotes() }) { Text(t("clear")) } } }
                items(watch.notes.take(20)) { n ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
                        Column(Modifier.weight(1f)) {
                            Text(n.name, style = MaterialTheme.typography.titleSmall, color = X.Text)
                            Text(n.text, style = MaterialTheme.typography.bodySmall, color = if (n.kind == "decay") X.Rose else X.Amber)
                        }
                        Text(Fmt.date(n.timeMs), style = MaterialTheme.typography.labelSmall, color = X.TextFaint)
                    }
                }
            }
            item { SectionHeader(t("pinned") + " · ${entries.size}", accent = X.Yellow) }
            if (entries.isEmpty()) item {
                EmptyState(t("pinned_empty_title"), t("pinned_empty")) { HudButton(t("find_satellites"), { nav.tab = Tab.FIND }) }
            }
            items(entries, key = { it.id }) { e ->
                val list = watch.conjunctions[e.id].orEmpty()
                val worst = list.maxByOrNull { it.maxProb }
                val closest = list.minByOrNull { it.rangeKm }
                HudPanel(Modifier.fillMaxWidth().padding(vertical = 5.dp), accent = if (worst != null && worst.maxProb >= 1e-4) X.Rose else X.Cyan,
                    onClick = { nav.push(Route.Sat(e.id)) }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(e.name, style = MaterialTheme.typography.titleSmall, color = X.Text, modifier = Modifier.weight(1f), maxLines = 1)
                        TagPill(e.cls.name, X.forClass(e.cls))
                    }
                    if (list.isEmpty()) Text(if (watch.loading) t("checking") else t("no_conjunctions_short"), style = MaterialTheme.typography.bodySmall, color = X.TextDim)
                    else {
                        Text(t("conj_count", list.size.toString()), style = MaterialTheme.typography.bodySmall, color = X.Amber)
                        closest?.let { c ->
                            Text(t("closest") + ": " + Fmt.km(c.rangeKm) + " · " + c.other(e.id).second + " · " + Fmt.dateTime(c.tcaMs),
                                style = MaterialTheme.typography.bodySmall, color = X.TextDim, maxLines = 1)
                        }
                        worst?.let { c -> if (c.maxProb > 0) Text(t("max_prob") + ": " + Fmt.prob(c.maxProb), style = MaterialTheme.typography.bodySmall,
                            color = if (c.maxProb >= 1e-4) X.Rose else X.TextDim) }
                    }
                    Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(t("unpin"), style = MaterialTheme.typography.labelMedium, color = X.TextFaint,
                            modifier = Modifier.clickableNoRipple { Graph.prefs.togglePin(e.id) })
                    }
                }
            }
            item { Spacer(Modifier.height(30.dp)) }
        }
    }
}

@Composable
fun ToggleRow(label: String, value: Boolean, sub: String? = null, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodyLarge, color = X.Text)
            if (sub != null) Text(sub, style = MaterialTheme.typography.bodySmall, color = X.TextDim)
        }
        Switch(value, onChange, colors = SwitchDefaults.colors(checkedThumbColor = X.Void, checkedTrackColor = X.Cyan,
            uncheckedThumbColor = X.TextDim, uncheckedTrackColor = X.Panel, uncheckedBorderColor = X.Line))
    }
}
