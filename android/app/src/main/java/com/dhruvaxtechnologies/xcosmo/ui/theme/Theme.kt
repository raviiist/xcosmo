package com.dhruvaxtechnologies.xcosmo.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.dhruvaxtechnologies.xcosmo.R
import com.dhruvaxtechnologies.xcosmo.orbit.ObjectKind
import com.dhruvaxtechnologies.xcosmo.orbit.OrbitClass

/** The "made by someone else out there" palette: void black, plasma cyan, nebula violet, solar amber. */
object X {
    val Void = Color(0xFF01020A)
    val Deep = Color(0xFF050A1E)
    val Panel = Color(0xFF0A1230)
    val PanelHi = Color(0xFF111B44)
    val Line = Color(0x333DF5FF)
    val Cyan = Color(0xFF3DF5FF)
    val CyanDim = Color(0xFF1C8FA0)
    val Violet = Color(0xFFC77DFF)
    val Indigo = Color(0xFF7A6BFF)
    val Amber = Color(0xFFFFC14D)
    val Lime = Color(0xFF7CFF9B)
    val Rose = Color(0xFFFF5A7A)
    val Orange = Color(0xFFFF9A3D)
    val Yellow = Color(0xFFFFF35C)
    val Text = Color(0xFFE6F6FF)
    val TextDim = Color(0xFF8FA7C7)
    val TextFaint = Color(0xFF5A6E8E)

    fun forClass(c: OrbitClass): Color = when (c) {
        OrbitClass.LEO -> Cyan; OrbitClass.MEO -> Amber; OrbitClass.GEO -> Violet; OrbitClass.HEO -> Lime
    }
    fun forKind(k: ObjectKind, c: OrbitClass): Color = when (k) {
        ObjectKind.DEBRIS -> Rose; ObjectKind.ROCKET_BODY -> Orange; ObjectKind.STATION -> Color.White; else -> forClass(c)
    }
}

@OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)
val Orbitron = FontFamily(
    Font(R.font.orbitron, FontWeight.Medium, variationSettings = FontVariation.Settings(FontVariation.weight(500))),
    Font(R.font.orbitron, FontWeight.Bold, variationSettings = FontVariation.Settings(FontVariation.weight(700))),
    Font(R.font.orbitron, FontWeight.Black, variationSettings = FontVariation.Settings(FontVariation.weight(900))),
)
val Rajdhani = FontFamily(
    Font(R.font.rajdhani_medium, FontWeight.Normal),
    Font(R.font.rajdhani_medium, FontWeight.Medium),
    Font(R.font.rajdhani_semibold, FontWeight.SemiBold),
    Font(R.font.rajdhani_semibold, FontWeight.Bold),
)
val Mono = FontFamily(Font(R.font.sharetech_mono, FontWeight.Normal))

/** Latin display fonts only cover Latin (+Devanagari for Rajdhani); other scripts use the system font. */
fun bodyFamily(lang: String): FontFamily = when (lang) {
    "ar", "zh", "ja", "ru" -> FontFamily.Default
    else -> Rajdhani
}
fun displayFamily(lang: String): FontFamily = when (lang) {
    "en", "es", "fr", "de", "pt", "" -> Orbitron
    else -> FontFamily.Default
}

@Composable
fun XTheme(lang: String, content: @Composable () -> Unit) {
    val body = bodyFamily(lang)
    val disp = displayFamily(lang)
    val typo = Typography(
        displaySmall = TextStyle(fontFamily = disp, fontWeight = FontWeight.Bold, fontSize = 30.sp, letterSpacing = 2.sp),
        headlineSmall = TextStyle(fontFamily = disp, fontWeight = FontWeight.Bold, fontSize = 20.sp, letterSpacing = 1.5.sp),
        titleLarge = TextStyle(fontFamily = disp, fontWeight = FontWeight.Medium, fontSize = 17.sp, letterSpacing = 1.2.sp),
        titleMedium = TextStyle(fontFamily = body, fontWeight = FontWeight.SemiBold, fontSize = 18.sp, letterSpacing = 0.3.sp),
        titleSmall = TextStyle(fontFamily = body, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, letterSpacing = 0.4.sp),
        bodyLarge = TextStyle(fontFamily = body, fontWeight = FontWeight.Medium, fontSize = 17.sp, lineHeight = 23.sp),
        bodyMedium = TextStyle(fontFamily = body, fontWeight = FontWeight.Medium, fontSize = 15.sp, lineHeight = 20.sp),
        bodySmall = TextStyle(fontFamily = body, fontWeight = FontWeight.Medium, fontSize = 13.sp, lineHeight = 17.sp),
        labelLarge = TextStyle(fontFamily = body, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, letterSpacing = 1.sp),
        labelMedium = TextStyle(fontFamily = body, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, letterSpacing = 0.8.sp),
        labelSmall = TextStyle(fontFamily = Mono, fontWeight = FontWeight.Normal, fontSize = 11.sp, letterSpacing = 1.sp),
    )
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = X.Cyan, onPrimary = X.Void, secondary = X.Violet, onSecondary = X.Void,
            tertiary = X.Amber, background = X.Void, onBackground = X.Text, surface = X.Panel, onSurface = X.Text,
            surfaceVariant = X.PanelHi, onSurfaceVariant = X.TextDim, outline = X.Line, error = X.Rose,
            surfaceContainer = X.Panel, surfaceContainerHigh = X.PanelHi, surfaceContainerHighest = X.PanelHi,
            surfaceContainerLow = X.Deep, surfaceContainerLowest = X.Void,
        ),
        typography = typo,
        content = content,
    )
}
