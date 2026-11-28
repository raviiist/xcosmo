package com.dhruvaxtechnologies.xcosmo.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.dhruvaxtechnologies.xcosmo.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.GZIPInputStream

class HttpResult(val code: Int, val body: String, val lastModified: String? = null) {
    val ok: Boolean get() = code == 200
}

class HttpException(val code: Int, message: String) : IOException(message)

/** Plain HTTPS client (no third-party libraries). Every provider is called politely and identified. */
object Net {
    val userAgent: String = buildString {
        append("XCosmo/").append(BuildConfig.VERSION_NAME).append(" (Android; DhruvaX Technologies")
        if (BuildConfig.SUPPORT_EMAIL.isNotBlank()) append("; ").append(BuildConfig.SUPPORT_EMAIL)
        append(")")
    }

    suspend fun get(url: String, headers: Map<String, String> = emptyMap(), timeoutMs: Int = 30000,
                    maxBytes: Int = 64 * 1024 * 1024): HttpResult = withContext(Dispatchers.IO) {
        val c = (URL(url).openConnection() as HttpURLConnection)
        try {
            c.connectTimeout = 15000
            c.readTimeout = timeoutMs
            c.instanceFollowRedirects = true
            c.setRequestProperty("User-Agent", userAgent)
            c.setRequestProperty("Accept-Encoding", "gzip")
            headers.forEach { (k, v) -> c.setRequestProperty(k, v) }
            val code = c.responseCode
            val stream = (if (code in 200..299) c.inputStream else c.errorStream)
            val body = stream?.use { s ->
                val input = if ("gzip".equals(c.contentEncoding, true)) GZIPInputStream(s) else s
                val out = ByteArrayOutputStream()
                val buf = ByteArray(64 * 1024)
                var total = 0
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    total += n
                    if (total > maxBytes) throw IOException("response too large")
                    out.write(buf, 0, n)
                }
                out.toString("UTF-8")
            } ?: ""
            HttpResult(code, body, c.getHeaderField("Last-Modified"))
        } finally {
            c.disconnect()
        }
    }

    /** POST form data (used only for the optional Space-Track sign-in). Returns body and cookies. */
    suspend fun postForm(url: String, form: Map<String, String>): Pair<HttpResult, List<String>> = withContext(Dispatchers.IO) {
        val c = (URL(url).openConnection() as HttpURLConnection)
        try {
            c.requestMethod = "POST"
            c.doOutput = true
            c.connectTimeout = 15000
            c.readTimeout = 30000
            c.setRequestProperty("User-Agent", userAgent)
            c.setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
            val data = form.entries.joinToString("&") { (k, v) ->
                java.net.URLEncoder.encode(k, "UTF-8") + "=" + java.net.URLEncoder.encode(v, "UTF-8")
            }
            c.outputStream.use { it.write(data.toByteArray()) }
            val code = c.responseCode
            val body = (if (code in 200..299) c.inputStream else c.errorStream)?.bufferedReader()?.use { it.readText() } ?: ""
            val cookies = c.headerFields["Set-Cookie"] ?: c.headerFields["set-cookie"] ?: emptyList()
            HttpResult(code, body) to cookies
        } finally {
            c.disconnect()
        }
    }

    fun isOnline(ctx: Context): Boolean {
        val cm = ctx.getSystemService(ConnectivityManager::class.java) ?: return true
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    fun isUnmetered(ctx: Context): Boolean {
        val cm = ctx.getSystemService(ConnectivityManager::class.java) ?: return true
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
    }
}

/** Minimal RFC-4180 CSV parser (quoted fields, embedded commas / quotes). */
object Csv {
    fun parse(text: String): List<List<String>> {
        val rows = ArrayList<List<String>>()
        var row = ArrayList<String>()
        val f = StringBuilder()
        var q = false
        var i = 0
        val n = text.length
        while (i < n) {
            val ch = text[i]
            if (q) {
                if (ch == '"') {
                    if (i + 1 < n && text[i + 1] == '"') { f.append('"'); i++ } else q = false
                } else f.append(ch)
            } else when (ch) {
                '"' -> q = true
                ',' -> { row.add(f.toString()); f.setLength(0) }
                '\r' -> {}
                '\n' -> { row.add(f.toString()); f.setLength(0); if (row.size > 1 || row[0].isNotEmpty()) rows.add(row); row = ArrayList() }
                else -> f.append(ch)
            }
            i++
        }
        if (f.isNotEmpty() || row.isNotEmpty()) { row.add(f.toString()); rows.add(row) }
        return rows
    }

    /** Parses with a header row into maps. */
    fun records(text: String): List<Map<String, String>> {
        val rows = parse(text)
        if (rows.isEmpty()) return emptyList()
        val h = rows[0].map { it.trim().trimStart('﻿') }
        return rows.drop(1).map { r -> h.indices.associate { h[it] to (r.getOrNull(it) ?: "").trim() } }
    }
}
