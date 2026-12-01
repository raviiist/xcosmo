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
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dhruvaxtechnologies.xcosmo.R
import com.dhruvaxtechnologies.xcosmo.ui.theme.X
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

// Palette for the animated parts that sit over the texture
private val OxDark = Color(0xFF2A0A0E)
private val GoldDeep = Color(0xFF8A5C22)
private val GoldLip = Color(0xFFE0B66A)
private val Steel = Color(0xFF7D8A96)
private val SteelDark = Color(0xFF2E3740)
private val SteelHi = Color(0xFFD5DEE6)
private val OxBlood = Color(0xFF6A1F24)
private val Gem = Color(0xFFFFC857)
private val Lightning = Color(0xFFFFB347)
private val LightningCore = Color(0xFFFFF0C8)

private const val DEG = (PI / 180.0).toFloat()

// Where the rings' centre sits inside the texture, as fractions of its size (measured from the artwork)
private const val BAKED_CY = 0.478f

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
 * Full-screen gate played when the user taps "Enter XCosmo". The artwork forms the two doors,
 * with the ring mechanism drawn over its rings. The rings turn in alternating directions,
 * crackling with lightning and sparks. Then they retract, the doors part, and the XCosmo globe
 * that is already running behind shows through the gap. It consumes all touches while it runs.
 */
@Composable
fun GateOpening(onDone: () -> Unit) {
    val ctx = LocalContext.current
    val art = remember(ctx) {
        android.graphics.BitmapFactory.decodeResource(ctx.resources, R.drawable.gate_doors).asImageBitmap()
    }
    val anim = remember { Animatable(0f) }
    val finish by rememberUpdatedState(onDone)
    val tr = rememberInfiniteTransition(label = "gatefx")
    val fl by tr.animateFloat(0f, 1f, infiniteRepeatable(tween(1000, easing = LinearEasing)), label = "fl")
    val orbit by tr.animateFloat(0f, 360f, infiniteRepeatable(tween(3200, easing = LinearEasing)), label = "orb")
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
            val half = w / 2f
            val shift = open * half
            val crackle = Random(frame * 7 + 1)

            // Place the texture so its rings are centred on the screen and it covers the whole screen
            val iw = art.width.toFloat()
            val ih = art.height.toFloat()
            val s = max(w / iw, 1.07f * h / ih)
            val dw = iw * s
            val dh = ih * s
            val dx = w / 2f - 0.5f * dw
            val dy = h / 2f - BAKED_CY * dh
            val c = Offset(w / 2f, h / 2f)
            // Radius that covers the rings baked into the texture
            val ringR = 0.37f * dw

            // The two doors: the left and right halves of the artwork, each sliding away from the centre
            val halfW = (dw / 2f).roundToInt()
            val topY = dy.roundToInt()
            val heightPx = dh.roundToInt()
            drawImage(
                art,
                srcOffset = IntOffset(0, 0),
                srcSize = IntSize(art.width / 2, art.height),
                dstOffset = IntOffset((dx - shift).roundToInt(), topY),
                dstSize = IntSize(halfW, heightPx)
            )
            drawImage(
                art,
                srcOffset = IntOffset(art.width / 2, 0),
                srcSize = IntSize(art.width - art.width / 2, art.height),
                dstOffset = IntOffset((dx + dw / 2f + shift).roundToInt(), topY),
                dstSize = IntSize(halfW, heightPx)
            )

            // Metal sheen crossing the closed doors
            val sheenA = 1f - open
            if (sheenA > 0.01f) {
                val sheenX = -0.2f * w + 1.4f * w * seg(p, 0f, 0.6f)
                drawRect(
                    Brush.horizontalGradient(
                        listOf(Color.Transparent, Color(0x33FFD2B0).copy(alpha = 0.25f * sheenA), Color.Transparent),
                        startX = sheenX - w * 0.15f, endX = sheenX + w * 0.15f
                    )
                )
            }

            // Inner edges of the doors catch the charge
            val edgeA = (0.25f + 0.75f * charge) * (1f - open)
            drawLine(Lightning.copy(alpha = edgeA), Offset(half - shift, 0f), Offset(half - shift, h), strokeWidth = 3f)
            drawLine(Lightning.copy(alpha = edgeA), Offset(half + shift, 0f), Offset(half + shift, h), strokeWidth = 3f)

            // Ring mechanism drawn over the baked rings: they turn in alternating directions.
            // It retracts into the centre as the doors part.
            if (mech > 0.02f) {
                val scale = 0.4f + 0.6f * mech
                if (charge > 0f) {
                    drawCircle(
                        Brush.radialGradient(
                            listOf(Lightning.copy(alpha = 0.35f * charge * mech), Color.Transparent),
                            center = c, radius = ringR * 1.3f
                        ),
                        radius = ringR * 1.3f, center = c
                    )
                }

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
                ring(ringR, rot = 540f * spinEase, marks = 28, band = ringR * 0.16f, gems = true)                // outer: clockwise
                ring(ringR * 0.74f, rot = -810f * spinEase, marks = 20, band = ringR * 0.13f, gems = false)     // middle: anticlockwise
                ring(ringR * 0.5f, rot = 1080f * spinEase, marks = 14, band = ringR * 0.1f, gems = false)       // inner: clockwise, fastest

                // Core: a globe with an orbiting satellite, held still while the rings turn
                val cr = ringR * 0.26f * scale
                drawCircle(GoldDeep, radius = cr * 1.05f, center = c)
                drawCircle(OxDark, radius = cr, center = c)
                drawCircle(GoldLip.copy(alpha = 0.55f), radius = cr, center = c, style = Stroke(2f))
                val gr = cr * 0.62f
                drawCircle(
                    Brush.radialGradient(
                        listOf(Color(0xFF5BC0F0), Color(0xFF123A5E), Color(0xFF06141F)),
                        center = Offset(c.x - gr * 0.35f, c.y - gr * 0.35f), radius = gr * 1.8f
                    ),
                    radius = gr, center = c
                )
                drawOval(GoldLip.copy(alpha = 0.45f), topLeft = Offset(c.x - gr, c.y - gr * 0.3f), size = Size(gr * 2f, gr * 0.6f), style = Stroke(1.2f))
                drawOval(GoldLip.copy(alpha = 0.45f), topLeft = Offset(c.x - gr * 0.5f, c.y - gr), size = Size(gr, gr * 2f), style = Stroke(1.2f))
                val oa = gr * 1.7f
                val ob = gr * 0.55f
                val tiltDeg = -20f
                withTransform({ rotate(tiltDeg, c) }) {
                    drawOval(Gem.copy(alpha = 0.85f), topLeft = Offset(c.x - oa, c.y - ob), size = Size(oa * 2f, ob * 2f), style = Stroke(gr * 0.08f))
                }
                val th = orbit * DEG
                val ex = oa * cos(th)
                val ey = ob * sin(th)
                val tr2 = tiltDeg * DEG
                val sx = ex * cos(tr2) - ey * sin(tr2)
                val sy = ex * sin(tr2) + ey * cos(tr2)
                drawCircle(Lightning.copy(alpha = 0.4f), radius = gr * 0.26f, center = Offset(c.x + sx, c.y + sy))
                drawCircle(LightningCore, radius = gr * 0.13f, center = Offset(c.x + sx, c.y + sy))

                // Lightning leaping from the rings out toward the armour
                val arcA = seg(p, 0.1f, 0.3f) * (1f - seg(p, 0.5f, 0.65f)) * mech
                if (arcA > 0.02f) {
                    repeat(4) {
                        val a1 = crackle.nextFloat() * 6.2832f
                        val p1 = Offset(c.x + cos(a1) * ringR * scale, c.y + sin(a1) * ringR * scale)
                        val a2 = a1 + (crackle.nextFloat() - 0.5f) * 0.9f
                        val p2 = Offset(c.x + cos(a2) * ringR * 1.25f, c.y + sin(a2) * ringR * 1.25f)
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
                        val r0 = ringR * scale
                        val r1 = r0 + ringR * 0.35f * t * sp.speed
                        val pos = Offset(c.x + cos(ang) * r1, c.y + sin(ang) * r1)
                        val a = (1f - t) * sparkA
                        drawCircle(Lightning.copy(alpha = (0.35f * a).coerceIn(0f, 1f)), radius = 6f, center = pos)
                        drawCircle(LightningCore.copy(alpha = a.coerceIn(0f, 1f)), radius = 1.6f, center = pos)
                    }
                }
            }

            // The doors have parted: the globe behind shows through the gap.
            // A last flicker of lightning in the gap as the doors leave.
            val gapA = seg(p, 0.4f, 0.6f) * (1f - seg(p, 0.7f, 0.85f))
            if (gapA > 0.02f) {
                repeat(2) {
                    val y = h * (0.2f + crackle.nextFloat() * 0.6f)
                    bolt(crackle, Offset(c.x - 8f, y), Offset(c.x + 8f, y + (crackle.nextFloat() - 0.5f) * 60f), 10f, gapA)
                }
            }
        }

        // Engraved name on the lower door panel, fading as the doors part
        Text(
            text = "XCOSMO",
            style = TextStyle(
                fontSize = 28.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 8.sp,
                color = GoldLip,
                shadow = Shadow(color = OxDark, offset = Offset(2f, 2f), blurRadius = 6f)
            ),
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 120.dp).alpha(1f - open)
        )
    }
}
