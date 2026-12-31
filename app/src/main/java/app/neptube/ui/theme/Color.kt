package app.neptube.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.colorspace.ColorSpaces
import kotlin.math.cos
import kotlin.math.sin

/**
 * Builds a colour from OKLCH (lightness 0..1, chroma, hue in degrees), so the palette below can
 * be reasoned about perceptually: equal lightness steps look equal, and hue does not drift
 * when a colour is made lighter or darker.
 */
fun oklch(l: Float, c: Float, h: Float, alpha: Float = 1f): Color {
    val radians = Math.toRadians(h.toDouble())
    return Color(
        red = l,
        green = (c * cos(radians)).toFloat(),
        blue = (c * sin(radians)).toFloat(),
        alpha = alpha,
        colorSpace = ColorSpaces.Oklab,
    ).convert(ColorSpaces.Srgb)
}

@Immutable
data class NeptubeColors(
    val isDark: Boolean,
    val background: Color,
    /** Opaque panels: sheets, menus, and the stand-in for glass when transparency is reduced. */
    val surface: Color,
    val surfaceHigh: Color,
    val ink: Color,
    val muted: Color,
    val hairline: Color,
    /** Filled primary actions and switches. Neutral: the text colour, inverted. */
    val primary: Color,
    val onPrimary: Color,
    /** Text actions and icons that sit directly on the background. Neutral as well. */
    val primaryText: Color,
    /** The one place violet is used: links inside text an uploader wrote. */
    val link: Color,
    /** Citron highlight for small moments: playback progress and things switched on. Dark text sits on this. */
    val accent: Color,
    val onAccent: Color,
    val live: Color,
    val onLive: Color,
    /** Wash laid over the refracted backdrop so content on glass stays readable. */
    val glassTint: Color,
    val glassStroke: Color,
    val skeleton: Color,
)

val DarkColors = NeptubeColors(
    isDark = true,
    background = oklch(0.105f, 0f, 0f),
    surface = oklch(0.175f, 0f, 0f),
    surfaceHigh = oklch(0.225f, 0f, 0f),
    ink = oklch(0.97f, 0f, 0f),
    muted = oklch(0.77f, 0f, 0f),
    hairline = oklch(0.97f, 0f, 0f, alpha = 0.10f),
    primary = oklch(0.97f, 0f, 0f),
    onPrimary = oklch(0.105f, 0f, 0f),
    primaryText = oklch(0.97f, 0f, 0f),
    link = oklch(0.80f, 0.12f, 275f),
    accent = oklch(0.90f, 0.17f, 122f),
    onAccent = oklch(0.24f, 0.06f, 122f),
    live = oklch(0.62f, 0.22f, 25f),
    onLive = Color.White,
    glassTint = oklch(0.20f, 0f, 0f, alpha = 0.46f),
    glassStroke = Color.White.copy(alpha = 0.14f),
    skeleton = oklch(0.97f, 0f, 0f, alpha = 0.07f),
)

val LightColors = NeptubeColors(
    isDark = false,
    background = oklch(1f, 0f, 0f),
    surface = oklch(0.965f, 0f, 0f),
    surfaceHigh = oklch(0.935f, 0f, 0f),
    ink = oklch(0.21f, 0f, 0f),
    muted = oklch(0.46f, 0f, 0f),
    hairline = oklch(0.21f, 0f, 0f, alpha = 0.10f),
    primary = oklch(0.16f, 0f, 0f),
    onPrimary = Color.White,
    primaryText = oklch(0.16f, 0f, 0f),
    link = oklch(0.45f, 0.18f, 272f),
    accent = oklch(0.90f, 0.17f, 122f),
    onAccent = oklch(0.24f, 0.06f, 122f),
    live = oklch(0.57f, 0.22f, 25f),
    onLive = Color.White,
    glassTint = Color.White.copy(alpha = 0.52f),
    glassStroke = Color.White.copy(alpha = 0.7f),
    skeleton = oklch(0.21f, 0f, 0f, alpha = 0.07f),
)

val LocalNeptubeColors = staticCompositionLocalOf { DarkColors }
