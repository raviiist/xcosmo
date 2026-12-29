package com.dhruvaxtechnologies.xcosmo.ui.components

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dhruvaxtechnologies.xcosmo.data.Source
import com.dhruvaxtechnologies.xcosmo.i18n.t
import com.dhruvaxtechnologies.xcosmo.ui.theme.Mono
import com.dhruvaxtechnologies.xcosmo.ui.theme.X
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

fun openUrl(ctx: Context, url: String) {
    runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

const val SUPPORT_EMAIL = "experimentxcosmo@gmail.com"
/** Opens the mail app with a message to the developer. Without a mail app, copies the address. */
fun contactDeveloper(ctx: Context, email: String, subject: String) {
    val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:$email"))
        .putExtra(Intent.EXTRA_EMAIL, arrayOf(email))
        .putExtra(Intent.EXTRA_SUBJECT, subject)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    try {
        ctx.startActivity(intent)
    } catch (e: android.content.ActivityNotFoundException) {
        (ctx.getSystemService(Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager)
            ?.setPrimaryClip(android.content.ClipData.newPlainText("email", email))
        android.widget.Toast.makeText(ctx, "📋 $email", android.widget.Toast.LENGTH_LONG).show()
    }
}

private data class Star(val x: Float, val y: Float, val r: Float, val phase: Float, val speed: Float, val tint: Int)

/** Slowly twinkling star field with a faint nebula — the background of every screen. */
@Composable
fun StarField(modifier: Modifier = Modifier, density: Int = 140) {
    val stars = remember { val rnd = Random(42); List(density) { Star(rnd.nextFloat(), rnd.nextFloat(), 0.6f + rnd.nextFloat() * 1.6f, rnd.nextFloat() * 6.28f, 0.5f + rnd.nextFloat() * 1.5f, rnd.nextInt(10)) } }
    val tr = rememberInfiniteTransition(label = "stars")
    val t by tr.animateFloat(0f, 6.2832f, infiniteRepeatable(tween(9000, easing = LinearEasing)), label = "t")
    Canvas(modifier.fillMaxSize()) {
        drawRect(Brush.verticalGradient(listOf(X.Void, Color(0xFF060827), X.Void)))
        drawCircle(Brush.radialGradient(listOf(Color(0x302B1B6E), Color.Transparent), center = Offset(size.width * 0.85f, size.height * 0.15f), radius = size.width * 0.8f),
            radius = size.width * 0.8f, center = Offset(size.width * 0.85f, size.height * 0.15f))
        drawCircle(Brush.radialGradient(listOf(Color(0x2012707E), Color.Transparent), center = Offset(size.width * 0.1f, size.height * 0.8f), radius = size.width * 0.7f),
            radius = size.width * 0.7f, center = Offset(size.width * 0.1f, size.height * 0.8f))
        for (s in stars) {
            val a = 0.35f + 0.65f * (0.5f + 0.5f * sin(t * s.speed + s.phase))
            val c = when (s.tint) { 0 -> X.Cyan; 1 -> X.Violet; else -> Color.White }
            drawCircle(c.copy(alpha = a * 0.9f), radius = s.r, center = Offset(s.x * size.width, s.y * size.height))
        }
    }
}

/** Rotating ring of procedural glyphs — the "alien" signature used as loader and decoration. */
@Composable
fun GlyphRing(size: Dp, color: Color = X.Cyan, modifier: Modifier = Modifier, speedMs: Int = 14000) {
    val tr = rememberInfiniteTransition(label = "ring")
    val a by tr.animateFloat(0f, 360f, infiniteRepeatable(tween(speedMs, easing = LinearEasing)), label = "a")
    val b by tr.animateFloat(360f, 0f, infiniteRepeatable(tween(speedMs * 2 / 3, easing = LinearEasing)), label = "b")
    val glyphs = remember { val r = Random(7); List(28) { r.nextInt(6) } }
    Canvas(modifier.size(size)) {
        val c = center; val R = this.size.minDimension / 2f
        rotate(a, c) {
            drawCircle(color.copy(alpha = 0.55f), R * 0.96f, c, style = Stroke(1.2f))
            glyphs.forEachIndexed { i, g ->
                val ang = i / glyphs.size.toFloat() * 2 * PI.toFloat()
                val p = Offset(c.x + cos(ang) * R * 0.86f, c.y + sin(ang) * R * 0.86f)
                val s = R * 0.05f
                when (g) {
                    0 -> drawLine(color, Offset(p.x - s, p.y), Offset(p.x + s, p.y), 2f, StrokeCap.Round)
                    1 -> drawCircle(color, s * 0.55f, p, style = Stroke(1.5f))
                    2 -> { drawLine(color, Offset(p.x, p.y - s), Offset(p.x, p.y + s), 2f); drawCircle(color, s * 0.3f, p) }
                    3 -> drawLine(color, Offset(p.x - s, p.y - s), Offset(p.x + s, p.y + s), 2f, StrokeCap.Round)
                    4 -> { drawCircle(color, s * 0.25f, Offset(p.x - s * 0.6f, p.y)); drawCircle(color, s * 0.25f, Offset(p.x + s * 0.6f, p.y)) }
                    else -> drawArc(color, 0f, 200f, false, Offset(p.x - s * 0.6f, p.y - s * 0.6f), androidx.compose.ui.geometry.Size(s * 1.2f, s * 1.2f), style = Stroke(1.5f))
                }
            }
        }
        rotate(b, c) {
            drawCircle(X.Violet.copy(alpha = 0.6f), R * 0.70f, c, style = Stroke(1.5f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f))))
            drawArc(color, 20f, 80f, false, Offset(c.x - R * 0.58f, c.y - R * 0.58f), androidx.compose.ui.geometry.Size(R * 1.16f, R * 1.16f), style = Stroke(3f, cap = StrokeCap.Round))
            drawArc(X.Amber, 200f, 50f, false, Offset(c.x - R * 0.58f, c.y - R * 0.58f), androidx.compose.ui.geometry.Size(R * 1.16f, R * 1.16f), style = Stroke(3f, cap = StrokeCap.Round))
        }
        drawCircle(color.copy(alpha = 0.18f), R * 0.12f, c)
        drawCircle(color, R * 0.05f, c)
    }
}

val HudShape = CutCornerShape(topStart = 14.dp, bottomEnd = 14.dp, topEnd = 2.dp, bottomStart = 2.dp)

/** Glass panel with glowing edge and corner brackets. */
@Composable
fun HudPanel(modifier: Modifier = Modifier, accent: Color = X.Cyan, onClick: (() -> Unit)? = null,
             padding: PaddingValues = PaddingValues(14.dp), content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier
            .clip(HudShape)
            .background(Brush.linearGradient(listOf(X.PanelHi.copy(alpha = 0.92f), X.Panel.copy(alpha = 0.88f), X.Deep.copy(alpha = 0.9f))))
            .border(BorderStroke(1.dp, Brush.linearGradient(listOf(accent.copy(alpha = 0.75f), accent.copy(alpha = 0.12f), X.Violet.copy(alpha = 0.4f)))), HudShape)
            .drawBehind {
                val l = 16.dp.toPx(); val w = 2.dp.toPx()
                drawLine(accent, Offset(size.width - l, 0f), Offset(size.width, 0f), w)
                drawLine(accent, Offset(size.width - 0.5f, 0f), Offset(size.width - 0.5f, l), w)
                drawLine(accent, Offset(0f, size.height - 0.5f), Offset(l, size.height - 0.5f), w)
                drawLine(accent, Offset(0.5f, size.height - l), Offset(0.5f, size.height), w)
            }
            .then(if (onClick != null) Modifier.clickable { onClick() } else Modifier)
            .padding(padding),
        content = content,
    )
}

@Composable
fun SectionHeader(text: String, modifier: Modifier = Modifier, accent: Color = X.Cyan, trailing: (@Composable RowScope.() -> Unit)? = null) {
    Row(modifier.fillMaxWidth().padding(top = 18.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Canvas(Modifier.size(10.dp)) {
            drawCircle(accent, size.minDimension / 2, style = Stroke(2f))
            drawCircle(accent, size.minDimension / 6)
        }
        Spacer(Modifier.width(8.dp))
        Text(text.uppercase(), style = MaterialTheme.typography.titleLarge.copy(fontSize = 13.sp), color = accent, maxLines = 1)
        Spacer(Modifier.width(10.dp))
        Box(Modifier.weight(1f).height(1.dp).background(Brush.horizontalGradient(listOf(accent.copy(alpha = 0.6f), Color.Transparent))))
        if (trailing != null) Row(verticalAlignment = Alignment.CenterVertically, content = trailing)
    }
}

/** Big screen title with subtitle, used at the top of each tab. */
@Composable
fun ScreenHeader(title: String, subtitle: String? = null, onBack: (() -> Unit)? = null, actions: @Composable RowScope.() -> Unit = {}) {
    Row(Modifier.fillMaxWidth().padding(start = if (onBack != null) 4.dp else 18.dp, end = 8.dp, top = 8.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically) {
        if (onBack != null) IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, t("back"), tint = X.Cyan) }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.headlineSmall, color = X.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.labelSmall, color = X.CyanDim, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        actions()
    }
}

@Composable
fun HudButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null,
              accent: Color = X.Cyan, filled: Boolean = true, enabled: Boolean = true) {
    val bg = if (filled) Brush.horizontalGradient(listOf(accent.copy(alpha = 0.9f), X.Violet.copy(alpha = 0.85f)))
    else Brush.horizontalGradient(listOf(Color.Transparent, Color.Transparent))
    Row(
        modifier
            .clip(HudShape)
            .background(bg)
            .border(1.dp, accent.copy(alpha = if (enabled) 0.9f else 0.3f), HudShape)
            .clickable(enabled = enabled) { onClick() }
            .padding(horizontal = 16.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
    ) {
        if (icon != null) { Icon(icon, null, tint = if (filled) X.Void else accent, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)) }
        Text(text.uppercase(), style = MaterialTheme.typography.labelLarge, color = if (filled) X.Void else accent, maxLines = 1)
    }
}

@Composable
fun HudChip(text: String, selected: Boolean, onClick: () -> Unit, color: Color = X.Cyan, modifier: Modifier = Modifier, icon: ImageVector? = null) {
    Row(
        modifier
            .clip(RoundedCornerShape(50))
            .background(if (selected) color.copy(alpha = 0.22f) else X.Panel.copy(alpha = 0.6f))
            .border(1.dp, if (selected) color else X.Line, RoundedCornerShape(50))
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) { Icon(icon, null, tint = if (selected) color else X.TextDim, modifier = Modifier.size(15.dp)); Spacer(Modifier.width(5.dp)) }
        else { Box(Modifier.size(7.dp).clip(RoundedCornerShape(50)).background(if (selected) color else X.TextFaint)); Spacer(Modifier.width(6.dp)) }
        Text(text, style = MaterialTheme.typography.labelMedium, color = if (selected) X.Text else X.TextDim, maxLines = 1)
    }
}

@Composable
fun Stat(label: String, value: String, modifier: Modifier = Modifier, color: Color = X.Text) {
    Column(modifier) {
        Text(label.uppercase(), style = MaterialTheme.typography.labelSmall, color = X.TextFaint, maxLines = 1)
        Text(value, style = MaterialTheme.typography.titleMedium.copy(fontFamily = Mono, fontWeight = FontWeight.Normal), color = color, maxLines = 1)
    }
}

/** Small "source" link chip. Long-press-free: a tap shows what it is and offers to open it. */
@Composable
fun SourceChip(source: Source, modifier: Modifier = Modifier, label: String? = null) {
    val ctx = LocalContext.current
    var show by remember { mutableStateOf(false) }
    Row(
        modifier.clip(RoundedCornerShape(4.dp)).background(X.Deep.copy(alpha = 0.7f)).border(1.dp, X.Line, RoundedCornerShape(4.dp))
            .clickable { show = true }.padding(horizontal = 7.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Filled.Link, null, tint = X.CyanDim, modifier = Modifier.size(12.dp))
        Spacer(Modifier.width(4.dp))
        Text(label ?: (t("source") + ": " + source.name.substringBefore(" (").substringBefore(" —")), style = MaterialTheme.typography.labelSmall,
            color = X.CyanDim, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
    if (show) AlertDialog(
        onDismissRequest = { show = false },
        title = { Text(t("source"), style = MaterialTheme.typography.titleLarge) },
        text = {
            Column {
                Text(source.name, style = MaterialTheme.typography.titleSmall, color = X.Text)
                if (source.note.isNotBlank()) { Spacer(Modifier.height(6.dp)); Text(source.note, style = MaterialTheme.typography.bodyMedium, color = X.TextDim) }
                Spacer(Modifier.height(6.dp))
                Text(source.url, style = MaterialTheme.typography.labelSmall, color = X.CyanDim)
            }
        },
        confirmButton = { TextButton(onClick = { show = false; openUrl(ctx, source.url) }) { Text(t("open_source")) } },
        dismissButton = { TextButton(onClick = { show = false }) { Text(t("close")) } },
        containerColor = X.Panel,
    )
}

@Composable
fun Loading(text: String, progress: Float? = null, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        GlyphRing(90.dp, speedMs = 6000)
        Spacer(Modifier.height(14.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium, color = X.TextDim)
        if (progress != null) {
            Spacer(Modifier.height(10.dp))
            LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth(0.7f).height(3.dp), color = X.Cyan, trackColor = X.Line)
        }
    }
}

@Composable
fun EmptyState(title: String, text: String, modifier: Modifier = Modifier, action: (@Composable () -> Unit)? = null) {
    Column(modifier.fillMaxWidth().padding(28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        GlyphRing(70.dp, color = X.Violet, speedMs = 20000)
        Spacer(Modifier.height(12.dp))
        Text(title, style = MaterialTheme.typography.titleMedium, color = X.Text)
        Spacer(Modifier.height(4.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium, color = X.TextDim)
        if (action != null) { Spacer(Modifier.height(14.dp)); action() }
    }
}

/** Gemini explainer card (only when the nightly feed has one for this item). */
@Composable
fun ExplainerCard(text: String?, modifier: Modifier = Modifier) {
    if (text.isNullOrBlank()) return
    HudPanel(modifier.fillMaxWidth(), accent = X.Violet) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            GlyphRing(22.dp, color = X.Violet, speedMs = 8000)
            Spacer(Modifier.width(8.dp))
            Text(t("explainer").uppercase(), style = MaterialTheme.typography.labelMedium, color = X.Violet)
        }
        Spacer(Modifier.height(6.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium, color = X.Text)
        Spacer(Modifier.height(8.dp))
        SourceChip(com.dhruvaxtechnologies.xcosmo.data.Sources.gemini, label = t("ai_written"))
    }
}

/** Shown instead of a feature when the trial is over and the app is not unlocked. */
@Composable
fun LockedCard(feature: String, onUnlock: () -> Unit, modifier: Modifier = Modifier) {
    HudPanel(modifier.fillMaxWidth(), accent = X.Amber) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Lock, null, tint = X.Amber)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(feature, style = MaterialTheme.typography.titleSmall, color = X.Text)
                Text(t("locked_text"), style = MaterialTheme.typography.bodySmall, color = X.TextDim)
            }
        }
        Spacer(Modifier.height(10.dp))
        HudButton(t("unlock"), onUnlock, Modifier.fillMaxWidth(), accent = X.Amber)
    }
}

@Composable
fun GlowDivider(modifier: Modifier = Modifier, color: Color = X.Cyan) {
    Box(modifier.fillMaxWidth().height(1.dp).background(Brush.horizontalGradient(listOf(Color.Transparent, color.copy(alpha = 0.6f), Color.Transparent))))
}

@Composable
fun KeyValue(k: String, v: String, vColor: Color = X.Text, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().padding(vertical = 3.dp)) {
        Text(k, style = MaterialTheme.typography.bodyMedium, color = X.TextDim, modifier = Modifier.weight(0.45f))
        Text(v, style = MaterialTheme.typography.bodyMedium.copy(fontFamily = Mono), color = vColor, modifier = Modifier.weight(0.55f))
    }
}

@Composable
fun TagPill(text: String, color: Color) {
    Text(text.uppercase(), style = MaterialTheme.typography.labelSmall, color = color,
        modifier = Modifier.clip(RoundedCornerShape(3.dp)).background(color.copy(alpha = 0.14f)).border(1.dp, color.copy(alpha = 0.5f), RoundedCornerShape(3.dp))
            .padding(horizontal = 6.dp, vertical = 2.dp))
}

@Composable
fun FullScreenBox(content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize()) { StarField(); content() }
}
