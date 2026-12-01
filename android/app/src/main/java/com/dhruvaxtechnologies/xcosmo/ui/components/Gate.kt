package com.dhruvaxtechnologies.xcosmo.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.dhruvaxtechnologies.xcosmo.i18n.t
import com.dhruvaxtechnologies.xcosmo.ui.theme.X
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

private val FlashWhite = Color(0xFFD9FDFF)
private val BronzeHi = Color(0xFF8A4A2A)
private val BronzeMid = Color(0xFF5A2A1A)
private val BronzeLo = Color(0xFF2A120A)
private val Engrave = Color(0xFF1A0804)
private val EngraveLight = Color(0x66FFB070)

private fun seg(p: Float, a: Float, b: Float): Float = ((p - a) / (b - a)).coerceIn(0f, 1f)

private fun easeInOutCubic(x: Float): Float =
    if (x < 0.5f) 4f * x * x * x else 1f - (-2f * x + 2f) * (-2f * x + 2f) * (-2f * x + 2f) / 2f

/**
 * Background of the onboarding "where are you" step, shown before entering XCosmo.
 * A dark perspective grid under a glowing portal ring, so it looks different from the
 * starfield used elsewhere and from the app itself.
 */
@Composable
fun GatewayBackground(modifier: Modifier = Modifier) {
    val tr = rememberInfiniteTransition(label = "gateway")
    val t by tr.animateFloat(0f, 1f, infiniteRepeatable(tween(4000, easing = LinearEasing)), label = "gt")
    val pulse by tr.animateFloat(0.55f, 1f, infiniteRepeatable(tween(2200, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "gp")
    Canvas(modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val horizon = h * 0.6f
        val vp = Offset(w / 2f, horizon)

        drawRect(Brush.verticalGradient(listOf(X.Void, Color(0xFF0B0632), Color(0xFF1C0A44)), startY = 0f, endY = horizon))
        drawRect(Color(0xFF05021A), topLeft = Offset(0f, horizon), size = Size(w, h - horizon))
        drawRect(
            Brush.radialGradient(
                listOf(X.Cyan.copy(alpha = 0.28f * pulse), Color(0xFF7A3CFF).copy(alpha = 0.14f), Color.Transparent),
                center = vp, radius = w * 0.7f
            )
        )
        for (i in -8..8) {
            val xb = w / 2f + i * w / 8f
            drawLine(X.Violet.copy(alpha = 0.22f), vp, Offset(xb, h), strokeWidth = 1.2f)
        }
        for (k in 0 until 14) {
            val z = ((k + t) / 14f).let { it * it }
            val y = horizon + (h - horizon) * z
            drawLine(X.Violet.copy(alpha = (0.05f + 0.35f * z).coerceIn(0f, 1f)), Offset(0f, y), Offset(w, y), strokeWidth = 1.2f + z)
        }
        val rx = w * 0.32f
        val ry = rx * 0.32f
        for (j in 0 until 3) {
            val f = ((t + j / 3f) % 1f)
            val er = rx * (0.6f + 0.9f * f)
            drawOval(X.Cyan.copy(alpha = ((1f - f) * 0.45f).coerceIn(0f, 1f)),
                topLeft = Offset(vp.x - er, vp.y - ry * (0.6f + 0.9f * f)), size = Size(er * 2f, ry * (0.6f + 0.9f * f) * 2f),
                style = Stroke(width = 2f))
        }
        drawOval(X.Cyan.copy(alpha = 0.9f * pulse), topLeft = Offset(vp.x - rx, vp.y - ry), size = Size(rx * 2f, ry * 2f), style = Stroke(width = 4f))
        drawOval(X.Violet.copy(alpha = 0.6f), topLeft = Offset(vp.x - rx * 0.9f, vp.y - ry * 0.9f), size = Size(rx * 1.8f, ry * 1.8f), style = Stroke(width = 1.5f))
        val sy = t * h
        drawRect(Brush.verticalGradient(listOf(Color.Transparent, X.Cyan.copy(alpha = 0.08f), Color.Transparent), startY = sy - 40f, endY = sy + 40f))
    }
}

/** Jagged electric arc from [a] to [b]: a cyan glow with a white core. */
private fun DrawScope.bolt(rnd: Random, a: Offset, b: Offset, jitter: Float, alpha: Float) {
    if (alpha <= 0.01f) return
    val n = 9
    var prev = a
    for (i in 1..n) {
        val f = i.toFloat() / n
        val wob = if (i == n) 0f else 1f
        val cur = Offset(
            a.x + (b.x - a.x) * f + (rnd.nextFloat() - 0.5f) * jitter * 2f * wob,
            a.y + (b.y - a.y) * f + (rnd.nextFloat() - 0.5f) * jitter * 2f * wob
        )
        drawLine(X.Cyan.copy(alpha = (0.35f * alpha).coerceIn(0f, 1f)), prev, cur, strokeWidth = 7f)
        drawLine(Color.White.copy(alpha = (0.95f * alpha).coerceIn(0f, 1f)), prev, cur, strokeWidth = 2f)
        prev = cur
    }
}

/**
 * Full-screen gate played when the user taps "Enter XCosmo". Bronze doors, riveted and
 * engraved, charge with lightning along the seam, then part onto a warp tunnel and flash
 * into the app. It consumes all touches while it runs.
 */
@Composable
fun GateOpening(onDone: () -> Unit) {
    val anim = remember { Animatable(0f) }
    val finish by rememberUpdatedState(onDone)
    val tr = rememberInfiniteTransition(label = "gatefx")
    val fl by tr.animateFloat(0f, 1f, infiniteRepeatable(tween(1000, easing = LinearEasing)), label = "fl")
    val rust = remember { val r = Random(5); List(320) { Triple(r.nextFloat(), r.nextFloat(), 0.10f + r.nextFloat() * 0.25f) } }
    val streaks = remember {
        val r = Random(11)
        List(90) { Triple(r.nextFloat() * 6.2832f, r.nextFloat(), 0.35f + r.nextFloat() * 0.65f) }
    }
    LaunchedEffect(Unit) {
        anim.animateTo(1f, tween(2800, easing = LinearEasing))
        finish()
    }
    val p = anim.value
    val charge = seg(p, 0f, 0.3f)
    val open = easeInOutCubic(seg(p, 0.28f, 0.66f))
    val tunnel = seg(p, 0.55f, 0.95f)
    val flash = seg(p, 0.9f, 1f)
    val textA = seg(p, 0.04f, 0.2f) * (1f - seg(p, 0.55f, 0.75f))
    val frame = (fl * 12f).toInt()

    Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { } }) {
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val c = Offset(w / 2f, h / 2f)
            val maxR = hypot(w / 2f, h / 2f)
            val half = w / 2f
            val shift = open * half
            val crackle = Random(frame * 7 + 1)

            // Engraving helpers: a dark groove with a lit lip below it
            fun engraveRing(cx: Float, cy: Float, r: Float, width: Float) {
                drawCircle(EngraveLight, radius = r, center = Offset(cx + 1.5f, cy + 1.5f), style = Stroke(width))
                drawCircle(Engrave, radius = r, center = Offset(cx, cy), style = Stroke(width))
            }
            fun engravePoly(pts: List<Offset>, width: Float) {
                for (i in 0 until pts.size - 1) {
                    drawLine(EngraveLight, Offset(pts[i].x + 1.5f, pts[i].y + 1.5f), Offset(pts[i + 1].x + 1.5f, pts[i + 1].y + 1.5f), strokeWidth = width)
                    drawLine(Engrave, pts[i], pts[i + 1], strokeWidth = width)
                }
            }

            // 1. Dark, warm tunnel revealed as the doors part
            drawRect(
                Brush.radialGradient(
                    listOf(Color(0xFFFFD7A0).copy(alpha = 0.85f * tunnel), Color(0xFF8A3A1A).copy(alpha = 0.5f * tunnel), Color(0xFF1A0804)),
                    center = c, radius = maxR * 0.75f
                )
            )
            if (tunnel > 0f) {
                for ((ang, off, sp) in streaks) {
                    val dx = cos(ang)
                    val dy = sin(ang)
                    val r0 = maxR * (0.02f + off * 0.5f * tunnel)
                    val r1 = r0 + maxR * sp * tunnel * 0.9f
                    drawLine(Color(0xFFFFE6C2).copy(alpha = ((0.2f + 0.8f * sp) * tunnel).coerceIn(0f, 1f)),
                        Offset(c.x + dx * r0, c.y + dy * r0), Offset(c.x + dx * r1, c.y + dy * r1),
                        strokeWidth = 1.5f + 2f * sp)
                }
            }
            // Lightning inside the tunnel as the doors clear
            if (open > 0.3f && flash < 1f) {
                repeat(3) {
                    val ang = crackle.nextFloat() * 6.2832f
                    val a = Offset(c.x + cos(ang) * maxR * 0.05f, c.y + sin(ang) * maxR * 0.05f)
                    val b = Offset(c.x + cos(ang) * maxR * 0.4f, c.y + sin(ang) * maxR * 0.4f)
                    bolt(crackle, a, b, 22f, tunnel * (1f - flash))
                }
            }

            // 2. Bronze doors: plates, rust, rivets, engraved rings and a lightning glyph
            fun door(x: Float) {
                drawRect(
                    Brush.horizontalGradient(listOf(BronzeLo, BronzeHi, BronzeMid, BronzeLo), startX = x, endX = x + half),
                    topLeft = Offset(x, 0f), size = Size(half, h)
                )
                // Plate seams
                for (k in 1 until 6) {
                    val y = h * k / 6f
                    drawLine(Engrave, Offset(x, y), Offset(x + half, y), strokeWidth = 3f)
                    drawLine(Color(0x44FFB070), Offset(x, y + 2f), Offset(x + half, y + 2f), strokeWidth = 1f)
                }
                // Rust and wear
                for ((nx, ny, a) in rust) {
                    drawCircle(Engrave.copy(alpha = a), radius = 2.5f, center = Offset(x + nx * half, ny * h))
                }
                // Rivets along the outer and inner edges
                for (k in 0 until 10) {
                    val y = h * (k + 0.5f) / 10f
                    for (rx in listOf(x + half * 0.04f, x + half * 0.96f)) {
                        drawCircle(Engrave, radius = 6.5f, center = Offset(rx, y))
                        drawCircle(EngraveLight, radius = 3f, center = Offset(rx - 1.5f, y - 1.5f))
                    }
                }
                // Engraved concentric rings and a broken rune ring
                val cx = x + half / 2f
                val cy = h / 2f
                val R = minOf(half, h) * 0.34f
                engraveRing(cx, cy, R, 4f)
                engraveRing(cx, cy, R * 0.78f, 2.5f)
                for (k in 0 until 6) {
                    drawArc(Engrave, startAngle = k * 60f + 8f, sweepAngle = 40f, useCenter = false,
                        topLeft = Offset(cx - R * 1.12f, cy - R * 1.12f), size = Size(R * 2.24f, R * 2.24f), style = Stroke(3f))
                }
                // Lightning glyph in the medallion
                val g = R * 0.55f
                engravePoly(
                    listOf(
                        Offset(cx + g * 0.25f, cy - g), Offset(cx - g * 0.35f, cy - g * 0.1f),
                        Offset(cx + g * 0.3f, cy + g * 0.05f), Offset(cx - g * 0.25f, cy + g)
                    ), 5f
                )
            }
            door(-shift)
            door(half + shift)

            // Inner edge of each door glows while charging
            val edgeA = (0.3f + 0.7f * charge) * (1f - flash)
            drawLine(X.Cyan.copy(alpha = edgeA), Offset(half - shift, 0f), Offset(half - shift, h), strokeWidth = 3f)
            drawLine(X.Cyan.copy(alpha = edgeA), Offset(half + shift, 0f), Offset(half + shift, h), strokeWidth = 3f)

            // 3. Light seam between the doors
            val seamW = 4f + 60f * open
            val seamA = (0.35f + 0.65f * charge) * (1f - flash)
            drawRect(
                Brush.horizontalGradient(
                    listOf(Color.Transparent, X.Cyan.copy(alpha = seamA * 0.6f), Color.White.copy(alpha = seamA),
                        X.Cyan.copy(alpha = seamA * 0.6f), Color.Transparent),
                    startX = c.x - seamW, endX = c.x + seamW
                ),
                topLeft = Offset(c.x - seamW, 0f), size = Size(seamW * 2f, h)
            )

            // 4. Lightning crawling along the seam and across the doors while charging
            val boltA = charge * (1f - open) * (1f - flash)
            if (boltA > 0.02f) {
                repeat(3) {
                    val y0 = crackle.nextFloat() * h * 0.3f
                    bolt(crackle, Offset(c.x, y0), Offset(c.x + (crackle.nextFloat() - 0.5f) * 30f, h * (0.5f + crackle.nextFloat() * 0.5f)), 16f, boltA)
                }
                repeat(2) {
                    val y = h * (0.15f + crackle.nextFloat() * 0.7f)
                    val side = if (crackle.nextBoolean()) 1f else -1f
                    bolt(crackle, Offset(c.x, y), Offset(c.x + side * w * (0.15f + crackle.nextFloat() * 0.2f), y + (crackle.nextFloat() - 0.5f) * 80f), 14f, boltA * 0.9f)
                }
            }

            // 5. Final flash into the app
            if (flash > 0f) drawRect(FlashWhite.copy(alpha = flash))
        }

        Text(
            t("enter_xcosmo").uppercase(),
            style = MaterialTheme.typography.titleMedium,
            color = X.Cyan.copy(alpha = textA),
            textAlign = TextAlign.Center,
            modifier = Modifier.align(Alignment.Center)
        )
        Box(
            Modifier.align(Alignment.BottomCenter).padding(bottom = 56.dp).fillMaxWidth(0.6f).height(2.dp)
                .background(X.Cyan.copy(alpha = 0.2f))
        ) {
            Box(Modifier.fillMaxWidth(p).height(2.dp).background(X.Cyan))
        }
    }
}

/**
 * Brief light veil that fades out once the main app has appeared, so the
 * flash from [GateOpening] hands over smoothly to the normal background.
 */
@Composable
fun GateVeil(onFinished: () -> Unit) {
    val a = remember { Animatable(1f) }
    val finish by rememberUpdatedState(onFinished)
    LaunchedEffect(Unit) {
        a.animateTo(0f, tween(1000, easing = FastOutSlowInEasing))
        finish()
    }
    Box(
        Modifier.fillMaxSize().background(FlashWhite.copy(alpha = a.value))
            .pointerInput(Unit) { detectTapGestures { } }
    )
}
