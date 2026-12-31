package app.neptube.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.core.graphics.ColorUtils
import androidx.palette.graphics.Palette
import app.neptube.ui.theme.AmbientPalette
import app.neptube.ui.theme.NeptubeTheme
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * The glow behind every screen: three large, soft pools of colour on the page background.
 * It gives the glass something to refract even where a list has no artwork, and it takes its
 * colours from the video that is playing.
 */
@Composable
fun AmbientBackground(modifier: Modifier = Modifier, intensity: Float = 1f) {
    val colors = NeptubeTheme.colors
    val ambient = NeptubeTheme.ambient
    val strength = (if (colors.isDark) 0.42f else 0.26f) * intensity

    Box(
        modifier.fillMaxSize().drawBehind {
            drawRect(colors.background)
            val reach = size.maxDimension
            pool(ambient.first, strength, Offset(size.width * 0.12f, size.height * 0.04f), reach * 0.62f)
            pool(ambient.second, strength * 0.85f, Offset(size.width * 1.02f, size.height * 0.30f), reach * 0.55f)
            pool(ambient.third, strength * 0.7f, Offset(size.width * 0.20f, size.height * 0.96f), reach * 0.60f)
        },
    )
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.pool(color: Color, alpha: Float, center: Offset, radius: Float) {
    drawRect(
        Brush.radialGradient(
            0f to color.copy(alpha = alpha),
            0.55f to color.copy(alpha = alpha * 0.35f),
            1f to color.copy(alpha = 0f),
            center = center,
            radius = radius,
        ),
    )
}

/** Derives the ambient palette from a thumbnail. Falls back to the brand palette until loaded. */
@Composable
fun rememberAmbientPalette(imageUrl: String?): AmbientPalette {
    val context = LocalContext.current
    val palette by produceState(AmbientPalette.Default, imageUrl) {
        value = if (imageUrl == null) AmbientPalette.Default else withContext(Dispatchers.Default) {
            runCatching {
                val request = ImageRequest.Builder(context).data(imageUrl).size(96).allowHardware(false).build()
                val result = SingletonImageLoader.get(context).execute(request) as? SuccessResult
                result?.image?.toBitmap()?.let(::paletteFrom)
            }.getOrNull() ?: AmbientPalette.Default
        }
    }
    return palette
}

internal fun paletteFrom(bitmap: Bitmap): AmbientPalette {
    val swatches = Palette.from(bitmap).maximumColorCount(12).generate()
    val picks = listOfNotNull(
        swatches.vibrantSwatch,
        swatches.darkVibrantSwatch,
        swatches.lightVibrantSwatch,
        swatches.mutedSwatch,
        swatches.dominantSwatch,
        swatches.darkMutedSwatch,
    ).map { it.rgb }.distinct().map(::lively)

    if (picks.isEmpty()) return AmbientPalette.Default
    return AmbientPalette(picks[0], picks.getOrElse(1) { picks[0] }, picks.getOrElse(2) { picks.last() })
}

/** Greys and near-blacks make a dull glow, so lift saturation and pull lightness to mid-range. */
private fun lively(argb: Int): Color {
    val hsl = FloatArray(3)
    ColorUtils.colorToHSL(argb, hsl)
    hsl[1] = (hsl[1] * 1.25f + 0.12f).coerceIn(0.35f, 0.9f)
    hsl[2] = hsl[2].coerceIn(0.38f, 0.6f)
    return Color(ColorUtils.HSLToColor(hsl))
}
