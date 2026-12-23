package com.dhruvaxtechnologies.xcosmo.ui

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.RocketLaunch
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.TrackChanges
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dhruvaxtechnologies.xcosmo.Graph
import com.dhruvaxtechnologies.xcosmo.alerts.Workers
import com.dhruvaxtechnologies.xcosmo.i18n.LocalLang
import com.dhruvaxtechnologies.xcosmo.i18n.t
import com.dhruvaxtechnologies.xcosmo.orbit.Pass
import com.dhruvaxtechnologies.xcosmo.ui.components.StarField
import com.dhruvaxtechnologies.xcosmo.ui.screens.EventsScreen
import com.dhruvaxtechnologies.xcosmo.ui.screens.FindScreen
import com.dhruvaxtechnologies.xcosmo.ui.screens.HpopScreen
import com.dhruvaxtechnologies.xcosmo.ui.screens.LanguageScreen
import com.dhruvaxtechnologies.xcosmo.ui.screens.LaunchDetailScreen
import com.dhruvaxtechnologies.xcosmo.ui.screens.OnboardingScreen
import com.dhruvaxtechnologies.xcosmo.ui.screens.OrbitScreen
import com.dhruvaxtechnologies.xcosmo.ui.screens.PassDetailScreen
import com.dhruvaxtechnologies.xcosmo.ui.screens.PassesScreen
import com.dhruvaxtechnologies.xcosmo.ui.screens.SatelliteScreen
import com.dhruvaxtechnologies.xcosmo.ui.screens.SettingsScreen
import com.dhruvaxtechnologies.xcosmo.ui.screens.SkyViewScreen
import com.dhruvaxtechnologies.xcosmo.ui.screens.SourcesScreen
import com.dhruvaxtechnologies.xcosmo.ui.screens.StationsScreen
import com.dhruvaxtechnologies.xcosmo.ui.screens.UnlockScreen
import com.dhruvaxtechnologies.xcosmo.ui.screens.WatchScreen
import com.dhruvaxtechnologies.xcosmo.ui.theme.X
import com.dhruvaxtechnologies.xcosmo.ui.theme.XTheme
import kotlinx.coroutines.launch

enum class Tab { ORBIT, PASSES, FIND, WATCH, SPACE }

sealed class Route {
    data class Sat(val id: Int) : Route()
    data class PassDetail(val pass: Pass) : Route()
    data class Stations(val satId: Int?) : Route()
    data class LaunchDetail(val id: String) : Route()
    data class SkyView(val satId: Int?) : Route()
    data object Settings : Route()
    data object Unlock : Route()
    data object Sources : Route()
    data object Hpop : Route()
    data object MyObjects : Route()
    data object Health : Route()
}

/** App-wide navigation: bottom tabs + a stack of detail screens on top. */
class Nav {
    var tab by mutableStateOf(Tab.ORBIT)
    val stack = mutableStateListOf<Route>()
    /** Object to highlight on the globe when the Orbit tab opens. */
    var globeFocus by mutableStateOf<Int?>(null)
    fun push(r: Route) { stack.add(r) }
    fun pop(): Boolean = if (stack.isNotEmpty()) { stack.removeAt(stack.lastIndex); true } else false
    /** Only this object on the globe (its orbit, track, footprint) — "3-D orbit view". */
    var globeSolo by mutableStateOf(false)
    var soloId by mutableStateOf<Int?>(null)
    fun showOnGlobe(id: Int, solo: Boolean = false) { stack.clear(); globeSolo = solo; globeFocus = id; tab = Tab.ORBIT }
    /** Chip text while several objects are shown alone on the globe (e.g. all of "My objects"). */
    var soloLabel by mutableStateOf<String?>(null)
    /** Satellites preselected when the ground-station schedule opens (several at once). */
    var stationSats by mutableStateOf<List<Int>?>(null)
    fun showManyOnGlobe(ids: List<Int>, label: String) {
        if (ids.isEmpty()) return
        com.dhruvaxtechnologies.xcosmo.ui.globe.GlobeHost.jsSticky("solo", "XCG.setFilter({onlyIds:[${ids.joinToString(",")}]})")
        soloId = ids.first(); soloLabel = label
        stack.clear(); globeSolo = false; tab = Tab.ORBIT
    }
}

class MainActivity : ComponentActivity() {
    private val nav = Nav()
    private val notifPerm = registerForActivityResult(ActivityResultContracts.RequestPermission()) { Workers.replanSoon(this) }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT))
        super.onCreate(savedInstanceState)
        if (intent?.getBooleanExtra("xc_test_noglobe", false) == true) com.dhruvaxtechnologies.xcosmo.ui.globe.GlobeHost.disabledForTest = true
        // UI test only (qa build): imitate the Play Billing library fault on its own thread; the app must keep running
        if (com.dhruvaxtechnologies.xcosmo.BuildConfig.BUILD_TYPE == "qa" && intent?.getBooleanExtra("xc_test_billing_glitch", false) == true) {
            Thread({
                val e = IllegalStateException("This stopwatch is already running.")
                e.stackTrace = arrayOf(StackTraceElement("com.google.android.gms.internal.play_billing.o", "a", null, 21),
                    StackTraceElement("w6.p", "onServiceDisconnected", null, 120))
                throw e
            }, "PlayBillingLibrary-test").start()
        }
        handleIntent(intent)
        // Native globe (WebView) BEHIND the Compose UI; Compose draws on top with transparent gaps.
        val root = android.widget.FrameLayout(this)
        val compose = androidx.compose.ui.platform.ComposeView(this)
        root.addView(compose, android.widget.FrameLayout.LayoutParams(-1, -1))
        setContentView(root)
        com.dhruvaxtechnologies.xcosmo.ui.globe.GlobeHost.attach(root)
        compose.setContent {
            val lang by Graph.prefs.language.collectAsStateWithLifecycle()
            val onboarded by Graph.prefs.onboarded.collectAsStateWithLifecycle()
            var gateActive by remember { mutableStateOf(false) }
            CompositionLocalProvider(
                LocalLang provides lang.ifBlank { "en" },
                LocalLayoutDirection provides if (lang == "ar") LayoutDirection.Rtl else LayoutDirection.Ltr,
            ) {
                XTheme(lang) {
                    Box(Modifier.fillMaxSize()) {
                        when {
                            lang.isBlank() -> LanguageScreen(onDone = { Graph.prefs.setLanguage(it) })
                            // Entering XCosmo marks onboarding done at once, so the real home screen (and its globe)
                            // is already composed underneath while the gate animates on top of it.
                            !onboarded -> OnboardingScreen(onEnter = {
                                gateActive = true
                                Graph.prefs.setOnboarded(true)
                            })
                            else -> AppRoot(nav)
                        }
                        if (gateActive) com.dhruvaxtechnologies.xcosmo.ui.components.GateOpening(onDone = {
                            gateActive = false
                            if (Build.VERSION.SDK_INT >= 33) notifPerm.launch(Manifest.permission.POST_NOTIFICATIONS)
                            Workers.replanSoon(this@MainActivity)
                        })
                    }
                }
            }
        }
    }

    override fun onDestroy() {
        com.dhruvaxtechnologies.xcosmo.ui.globe.GlobeHost.detach()
        super.onDestroy()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(i: Intent?) {
        val open = i?.getStringExtra("open") ?: return
        when {
            open.startsWith("sat:") -> open.removePrefix("sat:").toIntOrNull()?.let { nav.stack.clear(); nav.push(Route.Sat(it)) }
            open.startsWith("launch:") -> { nav.stack.clear(); nav.tab = Tab.SPACE; nav.push(Route.LaunchDetail(open.removePrefix("launch:"))) }
            open == "events" -> { nav.stack.clear(); nav.tab = Tab.SPACE }
        }
    }
}

@Composable
fun AppRoot(nav: Nav) {
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    LaunchedEffect(Unit) {
        // Refresh everything that is stale; each repo applies its own polite cache rules.
        scope.launch { if (Graph.catalog.size == 0) Graph.catalog.loadFromDisk(); if (Graph.catalog.needsRefresh()) Graph.catalog.refresh() }
        scope.launch { Graph.launches.load() }
        scope.launch { Graph.feed.refresh() }
        scope.launch { Graph.deep.load() }
        scope.launch { if (Graph.fullAccess) Graph.watch.refresh() }
    }
    var crash by androidx.compose.runtime.remember { mutableStateOf(com.dhruvaxtechnologies.xcosmo.Diagnostics.pendingCrash()) }
    val ctx = androidx.compose.ui.platform.LocalContext.current
    // The report was already queued for automatic sending when the crash happened; this only tells the user.
    crash?.let { _ ->
        androidx.compose.runtime.LaunchedEffect(Unit) { com.dhruvaxtechnologies.xcosmo.report.Reporter.scheduleFlush() }
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { com.dhruvaxtechnologies.xcosmo.Diagnostics.clearCrash(); crash = null },
            containerColor = X.Panel,
            title = { Text(t("crash_title")) },
            text = { Text(t("crash_text_auto")) },
            confirmButton = { androidx.compose.material3.TextButton(onClick = {
                com.dhruvaxtechnologies.xcosmo.Diagnostics.clearCrash(); crash = null }) { Text(t("ok")) } },
            dismissButton = { androidx.compose.material3.TextButton(onClick = {
                com.dhruvaxtechnologies.xcosmo.Diagnostics.clearCrash(); crash = null; nav.push(Route.Health) }) { Text(t("details")) } },
        )
    }
    BackHandler(enabled = nav.stack.isNotEmpty() || nav.tab != Tab.ORBIT) {
        if (!nav.pop()) nav.tab = Tab.ORBIT
    }
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            Box(Modifier.weight(1f).fillMaxWidth()) {
                // The 3-D globe lives here permanently, OUTSIDE any animated/alpha layer: a WebView drawn
                // inside a Compose graphics layer (e.g. AnimatedContent fades) renders blank and flickers.
                val tab = nav.tab
                com.dhruvaxtechnologies.xcosmo.ui.globe.GlobeSlot(visible = tab == Tab.ORBIT && nav.stack.isEmpty(), modifier = Modifier.fillMaxSize())
                if (tab != Tab.ORBIT) StarField()
                Box(Modifier.fillMaxSize().statusBarsPadding()) {
                    when (tab) {
                        Tab.ORBIT -> OrbitScreen(nav)
                        Tab.PASSES -> PassesScreen(nav)
                        Tab.FIND -> FindScreen(nav)
                        Tab.WATCH -> WatchScreen(nav)
                        Tab.SPACE -> EventsScreen(nav)
                    }
                }
            }
            BottomBar(nav)
        }
        // detail stack
        val top = nav.stack.lastOrNull()
        if (top != null) {
            Box(Modifier.fillMaxSize()) {
                StarField()
                Box(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
                    when (top) {
                        is Route.Sat -> SatelliteScreen(nav, top.id)
                        is Route.PassDetail -> PassDetailScreen(nav, top.pass)
                        is Route.Stations -> StationsScreen(nav, top.satId)
                        is Route.LaunchDetail -> LaunchDetailScreen(nav, top.id)
                        is Route.SkyView -> SkyViewScreen(nav, top.satId)
                        Route.Settings -> SettingsScreen(nav)
                        Route.Unlock -> UnlockScreen(nav)
                        Route.Sources -> SourcesScreen(nav)
                        Route.Hpop -> HpopScreen(nav)
                        Route.MyObjects -> com.dhruvaxtechnologies.xcosmo.ui.screens.MyObjectsScreen(nav)
                        Route.Health -> com.dhruvaxtechnologies.xcosmo.ui.screens.HealthScreen(nav)
                    }
                }
            }
        }
    }
}

fun shareReport(ctx: android.content.Context, text: String) {
    val i = Intent(Intent.ACTION_SEND).setType("text/plain")
        .putExtra(Intent.EXTRA_SUBJECT, "XCosmo diagnostics").putExtra(Intent.EXTRA_TEXT, text)
    runCatching { ctx.startActivity(Intent.createChooser(i, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

@Composable
private fun BottomBar(nav: Nav) {
    val items = listOf(
        Triple(Tab.ORBIT, Icons.Filled.Public, "tab_orbit"),
        Triple(Tab.PASSES, Icons.Filled.TrackChanges, "tab_passes"),
        Triple(Tab.FIND, Icons.Filled.Search, "tab_find"),
        Triple(Tab.WATCH, Icons.Filled.Shield, "tab_watch"),
        Triple(Tab.SPACE, Icons.Filled.RocketLaunch, "tab_space"),
    )
    Column(Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(X.Deep.copy(alpha = 0.96f), X.Void))).navigationBarsPadding()) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(Brush.horizontalGradient(listOf(Color.Transparent, X.Cyan.copy(alpha = 0.7f), X.Violet.copy(alpha = 0.7f), Color.Transparent))))
        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            for ((tab, icon, key) in items) BarItem(icon, t(key), nav.tab == tab && nav.stack.isEmpty(), Modifier.weight(1f)) {
                nav.stack.clear(); nav.tab = tab
            }
        }
    }
}

@Composable
private fun BarItem(icon: ImageVector, label: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Column(modifier.clickable(onClick = onClick).padding(vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(contentAlignment = Alignment.Center) {
            if (selected) Canvas(Modifier.size(38.dp)) {
                drawCircle(Brush.radialGradient(listOf(X.Cyan.copy(alpha = 0.35f), Color.Transparent)), radius = size.minDimension / 2)
                drawCircle(X.Cyan.copy(alpha = 0.6f), radius = size.minDimension / 2 - 2f, style = androidx.compose.ui.graphics.drawscope.Stroke(1.2f))
                drawCircle(X.Cyan, radius = 2.5f, center = Offset(size.width / 2, 1.5f))
            }
            Icon(icon, label, tint = if (selected) X.Cyan else X.TextFaint, modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.height(2.dp))
        Text(label.uppercase(), style = MaterialTheme.typography.labelSmall, color = if (selected) X.Cyan else X.TextFaint, maxLines = 1)
    }
}
