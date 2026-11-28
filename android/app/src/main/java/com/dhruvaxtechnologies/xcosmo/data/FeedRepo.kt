package com.dhruvaxtechnologies.xcosmo.data

import android.content.Context
import com.dhruvaxtechnologies.xcosmo.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File

data class RemoteConfig(
    val socratesUrl: String? = null,
    val notice: String? = null,
    val generatedAt: String? = null,
)

/**
 * Our own small feed on GitHub Pages, written by a nightly GitHub Action:
 *  - explainers.json: simple explanations of upcoming launches, sky events and famous objects in
 *    10 languages, written by Gemini from the official data (the Gemini key lives only on GitHub);
 *  - config.json: switches that let us fix a data-source URL without an app update.
 */
class FeedRepo(private val ctx: Context) {
    val config = MutableStateFlow(RemoteConfig())
    val explainers = MutableStateFlow<Map<String, Map<String, String>>>(emptyMap())
    private val dir = File(ctx.filesDir, "feed").apply { mkdirs() }

    fun loadCached() {
        runCatching { parseConfig(File(dir, "config.json").readText()) }
        runCatching { parseExplainers(File(dir, "explainers.json").readText()) }
    }

    suspend fun refresh(force: Boolean = false) = withContext(Dispatchers.IO) {
        val f = File(dir, "explainers.json")
        if (!force && f.exists() && System.currentTimeMillis() - f.lastModified() < 6 * 3600_000L) { loadCached(); return@withContext }
        if (BuildConfig.FEED_BASE_URL.isBlank()) return@withContext
        runCatching {
            val c = Net.get(BuildConfig.FEED_BASE_URL + "config.json")
            if (c.code == 200) { File(dir, "config.json").writeText(c.body); parseConfig(c.body) }
        }
        runCatching {
            val e = Net.get(BuildConfig.FEED_BASE_URL + "explainers.json")
            if (e.code == 200) { f.writeText(e.body); parseExplainers(e.body) }
        }
    }

    private fun parseConfig(s: String) {
        val o = JSONObject(s)
        config.value = RemoteConfig(o.optString("socratesUrl").ifBlank { null }, o.optString("notice").ifBlank { null },
            o.optString("generated").ifBlank { null })
    }

    private fun parseExplainers(s: String) {
        val items = JSONObject(s).optJSONObject("items") ?: return
        val map = HashMap<String, Map<String, String>>()
        for (k in items.keys()) {
            val o = items.optJSONObject(k) ?: continue
            val langs = HashMap<String, String>()
            for (l in o.keys()) langs[l] = o.optString(l)
            map[k] = langs
        }
        explainers.value = map
    }

    /** Explainer text for [key] in [lang], falling back to English. */
    fun explainer(key: String, lang: String): String? {
        val m = explainers.value[key] ?: return null
        return m[lang]?.takeIf { it.isNotBlank() } ?: m["en"]
    }
}
