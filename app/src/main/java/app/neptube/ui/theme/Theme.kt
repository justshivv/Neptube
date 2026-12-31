package app.neptube.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import app.neptube.R
import app.neptube.data.settings.ThemeMode
import app.neptube.ui.glass.LocalReduceTransparency

/** Shared motion curves. Everything eases out; nothing bounces. */
object Motion {
    val EaseOutQuart = CubicBezierEasing(0.25f, 1f, 0.5f, 1f)
    val EaseOutExpo = CubicBezierEasing(0.16f, 1f, 0.3f, 1f)

    const val Quick = 160
    const val Standard = 240
    const val Slow = 420

    /** Critically damped spring for things that follow a finger or settle into place. */
    fun <T> settle() = spring<T>(dampingRatio = 1f, stiffness = 380f)

    /** Slightly looser spring for glass that should feel like it has mass. */
    fun <T> liquid() = spring<T>(dampingRatio = 0.86f, stiffness = 300f)

    fun <T> standard(durationMillis: Int = Standard) = tween<T>(durationMillis, easing = EaseOutQuart)
}

@OptIn(ExperimentalTextApi::class)
private fun bricolage(weight: Int, opticalSize: Float) = Font(
    resId = R.font.bricolage_grotesque,
    weight = FontWeight(weight),
    variationSettings = FontVariation.Settings(
        FontVariation.weight(weight),
        FontVariation.width(100f),
        // The file defaults to its 96pt display cut, which is far too tight at interface sizes.
        FontVariation.Setting("opsz", opticalSize),
    ),
)

/** Display face for titles, cut for the size it is set at. Body text stays on the system sans. */
private fun displayFamily(opticalSize: Float) = FontFamily(bricolage(600, opticalSize), bricolage(700, opticalSize))

private val Trim = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None)

/** A fixed type scale with a ratio of roughly 1.2 between steps. */
object Type {
    val LargeTitle = TextStyle(fontFamily = displayFamily(34f), fontWeight = FontWeight(700), fontSize = 34.sp, lineHeight = 38.sp, letterSpacing = (-0.01).em)
    val Title = TextStyle(fontFamily = displayFamily(24f), fontWeight = FontWeight(700), fontSize = 24.sp, lineHeight = 29.sp, letterSpacing = (-0.005).em)
    val Section = TextStyle(fontFamily = displayFamily(20f), fontWeight = FontWeight(600), fontSize = 20.sp, lineHeight = 25.sp, letterSpacing = 0.em)
    /** Titles written by uploaders: long, mixed-script, best left to the system face. */
    val VideoTitle = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 19.sp, lineHeight = 25.sp, lineHeightStyle = Trim)
    val Headline = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 17.sp, lineHeight = 23.sp, lineHeightStyle = Trim)
    val Body = TextStyle(fontWeight = FontWeight.Normal, fontSize = 15.sp, lineHeight = 22.sp, lineHeightStyle = Trim)
    val BodyStrong = Body.copy(fontWeight = FontWeight.SemiBold, lineHeight = 20.sp)
    val Label = TextStyle(fontWeight = FontWeight.Medium, fontSize = 13.sp, lineHeight = 18.sp, lineHeightStyle = Trim)
    val Caption = TextStyle(fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 16.sp, lineHeightStyle = Trim)
}

object NeptubeTheme {
    val colors: NeptubeColors
        @Composable @ReadOnlyComposable get() = LocalNeptubeColors.current

    val ambient: AmbientPalette
        @Composable @ReadOnlyComposable get() = LocalAmbientPalette.current
}

@Composable
fun NeptubeTheme(
    themeMode: ThemeMode = ThemeMode.System,
    reduceTransparency: Boolean = false,
    ambient: AmbientPalette = AmbientPalette.Default,
    content: @Composable () -> Unit,
) {
    val dark = when (themeMode) {
        ThemeMode.System -> isSystemInDarkTheme()
        ThemeMode.Dark -> true
        ThemeMode.Light -> false
    }
    val colors = if (dark) DarkColors else LightColors

    // The glow follows the artwork, so let it drift between palettes instead of snapping.
    val first by animateColorAsState(ambient.first, Motion.standard(900), label = "ambientFirst")
    val second by animateColorAsState(ambient.second, Motion.standard(900), label = "ambientSecond")
    val third by animateColorAsState(ambient.third, Motion.standard(900), label = "ambientThird")

    val scheme = if (dark) {
        darkColorScheme(
            primary = colors.primary, onPrimary = colors.onPrimary,
            primaryContainer = colors.primary, onPrimaryContainer = colors.onPrimary,
            secondary = colors.accent, onSecondary = colors.onAccent,
            secondaryContainer = colors.surfaceHigh, onSecondaryContainer = colors.ink,
            background = colors.background, onBackground = colors.ink,
            surface = colors.surface, onSurface = colors.ink,
            surfaceVariant = colors.surfaceHigh, onSurfaceVariant = colors.muted,
            surfaceContainer = colors.surface, surfaceContainerHigh = colors.surfaceHigh,
            surfaceContainerHighest = colors.surfaceHigh, surfaceContainerLow = colors.surface,
            outline = colors.muted, outlineVariant = colors.hairline,
            error = colors.live, onError = colors.onLive,
        )
    } else {
        lightColorScheme(
            primary = colors.primary, onPrimary = colors.onPrimary,
            primaryContainer = colors.primary, onPrimaryContainer = colors.onPrimary,
            secondary = colors.accent, onSecondary = colors.onAccent,
            secondaryContainer = colors.surfaceHigh, onSecondaryContainer = colors.ink,
            background = colors.background, onBackground = colors.ink,
            surface = colors.surface, onSurface = colors.ink,
            surfaceVariant = colors.surfaceHigh, onSurfaceVariant = colors.muted,
            surfaceContainer = colors.surface, surfaceContainerHigh = colors.surfaceHigh,
            surfaceContainerHighest = colors.surfaceHigh, surfaceContainerLow = colors.surface,
            outline = colors.muted, outlineVariant = colors.hairline,
            error = colors.live, onError = colors.onLive,
        )
    }

    CompositionLocalProvider(
        LocalNeptubeColors provides colors,
        LocalAmbientPalette provides AmbientPalette(first, second, third),
        LocalReduceTransparency provides reduceTransparency,
    ) {
        MaterialTheme(
            colorScheme = scheme,
            typography = Typography(
                bodyLarge = Type.Body, bodyMedium = Type.Body, bodySmall = Type.Label,
                titleLarge = Type.Title, titleMedium = Type.Headline, titleSmall = Type.BodyStrong,
                labelLarge = Type.BodyStrong, labelMedium = Type.Label, labelSmall = Type.Caption,
                headlineSmall = Type.Title, headlineMedium = Type.LargeTitle,
            ),
            content = content,
        )
    }
}
