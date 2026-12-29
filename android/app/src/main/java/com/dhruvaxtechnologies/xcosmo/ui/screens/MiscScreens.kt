package com.dhruvaxtechnologies.xcosmo.ui.screens

import android.app.Activity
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dhruvaxtechnologies.xcosmo.BuildConfig
import com.dhruvaxtechnologies.xcosmo.Graph
import com.dhruvaxtechnologies.xcosmo.alerts.Workers
import com.dhruvaxtechnologies.xcosmo.data.Sources
import com.dhruvaxtechnologies.xcosmo.i18n.LANGUAGES
import com.dhruvaxtechnologies.xcosmo.i18n.t
import com.dhruvaxtechnologies.xcosmo.ui.Fmt
import com.dhruvaxtechnologies.xcosmo.ui.Nav
import com.dhruvaxtechnologies.xcosmo.ui.Route
import com.dhruvaxtechnologies.xcosmo.ui.components.GatewayBackground
import com.dhruvaxtechnologies.xcosmo.ui.components.GlyphRing
import com.dhruvaxtechnologies.xcosmo.ui.components.HudButton
import com.dhruvaxtechnologies.xcosmo.ui.components.HudChip
import com.dhruvaxtechnologies.xcosmo.ui.components.HudPanel
import com.dhruvaxtechnologies.xcosmo.ui.components.KeyValue
import com.dhruvaxtechnologies.xcosmo.ui.components.ScreenHeader
import com.dhruvaxtechnologies.xcosmo.ui.components.SectionHeader
import com.dhruvaxtechnologies.xcosmo.ui.components.SourceChip
import com.dhruvaxtechnologies.xcosmo.ui.components.StarField
import com.dhruvaxtechnologies.xcosmo.ui.components.openUrl
import com.dhruvaxtechnologies.xcosmo.ui.theme.X
import kotlinx.coroutines.launch

// ------------------------------------------------------------------ first launch: language
@Composable
fun LanguageScreen(onDone: (String) -> Unit) {
    Box(Modifier.fillMaxSize()) {
        StarField()
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().verticalScroll(rememberScrollState()).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(Modifier.height(20.dp))
            GlyphRing(150.dp, speedMs = 12000)
            Spacer(Modifier.height(16.dp))
            Text("XCOSMO", style = MaterialTheme.typography.displaySmall, color = X.Text)
            Text("Choose your language · भाषा चुनें", style = MaterialTheme.typography.bodyMedium, color = X.TextDim)
            Spacer(Modifier.height(20.dp))
            LANGUAGES.forEach { (code, name) ->
                HudPanel(Modifier.fillMaxWidth().padding(vertical = 4.dp), onClick = { onDone(code) }) {
                    Text(name, style = MaterialTheme.typography.titleMedium, color = X.Text)
                }
            }
        }
    }
}

// ------------------------------------------------------------------ onboarding
@Composable
fun OnboardingScreen(onEnter: () -> Unit) {
    var step by remember { mutableIntStateOf(0) }
    var agreed by remember { mutableStateOf(Graph.prefs.disclaimerOk.value) }
    var picking by remember { mutableStateOf(false) }
    val place by Graph.prefs.place.collectAsStateWithLifecycle()
    Box(Modifier.fillMaxSize()) {
        if (step == 2) GatewayBackground() else StarField()
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().verticalScroll(rememberScrollState()).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(Modifier.height(12.dp))
            GlyphRing(120.dp, color = if (step == 1) X.Amber else X.Cyan, speedMs = 10000)
            Spacer(Modifier.height(14.dp))
            when (step) {
                0 -> {
                    Text(t("welcome_title"), style = MaterialTheme.typography.headlineSmall, color = X.Text, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(8.dp))
                    Text(t("welcome_text"), style = MaterialTheme.typography.bodyLarge, color = X.TextDim, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(16.dp))
                    for (k in listOf("feat_globe", "feat_passes", "feat_search", "feat_watch", "feat_launches", "feat_deep")) {
                        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            GlyphRing(18.dp, speedMs = 9000); Spacer(Modifier.width(10.dp))
                            Text(t(k), style = MaterialTheme.typography.bodyMedium, color = X.Text)
                        }
                    }
                    Spacer(Modifier.height(20.dp))
                    HudButton(t("next"), { step = 1 }, Modifier.fillMaxWidth())
                }
                1 -> {
                    Text(t("disclaimer_title"), style = MaterialTheme.typography.headlineSmall, color = X.Amber, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(10.dp))
                    HudPanel(Modifier.fillMaxWidth(), accent = X.Amber) { Text(t("disclaimer_text"), style = MaterialTheme.typography.bodyMedium, color = X.Text) }
                    Row(Modifier.fillMaxWidth().clickable { agreed = !agreed }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(agreed, { agreed = it }, colors = CheckboxDefaults.colors(checkedColor = X.Amber, checkmarkColor = X.Void))
                        Text(t("disclaimer_ok"), style = MaterialTheme.typography.bodyMedium, color = X.Text)
                    }
                    HudButton(t("next"), { Graph.prefs.setDisclaimerOk(true); step = 2 }, Modifier.fillMaxWidth(), enabled = agreed, accent = X.Amber)
                }
                else -> {
                    Text(t("where_are_you"), style = MaterialTheme.typography.headlineSmall, color = X.Text, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(8.dp))
                    Text(t("where_text"), style = MaterialTheme.typography.bodyMedium, color = X.TextDim, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(16.dp))
                    HudButton(place?.label ?: t("choose_location"), { picking = true }, Modifier.fillMaxWidth(), icon = Icons.Filled.MyLocation, filled = place == null)
                    Spacer(Modifier.height(12.dp))
                    Text(t("trial_info"), style = MaterialTheme.typography.bodySmall, color = X.TextFaint, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(16.dp))
                    HudButton(t("enter_xcosmo"), onEnter, Modifier.fillMaxWidth())
                    Text(t("skip_location"), style = MaterialTheme.typography.labelSmall, color = X.TextFaint, modifier = Modifier.padding(top = 8.dp))
                }
            }
        }
    }
    if (picking) LocationPickerDialog(onDismiss = { picking = false }, includeStations = true) { Graph.prefs.setPlace(it); picking = false }
}

// ------------------------------------------------------------------ settings
@Composable
fun SettingsScreen(nav: Nav) {
    val p = Graph.prefs
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val lang by p.language.collectAsStateWithLifecycle()
    val place by p.place.collectAsStateWithLifecycle()
    val h24 by p.use24h.collectAsStateWithLifecycle()
    val utc by p.useUtc.collectAsStateWithLifecycle()
    val miles by p.miles.collectAsStateWithLifecycle()
    val iss by p.issAlerts.collectAsStateWithLifecycle()
    val passA by p.passAlerts.collectAsStateWithLifecycle()
    val launchA by p.launchAlerts.collectAsStateWithLifecycle()
    val eventA by p.eventAlerts.collectAsStateWithLifecycle()
    val collA by p.collisionAlerts.collectAsStateWithLifecycle()
    val lead by p.alertLeadMin.collectAsStateWithLifecycle()
    val collKm by p.collisionKmThreshold.collectAsStateWithLifecycle()
    val debris by p.includeDebris.collectAsStateWithLifecycle()
    val starlink by p.includeStarlink.collectAsStateWithLifecycle()
    val stUser by p.spaceTrackUser.collectAsStateWithLifecycle()
    val cat by Graph.catalog.status.collectAsStateWithLifecycle()
    val unlocked by Graph.billing.unlocked.collectAsStateWithLifecycle()
    var picking by remember { mutableStateOf(false) }
    var stEdit by remember { mutableStateOf(false) }
    var versionTaps by remember { mutableIntStateOf(0) }
    var showSignature by remember { mutableStateOf(false) }
    fun replan() = Workers.replanSoon(ctx)

    Column(Modifier.fillMaxSize()) {
        ScreenHeader(t("settings"), null, onBack = { nav.pop() })
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 14.dp)) {
            SectionHeader(t("language"))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                LANGUAGES.forEach { (code, name) -> HudChip(name, lang == code, { p.setLanguage(code) }) }
            }
            SectionHeader(t("location"))
            HudPanel(Modifier.fillMaxWidth(), onClick = { picking = true }) {
                Text(place?.label ?: t("no_location"), style = MaterialTheme.typography.titleSmall, color = X.Text)
                place?.let { Text(Fmt.latLon(it.lat, it.lon), style = MaterialTheme.typography.labelSmall, color = X.TextDim) }
                Text(t("change"), style = MaterialTheme.typography.labelMedium, color = X.Cyan, modifier = Modifier.padding(top = 4.dp))
            }
            SectionHeader(t("display"))
            HudPanel(Modifier.fillMaxWidth()) {
                ToggleRow(t("clock_24h"), h24) { p.setUse24h(it) }
                ToggleRow(t("times_in_utc"), utc) { p.setUseUtc(it) }
                ToggleRow(t("use_miles"), miles) { p.setMiles(it) }
            }
            SectionHeader(t("alerts"))
            HudPanel(Modifier.fillMaxWidth()) {
                ToggleRow(t("alert_iss"), iss, t("alert_iss_sub")) { p.setIssAlerts(it); replan() }
                ToggleRow(t("alert_passes_pinned"), passA) { p.setPassAlerts(it); replan() }
                ToggleRow(t("alert_launches"), launchA) { p.setLaunchAlerts(it); replan() }
                ToggleRow(t("alert_events"), eventA) { p.setEventAlerts(it); replan() }
                ToggleRow(t("alert_collisions"), collA) { p.setCollisionAlerts(it) }
                Text(t("alert_lead"), style = MaterialTheme.typography.labelMedium, color = X.TextDim, modifier = Modifier.padding(top = 6.dp))
                Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (m in listOf(10, 15, 30, 60)) HudChip("$m min", lead == m, { p.setAlertLead(m); replan() })
                }
                Text(t("collision_threshold"), style = MaterialTheme.typography.labelMedium, color = X.TextDim, modifier = Modifier.padding(top = 6.dp))
                Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (k in listOf(0.5f, 1f, 2f, 5f)) HudChip("< ${if (k < 1) k.toString() else k.toInt().toString()} km", collKm == k, { p.setCollisionKm(k) }, X.Rose)
                }
                Text(t("alerts_note"), style = MaterialTheme.typography.bodySmall, color = X.TextFaint)
            }
            SectionHeader(t("data"))
            HudPanel(Modifier.fillMaxWidth()) {
                KeyValue(t("objects_loaded"), cat.count.toString())
                KeyValue(t("last_update"), if (cat.updatedAtMs > 0) Fmt.dateTime(cat.updatedAtMs) else "—")
                cat.error?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = X.Amber) }
                ToggleRow(t("include_debris"), debris, t("include_debris_sub")) { p.setIncludeDebris(it); scope.launch { Graph.catalog.loadFromDisk(); Graph.catalog.refresh(force = it) } }
                ToggleRow(t("include_starlink"), starlink, t("include_starlink_sub")) { p.setIncludeStarlink(it); scope.launch { Graph.catalog.loadFromDisk() } }
                Spacer(Modifier.height(6.dp))
                HudButton(if (cat.loading) t("updating") else t("update_now"), { scope.launch { Graph.catalog.refresh(force = true) } }, Modifier.fillMaxWidth(), filled = false, enabled = !cat.loading)
                Spacer(Modifier.height(6.dp))
                SourceChip(Sources.celestrakGp)
            }
            SectionHeader(t("spacetrack_title"), accent = X.Violet)
            HudPanel(Modifier.fillMaxWidth(), accent = X.Violet) {
                Text(t("spacetrack_text"), style = MaterialTheme.typography.bodySmall, color = X.TextDim)
                Spacer(Modifier.height(6.dp))
                if (stUser.isNotBlank() && !stEdit) {
                    Text(t("signed_in_as", stUser), style = MaterialTheme.typography.bodyMedium, color = X.Lime)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
                        HudButton(t("change"), { stEdit = true }, Modifier.weight(1f), filled = false, accent = X.Violet)
                        HudButton(t("sign_out"), { p.setSpaceTrack("", ""); scope.launch { Graph.catalog.loadFromDisk() } }, Modifier.weight(1f), filled = false, accent = X.Rose)
                    }
                } else {
                    var u by remember { mutableStateOf(stUser) }
                    var pw by remember { mutableStateOf("") }
                    OutlinedTextField(u, { u = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text(t("username_email")) }, colors = xFieldColors())
                    OutlinedTextField(pw, { pw = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text(t("password")) },
                        visualTransformation = PasswordVisualTransformation(), colors = xFieldColors())
                    Spacer(Modifier.height(6.dp))
                    HudButton(t("save_and_load"), { p.setSpaceTrack(u, pw); stEdit = false; scope.launch { Graph.catalog.refresh(force = true) } },
                        Modifier.fillMaxWidth(), accent = X.Violet, enabled = u.isNotBlank() && pw.isNotBlank())
                }
                Spacer(Modifier.height(6.dp))
                SourceChip(Sources.spaceTrack)
            }
            SectionHeader(t("full_version"), accent = X.Amber)
            HudPanel(Modifier.fillMaxWidth(), accent = X.Amber, onClick = { nav.push(Route.Unlock) }) {
                Text(if (unlocked) t("unlocked_thanks") else if (Graph.billing.trialActive) t("trial_days_left", Graph.billing.trialDaysLeft().toString()) else t("trial_over"),
                    style = MaterialTheme.typography.bodySmall, color = X.TextDim)
                if (!unlocked) Text(t("unlock"), style = MaterialTheme.typography.labelMedium, color = X.Amber, modifier = Modifier.padding(top = 4.dp))
            }
            SectionHeader(t("about"))
            HudPanel(Modifier.fillMaxWidth()) {
                Text(t("about_text"), style = MaterialTheme.typography.bodySmall, color = X.TextDim)
                Spacer(Modifier.height(8.dp))
                Text(t("sources_credits"), style = MaterialTheme.typography.labelLarge, color = X.Cyan, modifier = Modifier.clickable { nav.push(Route.Sources) }.padding(vertical = 6.dp))
                Text(t("privacy_policy"), style = MaterialTheme.typography.labelLarge, color = X.Cyan, modifier = Modifier.clickable { openUrl(ctx, BuildConfig.PRIVACY_URL) }.padding(vertical = 6.dp))
                Column(Modifier.fillMaxWidth().clickable {
                    com.dhruvaxtechnologies.xcosmo.ui.components.contactDeveloper(ctx, com.dhruvaxtechnologies.xcosmo.ui.components.SUPPORT_EMAIL,
                        "XCosmo ${BuildConfig.VERSION_NAME}")
                }.padding(vertical = 6.dp)) {
                    Text(t("contact_developer"), style = MaterialTheme.typography.labelLarge, color = X.Cyan)
                    Text(com.dhruvaxtechnologies.xcosmo.ui.components.SUPPORT_EMAIL, style = MaterialTheme.typography.bodySmall, color = X.TextDim)
                }
                Text(t("system_health"), style = MaterialTheme.typography.labelLarge, color = X.Cyan,
                    modifier = Modifier.clickable { nav.push(Route.Health) }.padding(vertical = 6.dp))
                Text(t("disclaimer_title"), style = MaterialTheme.typography.labelLarge, color = X.TextDim)
                Text(t("disclaimer_text"), style = MaterialTheme.typography.bodySmall, color = X.TextFaint)
                Spacer(Modifier.height(8.dp))
                Text("XCosmo ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) · DhruvaX Technologies",
                    style = MaterialTheme.typography.labelSmall, color = X.TextFaint,
                    modifier = Modifier.clickable(interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, indication = null) {
                        versionTaps++
                        if (versionTaps == com.dhruvaxtechnologies.xcosmo.ui.components.Signature.TAPS) showSignature = true
                    }.padding(vertical = 6.dp))
                if (versionTaps >= 12) Text("UA: " + com.dhruvaxtechnologies.xcosmo.data.Net.userAgent + "\nFeed: " + BuildConfig.FEED_BASE_URL +
                    "\nSOCRATES: " + (Graph.feed.config.value.socratesUrl ?: p.getString("soc_url") ?: "auto"),
                    style = MaterialTheme.typography.labelSmall, color = X.TextFaint)
            }
            Spacer(Modifier.height(30.dp))
        }
    }
    if (picking) LocationPickerDialog(onDismiss = { picking = false }) { p.setPlace(it); picking = false; replan() }
    if (showSignature) com.dhruvaxtechnologies.xcosmo.ui.components.SignatureDialog { showSignature = false }
}

// ------------------------------------------------------------------ unlock
@Composable
fun UnlockScreen(nav: Nav) {
    val ctx = LocalContext.current
    val unlocked by Graph.billing.unlocked.collectAsStateWithLifecycle()
    val price by Graph.billing.price.collectAsStateWithLifecycle()
    val msg by Graph.billing.message.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { Graph.billing.start() }
    Column(Modifier.fillMaxSize()) {
        ScreenHeader(t("full_version"), null, onBack = { nav.pop() })
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            GlyphRing(130.dp, color = X.Amber, speedMs = 9000)
            Spacer(Modifier.height(10.dp))
            Text(if (unlocked) t("unlocked_thanks") else t("unlock_title"), style = MaterialTheme.typography.headlineSmall, color = X.Text, textAlign = TextAlign.Center)
            Spacer(Modifier.height(6.dp))
            Text(if (unlocked) "" else if (Graph.billing.trialActive) t("trial_days_left", Graph.billing.trialDaysLeft().toString()) else t("trial_over"),
                style = MaterialTheme.typography.bodySmall, color = X.TextDim)
            Spacer(Modifier.height(14.dp))
            HudPanel(Modifier.fillMaxWidth(), accent = X.Amber) {
                for (k in listOf("unlock_f1", "unlock_f2", "unlock_f3", "unlock_f4", "unlock_f5", "unlock_f6")) {
                    Row(Modifier.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(if (unlocked) Icons.Filled.CheckCircle else Icons.Filled.RadioButtonUnchecked, null, tint = X.Amber, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(10.dp))
                        Text(t(k), style = MaterialTheme.typography.bodyMedium, color = X.Text)
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(t("free_forever"), style = MaterialTheme.typography.bodySmall, color = X.TextDim)
            }
            Spacer(Modifier.height(16.dp))
            if (!unlocked) {
                HudButton(t("buy_once") + (price?.let { " · $it" } ?: ""), { (ctx as? Activity)?.let { Graph.billing.buy(it) } }, Modifier.fillMaxWidth(), accent = X.Amber)
                Spacer(Modifier.height(8.dp))
                HudButton(t("restore"), { Graph.billing.restore() }, Modifier.fillMaxWidth(), filled = false, accent = X.Amber)
            }
            msg?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = X.Amber, modifier = Modifier.padding(top = 10.dp), textAlign = TextAlign.Center) }
            Spacer(Modifier.height(30.dp))
        }
    }
}

// ------------------------------------------------------------------ sources
@Composable
fun SourcesScreen(nav: Nav) {
    Column(Modifier.fillMaxSize()) {
        ScreenHeader(t("sources_credits"), null, onBack = { nav.pop() })
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 14.dp)) {
            Text(t("sources_intro"), style = MaterialTheme.typography.bodyMedium, color = X.TextDim, modifier = Modifier.padding(vertical = 8.dp))
            Sources.all.forEach { s ->
                HudPanel(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                    Text(s.name, style = MaterialTheme.typography.titleSmall, color = X.Text)
                    if (s.note.isNotBlank()) Text(s.note, style = MaterialTheme.typography.bodySmall, color = X.TextDim)
                    Spacer(Modifier.height(4.dp))
                    SourceChip(s, label = s.url)
                }
            }
            Text(t("fonts_credit"), style = MaterialTheme.typography.bodySmall, color = X.TextFaint, modifier = Modifier.padding(vertical = 10.dp))
            Spacer(Modifier.height(30.dp))
        }
    }
}
