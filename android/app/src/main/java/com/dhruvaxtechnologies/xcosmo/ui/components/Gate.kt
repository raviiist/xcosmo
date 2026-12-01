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

        // Sky and floor
        drawRect(Brush.verticalGradient(listOf(X.Void, Color(0xFF0B0632), Color(0xFF1C0A44)), startY = 0f, endY = horizon))
        drawRect(Color(0xFF05021A), topLeft = Offset(0f, horizon), size = Size(w, h - horizon))

        // Glow behind the portal
        drawRect(
            Brush.radialGradient(
                listOf(X.Cyan.copy(alpha = 0.28f * pulse), Color(0xFF7A3CFF).copy(alpha = 0.14f), Color.Transparent),
                center = vp, radius = w * 0.7f
            )
        )

        // Floor grid converging on the vanishing point
        for (i in -8..8) {
            val xb = w / 2f + i * w / 8f
            drawLine(X.Violet.copy(alpha = 0.22f), vp, Offset(xb, h), strokeWidth = 1.2f)
        }
        // Horizontal lines rushing toward the viewer
        for (k in 0 until 14) {
            val z = ((k + t) / 14f).let { it * it }
            val y = horizon + (h - horizon) * z
            drawLine(X.Violet.copy(alpha = (0.05f + 0.35f * z).coerceIn(0f, 1f)), Offset(0f, y), Offset(w, y), strokeWidth = 1.2f + z)
        }

        // Portal ring standing on the horizon, with rings expanding from it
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

        // Sweeping scanline
        val sy = t * h
        drawRect(Brush.verticalGradient(listOf(Color.Transparent, X.Cyan.copy(alpha = 0.08f), Color.Transparent), startY = sy - 40f, endY = sy + 40f))
    }
}

/**
 * Full-screen gate animation played when the user taps "Enter XCosmo".
 * Steel doors charge, slide apart onto a warp tunnel, flash, then call [onDone].
 * It consumes all touches while it runs.
 */
@Composable
fun GateOpening(onDone: () -> Unit) {
    val anim = remember { Animatable(0f) }
    val finish by rememberUpdatedState(onDone)
    val streaks = remember {
        val r = Random(11)
        List(90) { Triple(r.nextFloat() * 6.2832f, r.nextFloat(), 0.35f + r.nextFloat() * 0.65f) }
    }
    LaunchedEffect(Unit) {
        anim.animateTo(1f, tween(2300, easing = LinearEasing))
        finish()
    }
    val p = anim.value
    val charge = seg(p, 0f, 0.25f)
    val open = easeInOutCubic(seg(p, 0.22f, 0.62f))
    val tunnel = seg(p, 0.5f, 0.95f)
    val flash = seg(p, 0.86f, 1f)
    val textA = seg(p, 0.04f, 0.18f) * (1f - seg(p, 0.5f, 0.7f))

    Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { } }) {
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val c = Offset(w / 2f, h / 2f)
            val maxR = hypot(w / 2f, h / 2f)
            val half = w / 2f
            val shift = open * half

            // 1. Warp tunnel, revealed as the doors part
            drawRect(
                Brush.radialGradient(
                    listOf(FlashWhite.copy(alpha = 0.9f * tunnel), Color(0xFF7A3CFF).copy(alpha = 0.5f * tunnel), X.Void),
                    center = c, radius = maxR * 0.8f
                )
            )
            if (tunnel > 0f) {
                for ((ang, off, sp) in streaks) {
                    val dx = cos(ang)
                    val dy = sin(ang)
                    val r0 = maxR * (0.02f + off * 0.5f * tunnel)
                    val r1 = r0 + maxR * sp * tunnel * 0.9f
                    drawLine(Color.White.copy(alpha = ((0.2f + 0.8f * sp) * tunnel).coerceIn(0f, 1f)),
                        Offset(c.x + dx * r0, c.y + dy * r0), Offset(c.x + dx * r1, c.y + dy * r1),
                        strokeWidth = 1.5f + 2f * sp)
                }
            }

            // 2. Steel doors sliding apart
            fun door(x: Float) {
                drawRect(
                    Brush.horizontalGradient(listOf(Color(0xFF0B1230), Color(0xFF1C2A63), Color(0xFF0B1230)), startX = x, endX = x + half),
                    topLeft = Offset(x, 0f), size = Size(half, h)
                )
                var y = 0f
                while (y < h) {
                    drawLine(X.Cyan.copy(alpha = 0.07f), Offset(x, y), Offset(x + half, y), strokeWidth = 1f)
                    y += 28f
                }
            }
            door(-shift)
            door(half + shift)
            // Bright inner edges of the doors
            drawLine(X.Cyan.copy(alpha = 0.9f), Offset(half - shift, 0f), Offset(half - shift, h), strokeWidth = 3f)
            drawLine(X.Cyan.copy(alpha = 0.9f), Offset(half + shift, 0f), Offset(half + shift, h), strokeWidth = 3f)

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

            // 4. Charging rings, fading as the gate opens
            if (charge > 0f) {
                val fade = charge * (1f - open) * (1f - flash)
                drawCircle(X.Cyan.copy(alpha = (0.8f * fade).coerceIn(0f, 1f)), radius = w * 0.14f + w * 0.42f * charge, center = c, style = Stroke(width = 3f))
                drawCircle(X.Violet.copy(alpha = (0.6f * fade).coerceIn(0f, 1f)), radius = w * 0.10f + w * 0.30f * charge, center = c, style = Stroke(width = 2f))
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
        // Progress line near the bottom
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
