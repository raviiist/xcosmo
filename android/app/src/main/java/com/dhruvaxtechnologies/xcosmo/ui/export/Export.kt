package com.dhruvaxtechnologies.xcosmo.ui.export

import android.app.Activity
import android.content.ContentValues
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.view.PixelCopy
import android.widget.Toast
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.dhruvaxtechnologies.xcosmo.i18n.t
import com.dhruvaxtechnologies.xcosmo.ui.components.HudButton
import com.dhruvaxtechnologies.xcosmo.ui.components.HudChip
import com.dhruvaxtechnologies.xcosmo.ui.theme.X
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.coroutines.resume

/** One sheet of exported data. Cells may be String, Number (written as numbers in Excel) or null. */
class Sheet(val name: String, val headers: List<String>, val rows: List<List<Any?>>, val note: String? = null)

object Exporter {
    private fun stamp(): String = SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(Date())
    fun fileName(base: String, ext: String) =
        "XCosmo-" + base.replace(Regex("[^A-Za-z0-9._-]+"), "_").trim('_').take(48) + "-" + stamp() + "." + ext

    /** UTC ISO time for spreadsheets — unambiguous and sortable. */
    fun utc(ms: Long): String = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }.format(Date(ms))
    fun local(ms: Long): String = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date(ms))

    // ---------------- CSV ----------------
    fun writeCsv(sheets: List<Sheet>, out: OutputStream) {
        val w = out.bufferedWriter(Charsets.UTF_8)
        w.write("﻿") // BOM: Excel then reads Hindi/Arabic/CJK text correctly
        sheets.forEachIndexed { i, s ->
            if (sheets.size > 1) { if (i > 0) w.write("\r\n"); w.write(csvCell("# " + s.name)); w.write("\r\n") }
            s.note?.let { w.write(csvCell("# $it")); w.write("\r\n") }
            w.write(s.headers.joinToString(",") { csvCell(it) }); w.write("\r\n")
            for (r in s.rows) { w.write(r.joinToString(",") { csvCell(it) }); w.write("\r\n") }
        }
        w.flush()
    }
    private fun csvCell(v: Any?): String {
        val s = when (v) { null -> ""; is Double -> if (v.isFinite()) v.toString() else ""; is Float -> v.toDouble().toString(); else -> v.toString() }
        return if (s.any { it == ',' || it == '"' || it == '\n' || it == '\r' }) "\"" + s.replace("\"", "\"\"") + "\"" else s
    }

    // ---------------- XLSX (minimal Office Open XML, one sheet per Sheet) ----------------
    fun writeXlsx(sheets: List<Sheet>, out: OutputStream) {
        val zip = ZipOutputStream(out)
        fun put(name: String, text: String) { zip.putNextEntry(ZipEntry(name)); zip.write(text.toByteArray(Charsets.UTF_8)); zip.closeEntry() }
        val names = uniqueSheetNames(sheets.map { it.name })
        put("[Content_Types].xml", buildString {
            append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?><Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">""")
            append("""<Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/><Default Extension="xml" ContentType="application/xml"/>""")
            append("""<Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>""")
            append("""<Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>""")
            sheets.indices.forEach { append("""<Override PartName="/xl/worksheets/sheet${it + 1}.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>""") }
            append("</Types>")
        })
        put("_rels/.rels", """<?xml version="1.0" encoding="UTF-8" standalone="yes"?><Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/></Relationships>""")
        put("xl/workbook.xml", buildString {
            append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?><workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"><sheets>""")
            names.forEachIndexed { i, n -> append("""<sheet name="${xml(n)}" sheetId="${i + 1}" r:id="rId${i + 1}"/>""") }
            append("</sheets></workbook>")
        })
        put("xl/_rels/workbook.xml.rels", buildString {
            append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?><Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""")
            sheets.indices.forEach { append("""<Relationship Id="rId${it + 1}" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet${it + 1}.xml"/>""") }
            append("""<Relationship Id="rId${sheets.size + 1}" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/></Relationships>""")
        })
        // style 1 = bold header with fill, style 2 = italic grey note
        put("xl/styles.xml", """<?xml version="1.0" encoding="UTF-8" standalone="yes"?><styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><fonts count="3"><font><sz val="11"/><name val="Calibri"/></font><font><b/><sz val="11"/><color rgb="FFFFFFFF"/><name val="Calibri"/></font><font><i/><sz val="10"/><color rgb="FF666666"/><name val="Calibri"/></font></fonts><fills count="3"><fill><patternFill patternType="none"/></fill><fill><patternFill patternType="gray125"/></fill><fill><patternFill patternType="solid"><fgColor rgb="FF0B1A3A"/><bgColor indexed="64"/></patternFill></fill></fills><borders count="1"><border><left/><right/><top/><bottom/><diagonal/></border></borders><cellStyleXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellStyleXfs><cellXfs count="3"><xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0"/><xf numFmtId="0" fontId="1" fillId="2" borderId="0" xfId="0" applyFont="1" applyFill="1"/><xf numFmtId="0" fontId="2" fillId="0" borderId="0" xfId="0" applyFont="1"/></cellXfs><cellStyles count="1"><cellStyle name="Normal" xfId="0" builtinId="0"/></cellStyles></styleSheet>""")
        sheets.forEachIndexed { i, s ->
            zip.putNextEntry(ZipEntry("xl/worksheets/sheet${i + 1}.xml"))
            val w = zip.bufferedWriter(Charsets.UTF_8)
            w.write("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?><worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">""")
            val startRow = if (s.note != null) 2 else 1
            w.write("""<sheetViews><sheetView workbookViewId="0"><pane ySplit="$startRow" topLeftCell="A${startRow + 1}" activePane="bottomLeft" state="frozen"/></sheetView></sheetViews>""")
            // column widths from content (capped)
            w.write("<cols>")
            for (c in s.headers.indices) {
                val len = (sequenceOf(s.headers[c]) + s.rows.asSequence().take(200).map { it.getOrNull(c)?.toString() ?: "" }).maxOf { it.length }
                w.write("""<col min="${c + 1}" max="${c + 1}" width="${(len + 2).coerceIn(8, 60)}" customWidth="1"/>""")
            }
            w.write("</cols><sheetData>")
            var r = 1
            s.note?.let { w.write("""<row r="$r">"""); w.write(cell(0, r, it, 2)); w.write("</row>"); r++ }
            w.write("""<row r="$r">"""); s.headers.forEachIndexed { c, h -> w.write(cell(c, r, h, 1)) }; w.write("</row>"); r++
            for (row in s.rows) {
                w.write("""<row r="$r">"""); row.forEachIndexed { c, v -> w.write(cell(c, r, v, 0)) }; w.write("</row>"); r++
            }
            w.write("</sheetData></worksheet>")
            w.flush()
            zip.closeEntry()
        }
        zip.finish(); zip.flush()
    }

    private fun uniqueSheetNames(n: List<String>): List<String> {
        val seen = HashSet<String>()
        return n.map { raw ->
            var b = raw.replace(Regex("[\\\\/?*\\[\\]:]"), " ").take(28).ifBlank { "Sheet" }
            var k = 2; val base = b
            while (!seen.add(b.lowercase())) { b = "$base ${k++}" }
            b
        }
    }
    private fun col(c: Int): String { var n = c + 1; val sb = StringBuilder(); while (n > 0) { val m = (n - 1) % 26; sb.insert(0, ('A' + m)); n = (n - 1) / 26 }; return sb.toString() }
    private fun cell(c: Int, r: Int, v: Any?, style: Int): String {
        val ref = col(c) + r
        val s = if (style != 0) """ s="$style"""" else ""
        return when (v) {
            null -> ""
            is Number -> { val d = v.toDouble(); if (d.isFinite()) """<c r="$ref"$s><v>$d</v></c>""" else "" }
            is Boolean -> """<c r="$ref" t="b"$s><v>${if (v) 1 else 0}</v></c>"""
            else -> """<c r="$ref" t="inlineStr"$s><is><t xml:space="preserve">${xml(v.toString())}</t></is></c>"""
        }
    }
    private fun xml(s: String) = buildString(s.length) {
        for (ch in s) when {
            ch == '&' -> append("&amp;"); ch == '<' -> append("&lt;"); ch == '>' -> append("&gt;"); ch == '"' -> append("&quot;")
            ch.code < 0x20 && ch != '\t' && ch != '\n' && ch != '\r' -> {}
            else -> append(ch)
        }
    }

    // ---------------- files, save, share ----------------
    fun exportDir(ctx: Context) = File(ctx.cacheDir, "exports").apply { mkdirs(); listFiles()?.filter { System.currentTimeMillis() - it.lastModified() > 86400000L }?.forEach { it.delete() } }

    fun writeFile(ctx: Context, sheets: List<Sheet>, base: String, xlsx: Boolean): File {
        val f = File(exportDir(ctx), fileName(base, if (xlsx) "xlsx" else "csv"))
        f.outputStream().use { if (xlsx) writeXlsx(sheets, it) else writeCsv(sheets, it) }
        return f
    }

    fun mime(f: File) = when (f.extension) {
        "xlsx" -> "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
        "csv" -> "text/csv"; "png" -> "image/png"; else -> "application/octet-stream"
    }

    fun share(ctx: Context, f: File, title: String) {
        val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f)
        val send = Intent(Intent.ACTION_SEND).setType(mime(f)).putExtra(Intent.EXTRA_STREAM, uri)
            .putExtra(Intent.EXTRA_SUBJECT, title).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        ctx.startActivity(Intent.createChooser(send, title).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    /** Saves into Downloads/XCosmo (Android 10+) or the app's own Downloads folder (Android 8–9). Returns a display path. */
    fun saveToDownloads(ctx: Context, f: File): String {
        return if (Build.VERSION.SDK_INT >= 29) {
            val cv = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, f.name)
                put(MediaStore.Downloads.MIME_TYPE, mime(f))
                put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/XCosmo")
            }
            val uri: Uri = ctx.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, cv) ?: error("cannot create file")
            ctx.contentResolver.openOutputStream(uri)!!.use { o -> f.inputStream().use { it.copyTo(o) } }
            "Downloads/XCosmo/${f.name}"
        } else {
            val dir = File(ctx.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), "XCosmo").apply { mkdirs() }
            val dst = File(dir, f.name); f.copyTo(dst, overwrite = true)
            dst.absolutePath
        }
    }

    /** Screenshot of the whole window — PixelCopy also captures the WebGL globe. */
    suspend fun screenshot(activity: Activity): File? {
        val win = activity.window ?: return null
        val v = win.decorView
        if (v.width <= 0 || v.height <= 0) return null
        val bmp = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
        val ok = suspendCancellableCoroutine { cont ->
            try {
                PixelCopy.request(win, bmp, { r -> if (cont.isActive) cont.resume(r == PixelCopy.SUCCESS) }, Handler(Looper.getMainLooper()))
            } catch (e: Exception) { if (cont.isActive) cont.resume(false) }
        }
        if (!ok) return null
        return withContext(Dispatchers.IO) {
            val f = File(exportDir(activity), fileName("screen", "png"))
            f.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            f
        }
    }
}

fun Context.findActivity(): Activity? {
    var c: Context? = this
    while (c is ContextWrapper) { if (c is Activity) return c; c = c.baseContext }
    return null
}

/**
 * Download icon for a screen header. [sheets] is evaluated when the user picks a format,
 * so it always exports what is on screen right now. Pass null to offer only a screenshot.
 */
@Composable
fun ExportAction(title: String, base: String, sheets: (() -> List<Sheet>)?) {
    var open by remember { mutableStateOf(false) }
    IconButton(onClick = { open = true }) { Icon(Icons.Outlined.FileDownload, t("export"), tint = X.Cyan) }
    if (open) ExportDialog(title, base, sheets) { open = false }
}

@Composable
fun ExportDialog(title: String, base: String, sheets: (() -> List<Sheet>)?, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var format by remember { mutableStateOf(if (sheets != null) "xlsx" else "png") }
    var busy by remember { mutableStateOf(false) }
    val savedMsg = t("export_saved"); val failMsg = t("export_failed"); val emptyMsg = t("export_empty")
    fun go(save: Boolean) {
        if (busy) return
        busy = true
        scope.launch {
            try {
                val f: File? = if (format == "png") {
                    onDismiss(); kotlinx.coroutines.delay(450)   // let the dialog disappear before capturing
                    ctx.findActivity()?.let { Exporter.screenshot(it) }
                } else {
                    val data = sheets!!.invoke()
                    if (data.all { it.rows.isEmpty() }) { Toast.makeText(ctx, emptyMsg, Toast.LENGTH_SHORT).show(); null }
                    else withContext(Dispatchers.IO) { Exporter.writeFile(ctx, data, base, format == "xlsx") }
                }
                if (f != null) {
                    if (save) {
                        val where = withContext(Dispatchers.IO) { Exporter.saveToDownloads(ctx, f) }
                        Toast.makeText(ctx, savedMsg.replace("%1", where), Toast.LENGTH_LONG).show()
                    } else Exporter.share(ctx, f, title)
                } else if (format == "png") Toast.makeText(ctx, failMsg, Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                com.dhruvaxtechnologies.xcosmo.Diagnostics.log("export: $e")
                Toast.makeText(ctx, failMsg + " (" + (e.message ?: e.javaClass.simpleName) + ")", Toast.LENGTH_LONG).show()
            } finally { busy = false; onDismiss() }
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = X.Panel,
        title = { Text(t("export_title"), color = X.Text) },
        text = {
            Column {
                Text(title, style = MaterialTheme.typography.bodySmall, color = X.TextDim)
                Spacer(Modifier.height(10.dp))
                Row(Modifier.horizontalScroll(androidx.compose.foundation.rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (sheets != null) {
                        HudChip("Excel (.xlsx)", format == "xlsx", { format = "xlsx" }, X.Lime)
                        HudChip("CSV", format == "csv", { format = "csv" }, X.Cyan)
                    }
                    HudChip(t("export_screenshot"), format == "png", { format = "png" }, X.Violet)
                }
                Spacer(Modifier.height(8.dp))
                Text(when (format) { "xlsx" -> t("export_xlsx_hint"); "csv" -> t("export_csv_hint"); else -> t("export_png_hint") },
                    style = MaterialTheme.typography.labelSmall, color = X.TextFaint)
                Spacer(Modifier.height(12.dp))
                HudButton(t("export_save"), { go(true) }, Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                HudButton(t("export_share"), { go(false) }, Modifier.fillMaxWidth(), filled = false)
            }
        },
        confirmButton = {},
        dismissButton = { androidx.compose.material3.TextButton(onClick = onDismiss) { Text(t("cancel"), color = X.TextDim) } },
        modifier = Modifier.padding(4.dp),
    )
}
