package com.dhruvaxtechnologies.xcosmo.ui.screens

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.GeomagneticField
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.VideocamOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dhruvaxtechnologies.xcosmo.Graph
import com.dhruvaxtechnologies.xcosmo.i18n.t
import com.dhruvaxtechnologies.xcosmo.orbit.Astro
import com.dhruvaxtechnologies.xcosmo.orbit.ObjectKind
import com.dhruvaxtechnologies.xcosmo.orbit.Observer
import com.dhruvaxtechnologies.xcosmo.ui.Nav
import com.dhruvaxtechnologies.xcosmo.ui.components.EmptyState
import com.dhruvaxtechnologies.xcosmo.ui.components.LockedCard
import com.dhruvaxtechnologies.xcosmo.ui.components.ScreenHeader
import com.dhruvaxtechnologies.xcosmo.ui.theme.Mono
import com.dhruvaxtechnologies.xcosmo.ui.theme.X
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tan

private data class SkyObj(val id: Int, val name: String, val az: Double, val el: Double, val color: Color, val sunlit: Boolean, val big: Boolean)

/** Device orientation from the rotation-vector sensor (world = East, North, Up). */
private class Orientation(ctx: Context) : SensorEventListener {
    private val sm = ctx.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val sensor = sm.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
    val available = sensor != null
    val r = FloatArray(9)
    private val smooth = FloatArray(5)
    private var init = false
    var tick by mutableStateOf(0L)
    fun start() { sensor?.let { sm.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME) } }
    fun stop() { sm.unregisterListener(this) }
    override fun onSensorChanged(e: SensorEvent) {
        val n = minOf(e.values.size, 5)
        for (i in 0 until n) smooth[i] = if (!init) e.values[i] else smooth[i] * 0.8f + e.values[i] * 0.2f
        init = true
        SensorManager.getRotationMatrixFromVector(r, smooth.copyOf(n))
        tick = System.nanoTime()
    }
    override fun onAccuracyChanged(s: Sensor?, a: Int) {}
}

/** Point the phone at the sky: satellites, stations and the selected object are drawn where they are. */
@Composable
fun SkyViewScreen(nav: Nav, focusId: Int?) {
    val ctx = LocalContext.current
    val place by Graph.prefs.place.collectAsStateWithLifecycle()
    val pins by Graph.prefs.pins.collectAsStateWithLifecycle()
    val unlocked by Graph.billing.unlocked.collectAsStateWithLifecycle()
    val full = unlocked || Graph.billing.trialActive
    var camOn by remember { mutableStateOf(false) }
    var objs by remember { mutableStateOf<List<SkyObj>>(emptyList()) }
    val orient = remember { Orientation(ctx) }
    val camPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { camOn = it }
    DisposableEffect(Unit) { orient.start(); onDispose { orient.stop() } }

    val pl = place
    LaunchedEffect(pl, pins, focusId) {
        if (pl == null) return@LaunchedEffect
        val obs = Observer(pl.lat, pl.lon, pl.altM / 1000)
        while (true) {
            objs = withContext(Dispatchers.Default) {
                val jd = Astro.jdFromMillis(System.currentTimeMillis())
                val r = DoubleArray(3); val v = DoubleArray(3); val ecef = DoubleArray(3)
                val out = ArrayList<SkyObj>()
                for (e in Graph.catalog.all()) {
                    val important = e.id == focusId || e.id in pins || e.kind == ObjectKind.STATION || "visual" in e.groups
                    if (!important && e.kind == ObjectKind.DEBRIS) continue
                    val s = runCatching { e.sgp4() }.getOrNull() ?: continue
                    if (!s.propagateJd(jd, r, v)) continue
                    Astro.temeToEcef(r, jd, ecef)
                    val la = Astro.lookAngles(obs, ecef)
                    if (la[1] < -2) continue
                    out += SkyObj(e.id, e.name, la[0], la[1], if (e.id == focusId) X.Yellow else X.forKind(e.kind, e.cls),
                        Astro.isSunlit(r, jd), important)
                }
                out
            }
            delay(1500)
        }
    }

    Box(Modifier.fillMaxSize().background(X.Void)) {
        if (camOn) CameraBackground()
        if (pl == null) {
            Column { ScreenHeader(t("sky_view"), null, onBack = { nav.pop() }); EmptyState(t("no_location"), t("no_location_text")) }
            return@Box
        }
        if (!full) {
            Column { ScreenHeader(t("sky_view"), null, onBack = { nav.pop() }); LockedCard(t("lock_skyview"), { nav.push(com.dhruvaxtechnologies.xcosmo.ui.Route.Unlock) }, Modifier.padding(14.dp)) }
            return@Box
        }
        val decl = remember(pl) { GeomagneticField(pl.lat.toFloat(), pl.lon.toFloat(), pl.altM.toFloat(), System.currentTimeMillis()).declination.toDouble() }
        val tm = rememberTextMeasurer()
        val labelStyle = TextStyle(color = X.Text, fontSize = 11.sp, fontFamily = Mono)
        val dimStyle = TextStyle(color = X.CyanDim, fontSize = 13.sp, fontFamily = Mono)
        @Suppress("UNUSED_VARIABLE") val tick = orient.tick
        val R = orient.r
        // camera axes in world (E, N, U): forward = -Z device, up = +Y device, right = +X device
        val fwd = doubleArrayOf(-R[2].toDouble(), -R[5].toDouble(), -R[8].toDouble())
        val up = doubleArrayOf(R[1].toDouble(), R[4].toDouble(), R[7].toDouble())
        val right = doubleArrayOf(R[0].toDouble(), R[3].toDouble(), R[6].toDouble())
        val headingMag = Math.toDegrees(atan2(fwd[0], fwd[1]))
        val heading = ((headingMag + decl) % 360 + 360) % 360
        val pitch = Math.toDegrees(asin(fwd[2].coerceIn(-1.0, 1.0)))

        Canvas(Modifier.fillMaxSize()) {
            val vfov = 62.0 * PI / 180
            val f = (size.height / 2) / tan(vfov / 2)
            fun project(azTrue: Double, el: Double): Offset? {
                val az = Math.toRadians(azTrue - decl); val e = Math.toRadians(el)
                val o = doubleArrayOf(cos(e) * sin(az), cos(e) * cos(az), sin(e))
                val z = o[0] * fwd[0] + o[1] * fwd[1] + o[2] * fwd[2]
                if (z <= 0.05) return null
                val x = (o[0] * right[0] + o[1] * right[1] + o[2] * right[2]) / z
                val y = (o[0] * up[0] + o[1] * up[1] + o[2] * up[2]) / z
                return Offset((size.width / 2 + x * f).toFloat(), (size.height / 2 - y * f).toFloat())
            }
            if (!camOn) drawRect(Brush.verticalGradient(listOf(Color(0xFF070B2A), X.Void)))
            // altitude rings & horizon
            for (el in listOf(0, 30, 60)) {
                var prev: Offset? = null
                for (az in 0..360 step 5) {
                    val p = project(az.toDouble(), el.toDouble())
                    if (p != null && prev != null) drawLine(if (el == 0) X.Cyan.copy(alpha = 0.7f) else X.Line, prev, p, if (el == 0) 3f else 1.2f)
                    prev = p
                }
            }
            for ((lab, az) in listOf("N" to 0.0, "NE" to 45.0, "E" to 90.0, "SE" to 135.0, "S" to 180.0, "SW" to 225.0, "W" to 270.0, "NW" to 315.0)) {
                project(az, 2.0)?.let { p -> drawText(tm.measure(lab, dimStyle), topLeft = Offset(p.x - 8f, p.y - 26f)) }
            }
            project(0.0, 90.0)?.let { drawCircle(X.Cyan, 4f, it) }
            // objects
            for (o in objs) {
                val p = project(o.az, o.el) ?: continue
                if (p.x < -50 || p.y < -50 || p.x > size.width + 50 || p.y > size.height + 50) continue
                val rad = if (o.id == focusId) 14f else if (o.big) 8f else 4f
                drawCircle(o.color.copy(alpha = if (o.sunlit) 1f else 0.45f), rad, p)
                if (o.big || o.id == focusId) {
                    drawCircle(o.color.copy(alpha = 0.35f), rad * 2.2f, p, style = Stroke(2f))
                    drawText(tm.measure(o.name.take(22), labelStyle.copy(color = o.color)), topLeft = Offset(p.x + rad + 6, p.y - 8))
                }
            }
            // reticle
            val c = Offset(size.width / 2, size.height / 2)
            drawCircle(X.Cyan.copy(alpha = 0.6f), 26f, c, style = Stroke(1.5f))
            drawLine(X.Cyan, Offset(c.x - 40, c.y), Offset(c.x - 30, c.y), 2f); drawLine(X.Cyan, Offset(c.x + 30, c.y), Offset(c.x + 40, c.y), 2f)
            drawLine(X.Cyan, Offset(c.x, c.y - 40), Offset(c.x, c.y - 30), 2f); drawLine(X.Cyan, Offset(c.x, c.y + 30), Offset(c.x, c.y + 40), 2f)
        }
        Column(Modifier.fillMaxWidth()) {
            ScreenHeader(t("sky_view"), t("pointing", Astro.compass(heading), heading.toInt().toString(), pitch.toInt().toString()), onBack = { nav.pop() }) {
                IconButton(onClick = {
                    if (camOn) camOn = false
                    else if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) camOn = true
                    else camPerm.launch(Manifest.permission.CAMERA)
                }) { Icon(if (camOn) Icons.Filled.VideocamOff else Icons.Filled.Videocam, t("camera"), tint = X.Cyan) }
            }
            if (!orient.available) Text(t("no_compass"), color = X.Rose, modifier = Modifier.padding(14.dp))
        }
        Column(Modifier.align(Alignment.BottomCenter).padding(14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            val focus = objs.firstOrNull { it.id == focusId }
            if (focusId != null) {
                Text(when {
                    focus == null || focus.el < 0 -> t("focus_below")
                    else -> (Graph.catalog.get(focusId)?.name ?: "") + "  → az ${focus.az.toInt()}° (${Astro.compass(focus.az)}) · el ${focus.el.toInt()}°"
                }, style = MaterialTheme.typography.bodyMedium, color = X.Yellow)
            }
            Text(t("sky_view_hint", objs.count { it.el > 0 }.toString()), style = MaterialTheme.typography.bodySmall, color = X.TextDim)
            Row { Spacer(Modifier.width(1.dp)) }
        }
    }
}

@Composable
private fun CameraBackground() {
    val lifecycle = LocalLifecycleOwner.current
    AndroidView(factory = { c ->
        val pv = PreviewView(c).apply { scaleType = PreviewView.ScaleType.FILL_CENTER }
        val fut = ProcessCameraProvider.getInstance(c)
        fut.addListener({
            runCatching {
                val provider = fut.get()
                val preview = Preview.Builder().build().also { it.setSurfaceProvider(pv.surfaceProvider) }
                provider.unbindAll()
                provider.bindToLifecycle(lifecycle, CameraSelector.DEFAULT_BACK_CAMERA, preview)
            }
        }, ContextCompat.getMainExecutor(c))
        pv
    }, modifier = Modifier.fillMaxSize(), onRelease = { v ->
        runCatching { ProcessCameraProvider.getInstance(v.context).get().unbindAll() }
    })
}

