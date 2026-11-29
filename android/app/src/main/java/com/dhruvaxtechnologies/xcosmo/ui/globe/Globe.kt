package com.dhruvaxtechnologies.xcosmo.ui.globe

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.os.Handler
import android.os.Looper
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.runtime.Composable
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.Modifier
import androidx.webkit.WebViewAssetLoader
import kotlinx.coroutines.flow.MutableStateFlow
import org.json.JSONObject
import java.io.File

data class GlobeStats(val leo: Int = 0, val meo: Int = 0, val geo: Int = 0, val heo: Int = 0,
                      val debris: Int = 0, val rocket: Int = 0, val shown: Int = 0, val total: Int = 0)

/** Called from JavaScript (globe.js). Keep the method names in sync with window.XC in main.js. */
class GlobeBridge(private val host: GlobeHost) {
    @JavascriptInterface fun onBoot() = host.post { host.booted() }
    @JavascriptInterface fun onReady(count: String) = host.post { host.loaded.value = count.toIntOrNull() ?: 0 }
    @JavascriptInterface fun onSelect(id: Int) = host.post { host.selected.value = if (id < 0) null else id }
    @JavascriptInterface fun onError(msg: String) = host.post {
        host.error.value = msg
        com.dhruvaxtechnologies.xcosmo.Diagnostics.log("globe: $msg")
        if (msg.contains("context lost", true)) host.rendererGone("WebGL context lost")
    }
    @JavascriptInterface fun onTime(ms: String) { ms.toLongOrNull()?.let { host.simTimeMs.value = it } }
    @JavascriptInterface fun onStats(json: String) = host.post {
        runCatching {
            val o = JSONObject(json)
            host.stats.value = GlobeStats(o.optInt("LEO"), o.optInt("MEO"), o.optInt("GEO"), o.optInt("HEO"),
                o.optInt("debris"), o.optInt("rocket"), o.optInt("shown"), o.optInt("total"))
        }
    }
}

/**
 * Owns one WebView for the whole app session so the 3-D globe (and its 20 000+ objects) is not
 * rebuilt every time the user switches tabs.
 */
object GlobeHost {
    private val main = Handler(Looper.getMainLooper())
    private var web: WebView? = null
    private var isBooted = false
    private val queue = ArrayList<String>()
    val loaded = MutableStateFlow(0)
    val selected = MutableStateFlow<Int?>(null)
    val stats = MutableStateFlow(GlobeStats())
    val error = MutableStateFlow<String?>(null)
    val simTimeMs = MutableStateFlow(System.currentTimeMillis())
    /** Times the WebView's renderer/GPU process died or the WebGL context was lost this session. */
    val failures = MutableStateFlow(0)
    private var container: android.widget.FrameLayout? = null
    private var visibleNow = false
    private var bounds = android.graphics.Rect()
    val lite: Boolean get() = failures.value >= 1
    private var loadedVersion = -1
    /** Set only by the emulator UI test (software GPU is too slow for WebGL). */
    @Volatile var disabledForTest = false

    fun post(r: () -> Unit) { main.post(r) }

    internal fun booted() {
        isBooted = true
        val q = ArrayList(queue); queue.clear()
        q.forEach { exec(it) }
    }

    private val sticky = LinkedHashMap<String, String>()

    /** Like [js], but remembered and replayed if the globe has to be rebuilt. */
    fun jsSticky(key: String, code: String) { main.post { sticky[key] = code }; js(code) }

    /** Runs JS now or after the page has booted. */
    fun js(code: String) {
        main.post {
            if (isBooted && web != null) exec(code) else queue.add(code)
        }
    }

    private fun exec(code: String) { web?.evaluateJavascript("try{$code}catch(e){}", null) }

    fun loadCatalog(version: Int, file: File) {
        if (version == loadedVersion || !file.exists()) return
        loadedVersion = version
        js("XCG.load('https://appassets.androidplatform.net/data/globe.json?v=$version')")
    }

    @SuppressLint("SetJavaScriptEnabled")
    fun webView(ctx: Context): WebView {
        web?.let { w -> (w.parent as? ViewGroup)?.removeView(w); return w }
        val app = ctx.applicationContext
        val loader = WebViewAssetLoader.Builder()
            .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(app))
            .addPathHandler("/data/", WebViewAssetLoader.InternalStoragePathHandler(app, File(app.filesDir, "globe").apply { mkdirs() }))
            .build()
        val w = WebView(app)
        w.setBackgroundColor(Color.rgb(1, 2, 10))
        w.settings.javaScriptEnabled = true
        w.settings.domStorageEnabled = true
        w.settings.allowFileAccess = false
        w.settings.allowContentAccess = false
        w.settings.mediaPlaybackRequiresUserGesture = true
        w.isVerticalScrollBarEnabled = false
        w.isHorizontalScrollBarEnabled = false
        w.overScrollMode = WebView.OVER_SCROLL_NEVER
        w.addJavascriptInterface(GlobeBridge(this), "XC")
        w.webChromeClient = object : android.webkit.WebChromeClient() {
            override fun onConsoleMessage(m: android.webkit.ConsoleMessage): Boolean {
                android.util.Log.i("XCGlobe", "${m.messageLevel()} ${m.message()} @${m.lineNumber()}")
                return true
            }
        }
        w.webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? =
                loader.shouldInterceptRequest(request.url)
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean = true
            // Without this, a crash of WebView's renderer/GPU process kills the whole app.
            override fun onRenderProcessGone(view: WebView, detail: android.webkit.RenderProcessGoneDetail): Boolean {
                rendererGone("renderer gone (crashed=${detail.didCrash()})")
                return true
            }
        }
        isBooted = false
        loadedVersion = -1
        queue.addAll(sticky.values)
        w.loadUrl("https://appassets.androidplatform.net/assets/globe/index.html" + if (lite) "?lite=1" else "")
        web = w
        return w
    }

    /**
     * The globe WebView is a plain Android View placed BEHIND the Compose UI (sibling in the
     * activity's FrameLayout) — not inside Compose. WebGL in a WebView nested in Compose can render
     * blank, flicker or crash; as a normal view it behaves like in any browser app.
     */
    fun attach(c: android.widget.FrameLayout) {
        container = c
        if (disabledForTest || failures.value >= 3) return
        val w = webView(c.context)
        c.addView(w, 0, android.widget.FrameLayout.LayoutParams(android.widget.FrameLayout.LayoutParams.MATCH_PARENT, android.widget.FrameLayout.LayoutParams.MATCH_PARENT))
        w.visibility = if (visibleNow) android.view.View.VISIBLE else android.view.View.INVISIBLE
        applyLayout()
    }

    fun detach() {
        web?.let { (it.parent as? ViewGroup)?.removeView(it) }
        container = null
    }

    /** Show/hide; hidden globe is paused so it costs no GPU. */
    fun setVisible(v: Boolean) {
        visibleNow = v
        web?.let { w ->
            w.visibility = if (v) android.view.View.VISIBLE else android.view.View.INVISIBLE
            if (v) { w.onResume(); w.resumeTimers() } else w.onPause()
        }
    }

    /** Place the globe in the given window rectangle (the area between the status and bottom bars). */
    fun setBounds(r: android.graphics.Rect) {
        if (r == bounds) return
        bounds = android.graphics.Rect(r)
        applyLayout()
    }

    private fun applyLayout() {
        val w = web ?: return
        val c = container ?: return
        if (bounds.isEmpty) return
        val lp = (w.layoutParams as? android.widget.FrameLayout.LayoutParams)
            ?: android.widget.FrameLayout.LayoutParams(android.widget.FrameLayout.LayoutParams.MATCH_PARENT, android.widget.FrameLayout.LayoutParams.MATCH_PARENT)
        val loc = IntArray(2); c.getLocationInWindow(loc)
        lp.width = bounds.width(); lp.height = bounds.height()
        lp.leftMargin = bounds.left - loc[0]; lp.topMargin = bounds.top - loc[1]
        w.layoutParams = lp
        setVisible(visibleNow)
    }

    /** Drop the dead WebView and build a new (lighter) one, unless it keeps failing. */
    fun rendererGone(why: String) {
        com.dhruvaxtechnologies.xcosmo.Diagnostics.log("globe $why")
        val w = web ?: return
        web = null
        isBooted = false
        loadedVersion = -1
        queue.clear()
        loaded.value = 0
        runCatching { (w.parent as? ViewGroup)?.removeView(w); w.destroy() }
        failures.value = failures.value + 1
        val c = container
        if (failures.value < 3 && c != null) main.postDelayed({
            if (web == null && container != null) {
                attach(c)
                reloadCatalog(com.dhruvaxtechnologies.xcosmo.Graph.catalog.version.value, com.dhruvaxtechnologies.xcosmo.Graph.catalog.globeFile)
            }
        }, 800)
    }

    /** Re-send state after a rebuild (pins, filters, observer are re-pushed by OrbitScreen effects). */
    fun reloadCatalog(version: Int, file: File) { loadedVersion = -1; loadCatalog(version, file) }

    fun pause() { web?.onPause() }
    fun resume() { web?.onResume() }
}

/**
 * Marks where the globe should appear. The globe itself is the native WebView behind the Compose
 * UI; this slot tells it its rectangle and whether it should be visible.
 */
@Composable
fun GlobeSlot(visible: Boolean, modifier: Modifier = Modifier) {
    androidx.compose.foundation.layout.Box(modifier.onGloballyPositioned { c ->
        val r = c.boundsInWindow()
        GlobeHost.setBounds(android.graphics.Rect(r.left.toInt(), r.top.toInt(), r.right.toInt(), r.bottom.toInt()))
    })
    androidx.compose.runtime.LaunchedEffect(visible) { GlobeHost.setVisible(visible) }
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { GlobeHost.setVisible(false) } }
}
