package com.dhruvaxtechnologies.xcosmo.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dhruvaxtechnologies.xcosmo.BuildConfig
import com.dhruvaxtechnologies.xcosmo.Diagnostics
import com.dhruvaxtechnologies.xcosmo.data.Check
import com.dhruvaxtechnologies.xcosmo.data.Health
import com.dhruvaxtechnologies.xcosmo.data.Level
import com.dhruvaxtechnologies.xcosmo.data.ServerStatus
import com.dhruvaxtechnologies.xcosmo.i18n.t
import com.dhruvaxtechnologies.xcosmo.report.AdminRepo
import com.dhruvaxtechnologies.xcosmo.report.ReportGroup
import com.dhruvaxtechnologies.xcosmo.report.Reporter
import com.dhruvaxtechnologies.xcosmo.ui.Fmt
import com.dhruvaxtechnologies.xcosmo.ui.Nav
import com.dhruvaxtechnologies.xcosmo.ui.components.HudButton
import com.dhruvaxtechnologies.xcosmo.ui.components.HudPanel
import com.dhruvaxtechnologies.xcosmo.ui.components.KeyValue
import com.dhruvaxtechnologies.xcosmo.ui.components.ScreenHeader
import com.dhruvaxtechnologies.xcosmo.ui.components.SectionHeader
import com.dhruvaxtechnologies.xcosmo.ui.theme.X
import kotlinx.coroutines.launch

private fun color(l: Level): Color = when (l) {
    Level.OK -> X.Lime
    Level.WARN -> X.Amber
    Level.FAIL -> X.Rose
    Level.INFO -> X.Cyan
}

@Composable
private fun CheckRow(c: Check) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.Top) {
        Canvas(Modifier.padding(top = 5.dp).size(10.dp)) { drawCircle(color(c.level)) }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(c.part, style = MaterialTheme.typography.titleSmall, color = X.Text)
            Text(c.detail, style = MaterialTheme.typography.bodySmall, color = X.TextDim)
        }
        if (c.ms >= 0) Text("${c.ms} ms", style = MaterialTheme.typography.labelSmall, color = X.TextFaint, modifier = Modifier.padding(start = 6.dp))
    }
}

/**
 * Settings › System health: every part XCosmo needs, with green / amber / red and a plain reason.
 * The Developer section (reports from all phones) appears in the developer edition, or after
 * tapping the title 7 times, and needs the developer's Google sign-in.
 */
@Composable
fun HealthScreen(nav: Nav) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val delivery by Reporter.delivery.collectAsStateWithLifecycle()
    val billingState by com.dhruvaxtechnologies.xcosmo.Graph.billing.state.collectAsStateWithLifecycle()
    var phone by remember { mutableStateOf(Health.phone()) }
    var server by remember { mutableStateOf<Pair<Check, ServerStatus?>?>(null) }
    var live by remember { mutableStateOf<List<Check>?>(null) }
    var checking by remember { mutableStateOf(false) }
    var taps by remember { mutableIntStateOf(0) }
    var sentMsg by remember { mutableStateOf<String?>(null) }
    val showDev = BuildConfig.DEV_UNLOCK || taps >= 7

    fun runAll() {
        if (checking) return
        checking = true
        scope.launch {
            phone = Health.phone()
            server = Health.server()
            live = Health.live()
            phone = Health.phone()
            checking = false
        }
    }
    LaunchedEffect(Unit) { runAll() }
    LaunchedEffect(delivery, billingState) { phone = Health.phone() }

    val all = phone + listOfNotNull(server?.first) + live.orEmpty()
    val bad = all.count { it.level == Level.FAIL }
    val warn = all.count { it.level == Level.WARN }
    val (verdict, vColor) = when {
        checking && live == null -> t("health_checking") to X.Cyan
        bad > 0 -> t("health_bad", bad.toString()) to X.Rose
        warn > 0 -> t("health_warn", warn.toString()) to X.Amber
        else -> t("health_ok") to X.Lime
    }

    Column(Modifier.fillMaxSize()) {
        Box(Modifier.clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { taps++ }) {
            ScreenHeader(t("system_health"), null, onBack = { nav.pop() })
        }
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 14.dp)) {
            HudPanel(Modifier.fillMaxWidth(), accent = vColor) {
                Text(verdict, style = MaterialTheme.typography.titleMedium, color = vColor)
                Text(t("health_intro"), style = MaterialTheme.typography.bodySmall, color = X.TextDim)
                Spacer(Modifier.height(8.dp))
                HudButton(if (checking) t("health_checking") else t("check_now"), { runAll() }, Modifier.fillMaxWidth(), enabled = !checking, filled = false)
            }

            SectionHeader(t("health_phone"))
            HudPanel(Modifier.fillMaxWidth()) { phone.forEach { CheckRow(it) } }

            SectionHeader(t("health_server"), accent = X.Violet)
            HudPanel(Modifier.fillMaxWidth(), accent = X.Violet) {
                val s = server
                if (s == null) Text(t("health_checking"), style = MaterialTheme.typography.bodySmall, color = X.TextDim)
                else {
                    CheckRow(s.first)
                    s.second?.let { st ->
                        KeyValue(t("health_mirror"), "${st.gpFresh}/${st.gpTotal} groups fresh · ${st.objects} objects",
                            if (st.gpFresh < st.gpTotal) X.Amber else X.Text)
                        KeyValue(t("health_satcat"), "${st.satcatRows} rows", if (st.satcatRows == 0) X.Amber else X.Text)
                        if (st.explainers >= 0) KeyValue(t("health_explainers"), "${st.explainers} texts")
                        if (st.lastFullMs > 0) KeyValue(t("health_last_full"), Fmt.dateTime(st.lastFullMs),
                            if (System.currentTimeMillis() - st.lastFullMs > 36 * 3_600_000L) X.Amber else X.Text)
                        if (st.errors.isNotEmpty()) {
                            Text(t("health_server_problems"), style = MaterialTheme.typography.labelMedium, color = X.Amber, modifier = Modifier.padding(top = 6.dp))
                            st.errors.take(8).forEach { Text("• " + it.take(160), style = MaterialTheme.typography.bodySmall, color = X.TextDim) }
                        }
                    }
                }
            }

            SectionHeader(t("health_providers"), accent = X.Cyan)
            HudPanel(Modifier.fillMaxWidth()) {
                val l = live
                if (l == null) Text(t("health_checking"), style = MaterialTheme.typography.bodySmall, color = X.TextDim)
                else l.forEach { CheckRow(it) }
                Text(t("health_providers_note"), style = MaterialTheme.typography.bodySmall, color = X.TextFaint, modifier = Modifier.padding(top = 6.dp))
            }

            SectionHeader(t("health_reports"), accent = X.Amber)
            HudPanel(Modifier.fillMaxWidth(), accent = X.Amber) {
                Text(t("health_reports_text"), style = MaterialTheme.typography.bodySmall, color = X.TextDim)
                Spacer(Modifier.height(8.dp))
                val queuedText = t("diag_queued")
                HudButton(t("send_diagnostics"), {
                    Reporter.enqueue("DIAGNOSTICS", Diagnostics.report(), "info")
                    Reporter.scheduleFlush()
                    scope.launch { Reporter.flush() }
                    sentMsg = queuedText
                }, Modifier.fillMaxWidth(), filled = false, accent = X.Amber)
                sentMsg?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = X.Amber, modifier = Modifier.padding(top = 6.dp)) }
            }

            if (showDev) DeveloperSection()
            Spacer(Modifier.height(30.dp))
        }
    }
}

@Composable
private fun DeveloperSection() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var email by remember { mutableStateOf(AdminRepo.signedInEmail(ctx)) }
    var groups by remember { mutableStateOf<List<ReportGroup>?>(null) }
    var busy by remember { mutableStateOf(false) }
    var msg by remember { mutableStateOf<String?>(null) }
    var open by remember { mutableStateOf<String?>(null) }

    fun load() {
        busy = true; msg = null
        scope.launch {
            runCatching { AdminRepo.groups() }.onSuccess { groups = it }.onFailure { msg = it.message }
            busy = false
        }
    }
    LaunchedEffect(email) { if (email != null && AdminRepo.isAdmin(ctx)) load() }

    SectionHeader(t("health_dev"), accent = X.Rose)
    HudPanel(Modifier.fillMaxWidth(), accent = X.Rose) {
        Text(t("health_dev_text"), style = MaterialTheme.typography.bodySmall, color = X.TextDim)
        Spacer(Modifier.height(8.dp))
        if (!AdminRepo.isConfigured) {
            Text(t("health_dev_setup"), style = MaterialTheme.typography.bodySmall, color = X.Amber)
        } else if (email == null) {
            HudButton(t("dev_sign_in"), {
                busy = true; msg = null
                scope.launch {
                    AdminRepo.signIn(ctx).onSuccess { email = it }.onFailure { msg = it.message }
                    busy = false
                }
            }, Modifier.fillMaxWidth(), enabled = !busy, accent = X.Rose)
        } else {
            Text(email ?: "", style = MaterialTheme.typography.labelMedium, color = X.Lime)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 6.dp)) {
                HudButton(t("refresh"), { load() }, Modifier.weight(1f), filled = false, enabled = !busy, accent = X.Rose)
                HudButton(t("sign_out"), { scope.launch { AdminRepo.signOut(ctx); email = null; groups = null } }, Modifier.weight(1f), filled = false, accent = X.Rose)
            }
            HudButton(t("dev_test_report"), {
                Reporter.enqueue("TEST", "Test report from the developer edition at ${java.time.Instant.now()}", "info")
                scope.launch { Reporter.flush(); load() }
            }, Modifier.fillMaxWidth(), filled = false, accent = X.Rose)
            val g = groups
            when {
                busy && g == null -> Text(t("health_checking"), style = MaterialTheme.typography.bodySmall, color = X.TextDim)
                g != null && g.isEmpty() -> Text(t("dev_no_reports"), style = MaterialTheme.typography.bodyMedium, color = X.Lime, modifier = Modifier.padding(top = 8.dp))
                g != null -> g.forEach { r ->
                    val key = r.code + r.signature
                    HudPanel(Modifier.fillMaxWidth().padding(top = 8.dp), accent = if (r.code == "CRASH") X.Rose else X.Amber,
                        onClick = { open = if (open == key) null else key }) {
                        Text("${r.code} · ${r.occurrences}× on ${r.reports} report(s)", style = MaterialTheme.typography.titleSmall, color = X.Text)
                        Text(r.signature, style = MaterialTheme.typography.bodySmall, color = X.TextDim)
                        Text("Last ${r.lastAt.take(16).replace('T', ' ')} UTC · ${r.versions.joinToString()}", style = MaterialTheme.typography.labelSmall, color = X.TextFaint)
                        if (open == key) {
                            Text(r.devices.joinToString(), style = MaterialTheme.typography.labelSmall, color = X.TextFaint, modifier = Modifier.padding(top = 4.dp))
                            Text(r.example.take(3000), style = MaterialTheme.typography.bodySmall, color = X.TextDim, modifier = Modifier.padding(top = 4.dp))
                            HudButton(t("dev_mark_fixed"), {
                                scope.launch { runCatching { AdminRepo.resolve(r) }.onFailure { msg = it.message }; load() }
                            }, Modifier.fillMaxWidth().padding(top = 6.dp), filled = false, accent = X.Lime)
                        }
                    }
                }
            }
        }
        msg?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = X.Amber, modifier = Modifier.padding(top = 6.dp)) }
    }
}
