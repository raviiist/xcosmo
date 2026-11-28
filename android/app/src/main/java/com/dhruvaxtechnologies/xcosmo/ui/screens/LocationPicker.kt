package com.dhruvaxtechnologies.xcosmo.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.SatelliteAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dhruvaxtechnologies.xcosmo.Graph
import com.dhruvaxtechnologies.xcosmo.data.Place
import com.dhruvaxtechnologies.xcosmo.data.Places
import com.dhruvaxtechnologies.xcosmo.data.Sources
import com.dhruvaxtechnologies.xcosmo.i18n.LocalLang
import com.dhruvaxtechnologies.xcosmo.i18n.t
import com.dhruvaxtechnologies.xcosmo.ui.Fmt
import com.dhruvaxtechnologies.xcosmo.ui.components.HudButton
import com.dhruvaxtechnologies.xcosmo.ui.components.SourceChip
import com.dhruvaxtechnologies.xcosmo.ui.theme.X
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun xFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = X.Cyan, unfocusedBorderColor = X.Line, cursorColor = X.Cyan,
    focusedTextColor = X.Text, unfocusedTextColor = X.Text, focusedLabelColor = X.Cyan, unfocusedLabelColor = X.TextDim,
    focusedContainerColor = X.Deep.copy(alpha = 0.6f), unfocusedContainerColor = X.Deep.copy(alpha = 0.6f),
)

/**
 * Choose a location: phone GPS, a city / place name (type-ahead), or "lat, lon".
 * [includeStations] also lists the ground stations.
 */
@Composable
fun LocationPickerDialog(onDismiss: () -> Unit, includeStations: Boolean = true, onPicked: (Place) -> Unit) {
    val ctx = LocalContext.current
    val lang = LocalLang.current
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<Place>>(emptyList()) }
    var busy by remember { mutableStateOf(false) }
    var gpsError by remember { mutableStateOf<String?>(null) }
    val recent by Graph.prefs.recentPlaces.collectAsStateWithLifecycle()
    val custom by Graph.prefs.customStations.collectAsStateWithLifecycle()
    val gpsFailed = t("gps_failed")

    fun useGps() {
        busy = true; gpsError = null
        scope.launch {
            val loc = Places.currentLocation(ctx)
            busy = false
            if (loc == null) gpsError = gpsFailed
            else onPicked(Place("GPS " + Fmt.latLon(loc.latitude, loc.longitude), loc.latitude, loc.longitude,
                if (loc.hasAltitude()) loc.altitude else 0.0, "", "gps"))
        }
    }
    val perm = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { res ->
        if (res.values.any { it }) useGps() else gpsError = gpsFailed
    }

    LaunchedEffect(query) {
        if (query.isBlank()) { results = emptyList(); return@LaunchedEffect }
        delay(350)
        busy = true
        results = Places.search(query, lang)
        busy = false
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = X.Panel,
        title = { Text(t("choose_location"), style = MaterialTheme.typography.titleLarge) },
        text = {
            Column {
                HudButton(t("use_gps"), {
                    val granted = ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
                    if (granted) useGps() else perm.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                }, Modifier.fillMaxWidth(), icon = Icons.Filled.MyLocation)
                gpsError?.let { Text(it, color = X.Rose, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 4.dp)) }
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), singleLine = true,
                    label = { Text(t("city_or_latlon")) }, placeholder = { Text("Bengaluru · 12.97, 77.59") }, colors = xFieldColors())
                if (busy) Text(t("searching"), style = MaterialTheme.typography.labelSmall, color = X.CyanDim, modifier = Modifier.padding(top = 4.dp))
                LazyColumn(Modifier.heightIn(max = 340.dp).padding(top = 6.dp)) {
                    items(results) { pl -> PlaceRow(pl, Icons.Filled.Place) { onPicked(pl) } }
                    if (results.isNotEmpty()) item { SourceChip(Sources.openMeteo, Modifier.padding(vertical = 4.dp)) }
                    if (query.isBlank()) {
                        if (recent.isNotEmpty()) item { SmallHeader(t("recent")) }
                        items(recent) { pl -> PlaceRow(pl, Icons.Filled.History) { onPicked(pl) } }
                        if (includeStations) {
                            item { SmallHeader(t("ground_stations")) }
                            items(custom + Places.allPresetStations) { pl -> PlaceRow(pl, Icons.Filled.SatelliteAlt) { onPicked(pl) } }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(t("close")) } },
    )
}

@Composable
private fun SmallHeader(s: String) {
    Text(s.uppercase(), style = MaterialTheme.typography.labelSmall, color = X.TextFaint, modifier = Modifier.padding(top = 10.dp, bottom = 4.dp))
}

@Composable
private fun PlaceRow(p: Place, icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Icon(icon, null, tint = X.CyanDim, modifier = Modifier.size(18.dp))
        Column(Modifier.weight(1f)) {
            Text(p.name, style = MaterialTheme.typography.bodyLarge, color = X.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text((if (p.country.isNotBlank()) p.country + " · " else "") + Fmt.latLon(p.lat, p.lon),
                style = MaterialTheme.typography.labelSmall, color = X.TextDim, maxLines = 1)
        }
        Spacer(Modifier.width(2.dp))
    }
}
