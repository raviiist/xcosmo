package com.dhruvaxtechnologies.xcosmo.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.dhruvaxtechnologies.xcosmo.BuildConfig
import com.dhruvaxtechnologies.xcosmo.ui.theme.X

/** The developer's signature — revealed only by tapping the version line 7 times in Settings. */
object Signature {
    const val NAME = "Ravi Kumar"
    const val ROLE = "Designed & developed by"
    const val COMPANY = "DhruvaX Technologies"
    const val PLACE = "Bengaluru, India"
    const val TAPS = 7
}

@Composable
fun SignatureDialog(onDismiss: () -> Unit) {
    val draw = remember { Animatable(0f) }
    LaunchedEffect(Unit) { draw.animateTo(1f, tween(1800, easing = LinearEasing)) }
    val shimmer by rememberInfiniteTransition(label = "sig").animateFloat(0f, 1f,
        infiniteRepeatable(tween(2600, easing = LinearEasing), RepeatMode.Restart), label = "sh")
    Dialog(onDismissRequest = onDismiss) {
        Box(
            Modifier.fillMaxWidth()
                .background(Brush.verticalGradient(listOf(X.Panel, X.Void)), RoundedCornerShape(18.dp))
                .border(1.dp, Brush.linearGradient(listOf(X.Cyan, X.Violet, X.Rose)), RoundedCornerShape(18.dp))
                .padding(24.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                GlyphRing(56.dp, speedMs = 9000)
                Spacer(Modifier.height(14.dp))
                Text(Signature.ROLE.uppercase(), style = MaterialTheme.typography.labelSmall, color = X.TextDim, letterSpacing = 3.sp)
                Spacer(Modifier.height(6.dp))
                // the name with a moving light across it
                Text(
                    Signature.NAME,
                    style = MaterialTheme.typography.headlineMedium.copy(
                        fontStyle = FontStyle.Italic, fontWeight = FontWeight.SemiBold,
                        brush = Brush.linearGradient(
                            listOf(X.Cyan, X.Text, X.Violet, X.Text, X.Cyan),
                            start = Offset(-400f + 800f * shimmer, 0f), end = Offset(400f + 800f * shimmer, 120f),
                        ),
                    ),
                    textAlign = TextAlign.Center,
                )
                // hand-drawn flourish under the name, drawn stroke by stroke
                Canvas(Modifier.width(220.dp).height(34.dp)) {
                    val w = size.width; val h = size.height
                    val path = Path().apply {
                        moveTo(w * 0.02f, h * 0.55f)
                        cubicTo(w * 0.20f, h * 0.05f, w * 0.30f, h * 0.95f, w * 0.48f, h * 0.45f)
                        cubicTo(w * 0.60f, h * 0.10f, w * 0.70f, h * 0.85f, w * 0.86f, h * 0.40f)
                        quadraticTo(w * 0.93f, h * 0.20f, w * 0.98f, h * 0.30f)
                    }
                    val pm = PathMeasure().apply { setPath(path, false) }
                    val part = Path()
                    pm.getSegment(0f, pm.length * draw.value, part, true)
                    drawPath(part, Brush.horizontalGradient(listOf(X.Cyan, X.Violet, X.Rose)), style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round))
                }
                Spacer(Modifier.height(10.dp))
                Text(Signature.COMPANY, style = MaterialTheme.typography.titleSmall, color = X.Text)
                Text(Signature.PLACE, style = MaterialTheme.typography.bodySmall, color = X.TextDim)
                Spacer(Modifier.height(14.dp))
                Text("XCosmo ${BuildConfig.VERSION_NAME} · ✦ made with curiosity for the sky ✦",
                    style = MaterialTheme.typography.labelSmall, color = X.TextFaint, textAlign = TextAlign.Center)
            }
        }
    }
}
