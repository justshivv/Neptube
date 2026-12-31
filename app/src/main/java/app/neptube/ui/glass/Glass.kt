package app.neptube.ui.glass

import androidx.compose.animation.animateColorAsState
import android.os.Build
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import app.neptube.ui.theme.Motion
import app.neptube.ui.theme.NeptubeTheme
import app.neptube.ui.theme.Type
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.Shadow

/** The layer a glass surface refracts. Provided by whichever container records the content behind it. */
val LocalBackdrop = staticCompositionLocalOf<Backdrop?> { null }

/** When true, glass is drawn as a plain opaque surface. Set from the accessibility setting. */
val LocalReduceTransparency = staticCompositionLocalOf { false }

/** Live backdrop blur needs RenderEffect, which arrived in Android 12. */
val supportsLiveGlass: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

/**
 * A piece of liquid glass: it bends and blurs whatever is behind it, picks up a rim highlight,
 * and casts a soft shadow. Use it for chrome that floats above content (bars, players, action
 * pills), never for the content itself.
 *
 * Falls back to an opaque surface when there is nothing to refract, on Android versions without
 * live blur, or when the user has asked for reduced transparency.
 *
 * @param tint optional colour washed over the glass, for example the colour of what is playing.
 */
@Composable
fun GlassSurface(
    modifier: Modifier = Modifier,
    shape: CornerBasedShape = CircleShape,
    tint: Color = Color.Unspecified,
    blurRadius: Dp = 10.dp,
    content: @Composable BoxScope.() -> Unit,
) {
    val colors = NeptubeTheme.colors
    val backdrop = LocalBackdrop.current
    val opaque = backdrop == null || LocalReduceTransparency.current || !supportsLiveGlass

    val surface = if (opaque) {
        modifier
            .shadow(elevation = 10.dp, shape = shape, clip = false)
            .clip(shape)
            .background(colors.surfaceHigh)
            .then(if (tint.isSpecified) Modifier.background(tint.copy(alpha = 0.16f)) else Modifier)
            .border(1.dp, colors.glassStroke, shape)
    } else {
        modifier.drawBackdrop(
            backdrop = backdrop!!,
            shape = { shape },
            effects = {
                vibrancy()
                blur(blurRadius.toPx())
                lens(
                    refractionHeight = 14.dp.toPx(),
                    refractionAmount = 28.dp.toPx(),
                    depthEffect = true,
                )
            },
            highlight = { Highlight(width = 1.dp, alpha = if (colors.isDark) 0.6f else 0.9f) },
            shadow = { Shadow(radius = 22.dp, color = Color.Black.copy(alpha = if (colors.isDark) 0.28f else 0.12f)) },
            onDrawSurface = {
                drawRect(colors.glassTint)
                if (tint.isSpecified) drawRect(tint.copy(alpha = 0.20f))
            },
        )
    }

    CompositionLocalProvider(LocalContentColor provides colors.ink) {
        Box(modifier = surface, content = content)
    }
}

/**
 * Glass that changes character with [lift]. At 0 it is a bar fixed to a screen edge: square,
 * heavily frosted, with no rim or shadow. At 1 it is a floating piece like [GlassSurface]:
 * rounded to [cornerRadius], refracting, with a rim highlight and a soft shadow. Values in
 * between blend the two, so the bar can lift off the edge and settle back.
 */
@Composable
fun MorphingGlass(
    lift: Float,
    cornerRadius: Dp,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val colors = NeptubeTheme.colors
    val backdrop = LocalBackdrop.current
    val opaque = backdrop == null || LocalReduceTransparency.current || !supportsLiveGlass
    val f = lift.coerceIn(0f, 1f)
    val shape = RoundedCornerShape(cornerRadius * f)

    val surface = if (opaque) {
        modifier
            .shadow(elevation = 10.dp * f, shape = shape, clip = false)
            .clip(shape)
            .background(lerp(colors.background, colors.surfaceHigh, f))
            .border(1.dp, colors.glassStroke.copy(alpha = colors.glassStroke.alpha * f), shape)
    } else {
        modifier.drawBackdrop(
            backdrop = backdrop!!,
            shape = { shape },
            effects = {
                vibrancy()
                blur((22f - 12f * f).dp.toPx())
                // The lens needs a rounded edge to bend light around; a square bar has none.
                if (f > 0.05f) {
                    lens(
                        refractionHeight = 14.dp.toPx() * f,
                        refractionAmount = 28.dp.toPx() * f,
                        depthEffect = true,
                    )
                }
            },
            highlight = { Highlight(width = 1.dp, alpha = (if (colors.isDark) 0.6f else 0.9f) * f) },
            shadow = { Shadow(radius = 22.dp, color = Color.Black.copy(alpha = (if (colors.isDark) 0.28f else 0.12f) * f)) },
            // Docked, the bar is frosted heavily enough for labels to read over any artwork.
            onDrawSurface = { drawRect(lerp(colors.background.copy(alpha = if (colors.isDark) 0.72f else 0.78f), colors.glassTint, f)) },
        )
    }

    CompositionLocalProvider(LocalContentColor provides colors.ink) {
        Box(modifier = surface.clip(shape), content = content)
    }
}

/** Shrinks slightly while pressed and springs back, the way a physical button gives. */
@Composable
fun Modifier.pressScale(interactionSource: MutableInteractionSource, pressedScale: Float = 0.94f): Modifier {
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) pressedScale else 1f, Motion.liquid(), label = "pressScale")
    return graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

@Composable
fun GlassIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 48.dp,
    tint: Color = Color.Unspecified,
) {
    val interaction = remember { MutableInteractionSource() }
    GlassSurface(
        modifier = modifier
            .pressScale(interaction)
            .size(size)
            .clip(CircleShape)
            .clickable(interaction, indication = null, role = Role.Button, onClick = onClick),
        tint = tint,
    ) {
        Icon(icon, contentDescription, Modifier.align(Alignment.Center).size(22.dp))
    }
}

@Composable
fun GlassPill(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    /** A toggle that is switched on: label and icon take the accent, and the glass a wash of it. */
    active: Boolean = false,
) {
    val colors = NeptubeTheme.colors
    val interaction = remember { MutableInteractionSource() }
    // Citron reads on dark glass but not on light, where the brand violet does the job.
    val activeColor = if (colors.isDark) colors.accent else colors.primaryText
    val content by animateColorAsState(if (active) activeColor else colors.ink, Motion.standard(), label = "pillContent")
    GlassSurface(
        modifier = modifier
            .pressScale(interaction)
            .defaultMinSize(minHeight = 44.dp)
            .clip(CircleShape)
            .clickable(interaction, indication = null, role = Role.Button, onClick = onClick),
        tint = if (active) activeColor else Color.Unspecified,
    ) {
        Row(
            Modifier.align(Alignment.Center).padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (icon != null) {
                Icon(icon, null, Modifier.size(18.dp), tint = content)
                Spacer(Modifier.width(8.dp))
            }
            Text(label, style = Type.BodyStrong, color = content, maxLines = 1)
        }
    }
}
