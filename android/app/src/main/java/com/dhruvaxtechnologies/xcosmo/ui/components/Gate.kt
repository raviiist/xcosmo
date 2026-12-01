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
import androidx.compose.ui.graphics.Path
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

// Palette: oxblood armour, gold embossing, steel rings, orange-gold lightning
private val OxBlood = Color(0xFF6A1F24)
private val OxDark = Color(0xFF2A0A0E)
private val OxHi = Color(0xFF8C3A36)
private val GoldDeep = Color(0xFF8A5C22)
private val GoldLip = Color(0xFFE0B66A)
private val Steel = Color(0xFF7D8A96)
private val SteelDark = Color(0xFF2E3740)
private val SteelHi = Color(0xFFD5DEE6)
private val Gem = Color(0xFFFFC857)
private val Lightning = Color(0xFFFFB347)
private val LightningCore = Color(0xFFFFF0C8)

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

/** Embossed gold line: a dark shadow, a bronze body and a bright lip. */
private fun DrawScope.emboss(a: Offset, b: Offset, width: Float) {
    drawLine(OxDark, Offset(a.x + 1.5f, a.y + 1.5f), Offset(b.x + 1.5f, b.y + 1.5f), width)
    drawLine(GoldDeep, a, b, width)
    drawLine(GoldLip.copy(alpha = 0.7f), Offset(a.x - 0.8f, a.y - 0.8f), Offset(b.x - 0.8f, b.y - 0.8f), width * 0.35f)
}

/** Embossed gold ring, same shading as [emboss]. */
private fun DrawScope.embossCircle(c: Offset, r: Float, width: Float) {
    drawCircle(OxDark, radius = r, center = Offset(c.x + 1.5f, c.y + 1.5f), style = Stroke(width))
    drawCircle(GoldDeep, radius = r, center = c, style = Stroke(width))
    drawCircle(GoldLip.copy(alpha = 0.7f), radius = r, center = Offset(c.x - 0.8f, c.y - 0.8f), style = Stroke(width * 0.35f))
}

private fun DrawScope.ankh(cx: Float, cy: Float, s: Float) {
    embossCircle(Offset(cx, cy - s * 0.45f), s * 0.22f, s * 0.13f)
    emboss(Offset(cx, cy - s * 0.22f), Offset(cx, cy + s * 0.6f), s * 0.13f)
    emboss(Offset(cx - s * 0.32f, cy + s * 0.12f), Offset(cx + s * 0.32f, cy + s * 0.12f), s * 0.13f)
}

/** Winged sun disc used on the top and bottom rails. */
private fun DrawScope.wingDisc(cx: Float, cy: Float, s: Float) {
    drawOval(GoldDeep, topLeft = Offset(cx - s * 2.0f, cy - s * 0.55f), size = Size(s * 1.6f, s * 1.1f), style = Stroke(s * 0.12f))
    drawOval(GoldDeep, topLeft = Offset(cx + s * 0.4f, cy - s * 0.55f), size = Size(s * 1.6f, s * 1.1f), style = Stroke(s * 0.12f))
    embossCircle(Offset(cx, cy), s * 0.4f, s * 0.14f)
    drawCircle(Gem.copy(alpha = 0.6f), radius = s * 0.22f, center = Offset(cx, cy))
}

/** Small hieroglyph-like mark, drawn embossed inside a column. */
private fun DrawScope.glyph(cx: Float, cy: Float, g: Float, kind: Int) {
    when (kind) {
        0 -> { emboss(Offset(cx, cy - g), Offset(cx, cy + g), 3f); emboss(Offset(cx - g * 0.6f, cy + g * 0.5f), Offset(cx + g * 0.6f, cy + g * 0.5f), 3f) }
        1 -> { embossCircle(Offset(cx, cy - g * 0.3f), g * 0.35f, 2.5f); emboss(Offset(cx, cy + g * 0.1f), Offset(cx, cy + g), 3f) }
        2 -> { emboss(Offset(cx - g, cy - g * 0.2f), Offset(cx + g, cy - g * 0.2f), 3f); emboss(Offset(cx - g * 0.5f, cy + g * 0.6f), Offset(cx + g * 0.5f, cy + g * 0.6f), 3f) }
        else -> { emboss(Offset(cx - g * 0.7f, cy - g), Offset(cx - g * 0.7f, cy + g), 3f); emboss(Offset(cx + g * 0.7f, cy - g), Offset(cx + g * 0.7f, cy + g), 3f) }
    }
}

private fun octagon(l: Float, t: Float, r: Float, b: Float, cut: Float): Path = Path().apply {
    moveTo(l + cut, t); lineTo(r - cut, t); lineTo(r, t + cut); lineTo(r, b - cut)
    lineTo(r - cut, b); lineTo(l + cut, b); lineTo(l, b - cut); lineTo(l, t + cut); close()
}

/** Jagged electric arc from [a] to [b]: a gold glow with a pale core. */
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
        drawLine(Lightning.copy(alpha = (0.35f * alpha).coerceIn(0f, 1f)), prev, cur, strokeWidth = 8f)
        drawLine(LightningCore.copy(alpha = (0.95f * alpha).coerceIn(0f, 1f)), prev, cur, strokeWidth = 2f)
        prev = cur
    }
}

private data class SparkSpec(val birth: Float, val angle: Float, val speed: Float)

/**
 * Full-screen gate played when the user taps "Enter XCosmo". Oxblood armoured doors, with
 * gold-embossed ankhs, hieroglyph columns and winged sun discs, stay closed over the screen.
 * A steel ring mechanism in the centre turns in alternating directions, its gems and
 * scarab catching the light and crackling with lightning. Then the rings retract and the
 * doors part, revealing the XCosmo globe that is already running behind.
 * It consumes all touches while it runs.
 */
@Composable
fun GateOpening(onDone: () -> Unit) {
    val anim = remember { Animatable(0f) }
    val finish by rememberUpdatedState(onDone)
    val tr = rememberInfiniteTransition(label = "gatefx")
    val fl by tr.animateFloat(0f, 1f, infiniteRepeatable(tween(1000, easing = LinearEasing)), label = "fl")
    val glyphs = remember { val r = Random(9); List(64) { r.nextInt(4) } }
    val rust = remember { val r = Random(5); List(260) { Triple(r.nextFloat(), r.nextFloat(), 0.10f + r.nextFloat() * 0.25f) } }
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
            val R = min(half * 0.82f, h * 0.3f)

            // One oxblood door: armour plates, glyph columns, octagonal panels, winged discs and rivets
            fun door(x: Float) {
                drawRect(
                    Brush.horizontalGradient(listOf(OxDark, OxBlood, OxHi, OxBlood, OxDark), startX = x, endX = x + half),
                    topLeft = Offset(x, 0f), size = Size(half, h)
                )
                for ((nx, ny, a) in rust) {
                    drawCircle(OxDark.copy(alpha = a * 0.6f), radius = 2f, center = Offset(x + nx * half, ny * h))
                }
                // Raised glyph columns on both outer edges
                for (col in 0..1) {
                    val cx = if (col == 0) x + half * 0.11f else x + half * 0.89f
                    drawRect(OxDark.copy(alpha = 0.55f), topLeft = Offset(cx - half * 0.06f, 0f), size = Size(half * 0.12f, h))
                    for (row in 0 until 22) {
                        val yc = h * (0.04f + (row + 0.5f) / 22f * 0.92f)
                        glyph(cx, yc, half * 0.035f, glyphs[(row * 2 + col) % glyphs.size])
                    }
                }
                // Winged sun discs on the top and bottom rails
                wingDisc(x + half / 2f, h * 0.06f, half * 0.1f)
                wingDisc(x + half / 2f, h * 0.94f, half * 0.1f)
                // Octagonal panels with an ankh in each
                for ((top, bottom) in listOf(0.12f to 0.4f, 0.6f to 0.88f)) {
                    val l = x + half * 0.2f
                    val r = x + half * 0.8f
                    val t = h * top
                    val b = h * bottom
                    val oct = octagon(l, t, r, b, half * 0.1f)
                    drawPath(oct, OxDark.copy(alpha = 0.65f))
                    drawPath(oct, GoldDeep, style = Stroke(4f))
                    ankh(x + half / 2f, (t + b) / 2f, half * 0.26f)
                }
                // Rivets at the panel corners
                for (ry in listOf(0.12f, 0.4f, 0.6f, 0.88f)) for (rx in listOf(0.2f, 0.8f)) {
                    val rc = Offset(x + half * rx, h * ry)
                    drawCircle(OxDark, radius = 6f, center = rc)
                    drawCircle(GoldLip.copy(alpha = 0.6f), radius = 2.5f, center = Offset(rc.x - 1.5f, rc.y - 1.5f))
                }
                // Sheen sweeping over the armour
                val sheenX = -0.2f * w + 1.4f * w * seg(p, 0f, 0.6f)
                drawRect(
                    Brush.horizontalGradient(listOf(Color.Transparent, Color(0x33FFD2B0), Color.Transparent), startX = sheenX - w * 0.15f, endX = sheenX + w * 0.15f),
                    topLeft = Offset(x, 0f), size = Size(half, h)
                )
            }
            door(-shift)
            door(half + shift)

            // Inner edges of the doors catch the charge
            val edgeA = (0.25f + 0.75f * charge) * (1f - open)
            drawLine(Lightning.copy(alpha = edgeA), Offset(half - shift, 0f), Offset(half - shift, h), strokeWidth = 3f)
            drawLine(Lightning.copy(alpha = edgeA), Offset(half + shift, 0f), Offset(half + shift, h), strokeWidth = 3f)

            // Central mechanism: rings turn in alternating directions, a scarab sits at the core.
            // It retracts into the centre as the doors part.
            if (mech > 0.02f) {
                val scale = 0.4f + 0.6f * mech
                drawCircle(
                    Brush.radialGradient(
                        listOf(Lightning.copy(alpha = 0.35f * charge * mech), Color(0xFF1A0608).copy(alpha = 0.85f * mech), Color.Transparent),
                        center = c, radius = R * 1.3f
                    ),
                    radius = R * 1.3f, center = c
                )

                fun ring(r: Float, rot: Float, marks: Int, band: Float, gems: Boolean) {
                    val rr = r * scale
                    withTransform({ rotate(rot, c) }) {
                        drawCircle(SteelDark, radius = rr, center = c)
                        drawCircle(Steel, radius = rr - band * 0.15f * scale, center = c, style = Stroke(band * 0.7f * scale))
                        drawCircle(SteelHi.copy(alpha = 0.7f), radius = rr - band * 0.55f * scale, center = c, style = Stroke(1.5f))
                        drawCircle(OxDark, radius = rr, center = c, style = Stroke(2f))
                        for (i in 0 until marks) {
                            val a = 2f * PI.toFloat() * i / marks
                            val ca = cos(a)
                            val sa = sin(a)
                            val len = if (i % 2 == 0) 1f else 0.6f
                            val inner = rr - band * (0.4f + 0.3f * (1f - len)) * scale
                            val outer = rr - band * 0.1f * scale
                            drawLine(OxDark, Offset(c.x + ca * inner, c.y + sa * inner), Offset(c.x + ca * outer, c.y + sa * outer), strokeWidth = 3f)
                        }
                        if (gems) for (k in 0 until 4) {
                            val a = k * PI.toFloat() / 2f
                            val ca = cos(a)
                            val sa = sin(a)
                            val tipR = rr + band * 0.7f
                            val baseR = rr - band * 0.2f
                            val tang = band * 0.45f
                            val gem = Path().apply {
                                moveTo(c.x + ca * tipR, c.y + sa * tipR)
                                lineTo(c.x + ca * baseR - sa * tang, c.y + sa * baseR + ca * tang)
                                lineTo(c.x + ca * baseR + sa * tang, c.y + sa * baseR - ca * tang)
                                close()
                            }
                            drawPath(gem, Gem)
                            drawPath(gem, GoldDeep, style = Stroke(2f))
                        }
                    }
                }
                ring(R, rot = 540f * spinEase, marks = 28, band = R * 0.16f, gems = true)                // outer: clockwise
                ring(R * 0.74f, rot = -810f * spinEase, marks = 20, band = R * 0.13f, gems = false)     // middle: anticlockwise
                ring(R * 0.5f, rot = 1080f * spinEase, marks = 14, band = R * 0.1f, gems = false)       // inner: clockwise, fastest

                // Scarab at the core, fixed while the rings turn
                val s = R * 0.2f * scale
                for (k in 0 until 12) {
                    val a = k * 30f * DEG
                    emboss(Offset(c.x + cos(a) * s * 1.25f, c.y + sin(a) * s * 1.25f), Offset(c.x + cos(a) * s * 1.6f, c.y + sin(a) * s * 1.6f), 3f)
                }
                drawCircle(GoldDeep, radius = s * 1.05f, center = c)
                drawCircle(OxDark, radius = s * 0.95f, center = c)
                drawCircle(GoldLip.copy(alpha = 0.6f), radius = s * 0.95f, center = c, style = Stroke(2f))
                drawOval(Gem, topLeft = Offset(c.x - s * 0.35f, c.y - s * 0.45f), size = Size(s * 0.7f, s * 0.9f))
                drawOval(GoldLip, topLeft = Offset(c.x - s * 0.95f, c.y - s * 0.3f), size = Size(s * 0.55f, s * 0.6f), style = Stroke(3f))
                drawOval(GoldLip, topLeft = Offset(c.x + s * 0.4f, c.y - s * 0.3f), size = Size(s * 0.55f, s * 0.6f), style = Stroke(3f))
                drawCircle(OxDark, radius = s * 0.12f, center = Offset(c.x, c.y - s * 0.5f))

                // Lightning leaping from the rings out toward the armour
                val arcA = seg(p, 0.1f, 0.3f) * (1f - seg(p, 0.5f, 0.65f)) * mech
                if (arcA > 0.02f) {
                    repeat(4) {
                        val a1 = crackle.nextFloat() * 6.2832f
                        val p1 = Offset(c.x + cos(a1) * R * scale, c.y + sin(a1) * R * scale)
                        val p2 = Offset(c.x + cos(a1 + (crackle.nextFloat() - 0.5f) * 0.9f) * R * 1.25f, c.y + sin(a1 + (crackle.nextFloat() - 0.5f) * 0.9f) * R * 1.25f)
                        bolt(crackle, p1, p2, 10f, arcA)
                    }
                }

                // Static sparks flicking off the outer ring
                val sparkA = seg(p, 0.1f, 0.25f) * (1f - seg(p, 0.5f, 0.6f))
                if (sparkA > 0.02f) {
                    val sr = Random(frame * 13 + 5)
                    for (sp in sparks) {
                        val age = p - sp.birth
                        if (age < 0f || age > 0.18f) continue
                        val t = age / 0.18f
                        val spinAng = 540f * (seg(sp.birth, 0f, 0.7f) * seg(sp.birth, 0f, 0.7f)) * DEG
                        val ang = sp.angle + spinAng + (sr.nextFloat() - 0.5f) * 0.2f
                        val r0 = R * scale
                        val r1 = r0 + R * 0.35f * t * sp.speed
                        val pos = Offset(c.x + cos(ang) * r1, c.y + sin(ang) * r1)
                        val a = (1f - t) * sparkA
                        drawCircle(Lightning.copy(alpha = (0.35f * a).coerceIn(0f, 1f)), radius = 6f, center = pos)
                        drawCircle(LightningCore.copy(alpha = a.coerceIn(0f, 1f)), radius = 1.6f, center = pos)
                    }
                }
            }

            // Doors have parted: the globe behind shows through the gap.
            // A last flicker of lightning in the gap as the doors leave.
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
