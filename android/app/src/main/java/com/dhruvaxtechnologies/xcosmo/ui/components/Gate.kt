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
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.pointerInput
import com.dhruvaxtechnologies.xcosmo.ui.theme.X
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

private val BronzeHi = Color(0xFF8A4A2A)
private val BronzeMid = Color(0xFF6B2A1C)
private val BronzeLo = Color(0xFF2A0F08)
private val Engrave = Color(0xFF1A0804)
private val EngraveLight = Color(0x66FFB070)
private val SparkCyan = Color(0xFF7FE9FF)

private const val DEG = (PI / 180.0).toFloat()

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
        drawLine(SparkCyan.copy(alpha = (0.35f * alpha).coerceIn(0f, 1f)), prev, cur, strokeWidth = 7f)
        drawLine(Color.White.copy(alpha = (0.95f * alpha).coerceIn(0f, 1f)), prev, cur, strokeWidth = 2f)
        prev = cur
    }
}

/**
 * Full-screen gate played when the user taps "Enter XCosmo". Two armored bronze doors with
 * engraved ankhs and banding stay closed over the screen. Three concentric rings in the
 * centre turn in alternating directions, crackling with static sparks. Then the rings
 * retract and the doors part, revealing the XCosmo globe that is already running behind.
 * It consumes all touches while it runs.
 */
@Composable
fun GateOpening(onDone: () -> Unit) {
    val anim = remember { Animatable(0f) }
    val finish by rememberUpdatedState(onDone)
    val tr = rememberInfiniteTransition(label = "gatefx")
    val fl by tr.animateFloat(0f, 1f, infiniteRepeatable(tween(1000, easing = LinearEasing)), label = "fl")
    val rust = remember { val r = Random(5); List(320) { Triple(r.nextFloat(), r.nextFloat(), 0.10f + r.nextFloat() * 0.25f) } }
    val sparks = remember {
        val r = Random(23)
        List(40) { SparkSpec(0.12f + r.nextFloat() * 0.45f, r.nextFloat() * 6.2832f, 0.85f + r.nextFloat() * 0.3f) }
    }
    LaunchedEffect(Unit) {
        anim.animateTo(1f, tween(2800, easing = LinearEasing))
        finish()
    }
    val p = anim.value
    val charge = seg(p, 0f, 0.35f)
    val spin = seg(p, 0f, 0.7f)
    val spinEase = spin * spin
    val open = easeInOutCubic(seg(p, 0.35f, 0.75f))
    val mech = 1f - seg(p, 0.55f, 0.8f)
    val frame = (fl * 12f).toInt()

    Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { } }) {
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val c = Offset(w / 2f, h / 2f)
            val half = w / 2f
            val shift = open * half
            val crackle = Random(frame * 7 + 1)
            val R = min(half, h) * 0.3f

            fun engraveRing(cx: Float, cy: Float, r: Float, width: Float) {
                drawCircle(EngraveLight, radius = r, center = Offset(cx + 1.5f, cy + 1.5f), style = Stroke(width))
                drawCircle(Engrave, radius = r, center = Offset(cx, cy), style = Stroke(width))
            }
            fun engraveLine(a: Offset, b: Offset, width: Float) {
                drawLine(EngraveLight, Offset(a.x + 1.5f, a.y + 1.5f), Offset(b.x + 1.5f, b.y + 1.5f), strokeWidth = width)
                drawLine(Engrave, a, b, strokeWidth = width)
            }
            fun engravePoly(pts: List<Offset>, width: Float) {
                for (i in 0 until pts.size - 1) engraveLine(pts[i], pts[i + 1], width)
            }
            fun ankh(cx: Float, cy: Float, s: Float) {
                engraveRing(cx, cy - s * 0.45f, s * 0.2f, 4f)
                engraveLine(Offset(cx, cy - s * 0.25f), Offset(cx, cy + s * 0.6f), 4f)
                engraveLine(Offset(cx - s * 0.3f, cy + s * 0.1f), Offset(cx + s * 0.3f, cy + s * 0.1f), 4f)
            }

            // A heavy armored door: bronze plates, rivets, rust, engraved ankh and banding, and a moving sheen
            fun door(x: Float) {
                drawRect(
                    Brush.horizontalGradient(listOf(BronzeLo, BronzeHi, BronzeMid, BronzeLo), startX = x, endX = x + half),
                    topLeft = Offset(x, 0f), size = Size(half, h)
                )
                for (k in 1 until 6) {
                    val y = h * k / 6f
                    drawLine(Engrave, Offset(x, y), Offset(x + half, y), strokeWidth = 3f)
                    drawLine(EngraveLight, Offset(x, y + 2f), Offset(x + half, y + 2f), strokeWidth = 1f)
                }
                for ((nx, ny, a) in rust) {
                    drawCircle(Engrave.copy(alpha = a), radius = 2.5f, center = Offset(x + nx * half, ny * h))
                }
                for (k in 0 until 10) {
                    val y = h * (k + 0.5f) / 10f
                    for (rx in listOf(x + half * 0.04f, x + half * 0.96f)) {
                        drawCircle(Engrave, radius = 6.5f, center = Offset(rx, y))
                        drawCircle(EngraveLight, radius = 3f, center = Offset(rx - 1.5f, y - 1.5f))
                    }
                }
                // Engraved frame, ankhs and a zigzag band
                val inset = half * 0.1f
                engraveLine(Offset(x + inset, h * 0.05f), Offset(x + half - inset, h * 0.05f), 3f)
                engraveLine(Offset(x + inset, h * 0.95f), Offset(x + half - inset, h * 0.95f), 3f)
                ankh(x + half / 2f, h * 0.2f, half * 0.28f)
                ankh(x + half / 2f, h * 0.8f, half * 0.28f)
                val zig = mutableListOf<Offset>()
                for (i in 0..8) zig.add(Offset(x + inset + (half - 2f * inset) * i / 8f, h * 0.5f + if (i % 2 == 0) -10f else 10f))
                engravePoly(zig, 3f)

                // Sheen sweeping across the plate
                val sheenX = -0.2f * w + 1.4f * w * seg(p, 0f, 0.6f)
                drawRect(
                    Brush.horizontalGradient(listOf(Color.Transparent, Color(0x33FFD2B0), Color.Transparent), startX = sheenX - w * 0.15f, endX = sheenX + w * 0.15f),
                    topLeft = Offset(x, 0f), size = Size(half, h)
                )
            }
            door(-shift)
            door(half + shift)

            // Inner edges of the doors pick up the charge
            val edgeA = (0.25f + 0.75f * charge) * (1f - open)
            drawLine(SparkCyan.copy(alpha = edgeA), Offset(half - shift, 0f), Offset(half - shift, h), strokeWidth = 3f)
            drawLine(SparkCyan.copy(alpha = edgeA), Offset(half + shift, 0f), Offset(half + shift, h), strokeWidth = 3f)

            // Central mechanism: three rings turn in alternating directions, a fixed core remains.
            // Rings retract into the centre as the doors part.
            if (mech > 0.02f) {
                val scale = 0.4f + 0.6f * mech
                if (charge > 0f) drawCircle(SparkCyan.copy(alpha = 0.22f * charge * mech), radius = R * 1.3f, center = c)

                fun ring(r: Float, rot: Float, ticks: Int, band: Float) {
                    val rr = r * scale
                    withTransform({ rotate(rot, c) }) {
                        drawCircle(BronzeMid, radius = rr, center = c)
                        drawCircle(Engrave, radius = rr, center = c, style = Stroke(band * scale))
                        drawCircle(EngraveLight, radius = rr - band * 0.45f * scale, center = Offset(c.x + 1f, c.y + 1f), style = Stroke(1.5f))
                        for (i in 0 until ticks) {
                            val a = 2f * PI.toFloat() * i / ticks
                            val ca = cos(a)
                            val sa = sin(a)
                            drawLine(Engrave,
                                Offset(c.x + ca * (rr - band * 0.4f * scale), c.y + sa * (rr - band * 0.4f * scale)),
                                Offset(c.x + ca * (rr - band * 0.05f * scale), c.y + sa * (rr - band * 0.05f * scale)),
                                strokeWidth = 2.5f)
                        }
                    }
                }
                ring(R, rot = 540f * spinEase, ticks = 24, band = R * 0.14f)        // outer: clockwise
                ring(R * 0.74f, rot = -810f * spinEase, ticks = 16, band = R * 0.12f) // middle: anticlockwise
                ring(R * 0.5f, rot = 1080f * spinEase, ticks = 12, band = R * 0.1f)   // inner: clockwise, fastest

                // Core stays fixed, with a lightning glyph cut into it
                drawCircle(Engrave, radius = R * 0.22f * scale, center = c)
                drawCircle(BronzeHi, radius = R * 0.22f * scale, center = c, style = Stroke(3f))
                val g = R * 0.16f * scale
                engravePoly(
                    listOf(Offset(c.x + g * 0.3f, c.y - g), Offset(c.x - g * 0.35f, c.y - g * 0.1f),
                        Offset(c.x + g * 0.3f, c.y + g * 0.05f), Offset(c.x - g * 0.25f, c.y + g)),
                    3f
                )

                // Electric arcs leap between the rings while they turn
                val arcA = seg(p, 0.1f, 0.3f) * (1f - seg(p, 0.5f, 0.65f)) * mech
                if (arcA > 0.02f) {
                    repeat(3) {
                        val a1 = crackle.nextFloat() * 6.2832f
                        val a2 = a1 + (crackle.nextFloat() - 0.5f) * 1.2f
                        val p1 = Offset(c.x + cos(a1) * R * scale, c.y + sin(a1) * R * scale)
                        val p2 = Offset(c.x + cos(a2) * R * 0.5f * scale, c.y + sin(a2) * R * 0.5f * scale)
                        bolt(crackle, p1, p2, 8f, arcA)
                    }
                }

                // Static sparks flicking off the outer ring
                val sparkA = seg(p, 0.1f, 0.25f) * (1f - seg(p, 0.5f, 0.6f))
                if (sparkA > 0.02f) {
                    val sr = Random(frame * 13 + 5)
                    for (s in sparks) {
                        val age = p - s.birth
                        if (age < 0f || age > 0.18f) continue
                        val t = age / 0.18f
                        val spinAng = 540f * (seg(s.birth, 0f, 0.7f) * seg(s.birth, 0f, 0.7f)) * DEG
                        val ang = s.angle + spinAng + (sr.nextFloat() - 0.5f) * 0.2f
                        val r0 = R * scale
                        val r1 = r0 + R * 0.35f * t * s.speed
                        val pos = Offset(c.x + cos(ang) * r1, c.y + sin(ang) * r1)
                        val a = (1f - t) * sparkA
                        drawCircle(SparkCyan.copy(alpha = (0.35f * a).coerceIn(0f, 1f)), radius = 6f, center = pos)
                        drawCircle(Color.White.copy(alpha = a.coerceIn(0f, 1f)), radius = 1.6f, center = pos)
                    }
                }
            }

            // Doors have parted: the globe behind is what shows through the gap

            // Lightning inside the gap while the doors leave
            val gapA = seg(p, 0.4f, 0.6f) * (1f - seg(p, 0.7f, 0.85f))
            if (gapA > 0.02f) {
                repeat(2) {
                    val y = h * (0.2f + crackle.nextFloat() * 0.6f)
                    bolt(crackle, Offset(c.x - 8f, y), Offset(c.x + 8f, y + (crackle.nextFloat() - 0.5f) * 60f), 10f, gapA)
                }
            }
        }
    }
}

private data class SparkSpec(val birth: Float, val angle: Float, val speed: Float)
