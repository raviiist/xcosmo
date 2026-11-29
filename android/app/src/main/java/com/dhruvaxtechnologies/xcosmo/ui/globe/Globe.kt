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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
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
    @JavascriptInterface fun onError(msg: String) = host.post { host.error.value = msg }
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
    private var loadedVersion = -1
    /** Set only by the emulator UI test (software GPU is too slow for WebGL). */
    @Volatile var disabledForTest = false

    fun post(r: () -> Unit) { main.post(r) }

    internal fun booted() {
        isBooted = true
        val q = ArrayList(queue); queue.clear()
        q.forEach { exec(it) }
    }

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
        }
        isBooted = false
        loadedVersion = -1
        w.loadUrl("https://appassets.androidplatform.net/assets/globe/index.html")
        web = w
        return w
    }

    fun pause() { web?.onPause() }
    fun resume() { web?.onResume() }
}

@Composable
fun GlobeView(modifier: Modifier = Modifier) {
    if (GlobeHost.disabledForTest) { androidx.compose.foundation.layout.Box(modifier); return }
    AndroidView(factory = { ctx -> GlobeHost.webView(ctx) }, modifier = modifier)
    DisposableEffect(Unit) {
        GlobeHost.resume()
        onDispose { GlobeHost.pause() }
    }
}

/** Bridge for the small single-object orbit view. */
class OrbitViewBridge(private val onBoot: () -> Unit) {
    @JavascriptInterface fun onBoot() { Handler(Looper.getMainLooper()).post(onBoot) }
    @JavascriptInterface fun onReady(count: String) {}
    @JavascriptInterface fun onSelect(id: Int) {}
    @JavascriptInterface fun onError(msg: String) { android.util.Log.w("XCOrbit", msg) }
    @JavascriptInterface fun onTime(ms: String) {}
    @JavascriptInterface fun onStats(json: String) {}
}

/**
 * Earth with ONE object and its full orbit, ground track and coverage circle — used on the
 * satellite page. (The main globe shows every object as dots; an orbit appears only for the
 * object you select.) Separate small WebView, destroyed when the page closes.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun SingleOrbitView(row: String, id: Int, observer: Pair<Double, Double>?, modifier: Modifier = Modifier) {
    if (GlobeHost.disabledForTest) { androidx.compose.foundation.layout.Box(modifier); return }
    AndroidView(modifier = modifier, factory = { ctx ->
        val app = ctx.applicationContext
        val loader = WebViewAssetLoader.Builder().addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(app)).build()
        val w = WebView(ctx)
        w.setBackgroundColor(Color.rgb(1, 2, 10))
        w.settings.javaScriptEnabled = true
        w.settings.allowFileAccess = false
        w.settings.allowContentAccess = false
        w.isVerticalScrollBarEnabled = false
        w.overScrollMode = WebView.OVER_SCROLL_NEVER
        w.addJavascriptInterface(OrbitViewBridge {
            val obs = observer?.let { "XCG.setObserver(${it.first},${it.second},16);" } ?: ""
            w.evaluateJavascript("try{XCG.loadRows([$row],$id);${obs}XCG.setRings(true);XCG.setAutoRotate(true);}catch(e){}", null)
        }, "XC")
        w.webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? =
                loader.shouldInterceptRequest(request.url)
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean = true
        }
        w.loadUrl("https://appassets.androidplatform.net/assets/globe/index.html")
        w
    }, onRelease = { it.destroy() })
}
