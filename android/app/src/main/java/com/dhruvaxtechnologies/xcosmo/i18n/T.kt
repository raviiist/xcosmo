package com.dhruvaxtechnologies.xcosmo.i18n

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf

/** The ten app languages (code, name in that language). */
val LANGUAGES = listOf(
    "en" to "English", "hi" to "हिन्दी", "es" to "Español", "fr" to "Français", "de" to "Deutsch",
    "pt" to "Português", "ru" to "Русский", "ar" to "العربية", "zh" to "中文", "ja" to "日本語",
)

val LocalLang = staticCompositionLocalOf { "en" }

object T {
    private val tables: Map<String, Map<String, String>> by lazy {
        mapOf("en" to En.map, "hi" to Hi.map, "es" to Es.map, "fr" to Fr.map, "de" to De.map,
            "pt" to Pt.map, "ru" to Ru.map, "ar" to Ar.map, "zh" to Zh.map, "ja" to Ja.map)
    }

    fun raw(lang: String, key: String): String = tables[lang]?.get(key) ?: En.map[key] ?: key

    /** Translated string with %1, %2 … placeholders filled. */
    fun tr(lang: String, key: String, vararg args: String): String {
        var s = raw(lang, key)
        args.forEachIndexed { i, a -> s = s.replace("%${i + 1}", a) }
        return s
    }
}

@Composable
@ReadOnlyComposable
fun t(key: String, vararg args: String): String = T.tr(LocalLang.current, key, *args)
