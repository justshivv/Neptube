package app.neptube.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.progressSemantics
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import androidx.media3.ui.compose.PlayerSurface
import androidx.media3.ui.compose.SURFACE_TYPE_SURFACE_VIEW
import app.neptube.player.PlayerUiState
import app.neptube.ui.components.NetworkImage
import app.neptube.ui.components.formatTime
import app.neptube.ui.glass.pressScale
import app.neptube.ui.theme.Motion
import app.neptube.ui.theme.NeptubeTheme
import app.neptube.ui.theme.Type
import kotlinx.coroutines.delay

/** What the on-video controls can ask for. */
class StageActions(
    val togglePlay: () -> Unit = {},
    val seekBy: (Long) -> Unit = {},
    val seekTo: (Long) -> Unit = {},
    val collapse: () -> Unit = {},
    val toggleFullscreen: () -> Unit = {},
    val openPlaybackOptions: () -> Unit = {},
    val retry: () -> Unit = {},
)

/**
 * The video itself with its transport controls layered on top. Tap to show or hide the
 * controls, double-tap either half to jump ten seconds.
 */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
fun VideoStage(
    state: PlayerUiState,
    player: Player?,
    fullscreen: Boolean,
    actions: StageActions,
    modifier: Modifier = Modifier,
    /** Picture-in-picture: just the picture, no controls or gestures. */
    bare: Boolean = false,
) {
    var controlsVisible by remember { mutableStateOf(true) }
    var scrubbing by remember { mutableStateOf(false) }

    // Controls stay up while paused, loading or being used, and tuck away during playback.
    LaunchedEffect(controlsVisible, state.isPlaying, scrubbing) {
        if (controlsVisible && state.isPlaying && !scrubbing) {
            delay(3200)
            controlsVisible = false
        }
    }

    Box(
        modifier
            .background(Color.Black)
            .pointerInput(bare) {
                if (bare) return@pointerInput
                detectTapGestures(
                    onTap = { controlsVisible = !controlsVisible },
                    onDoubleTap = { offset ->
                        actions.seekBy(if (offset.x < size.width / 2f) -10_000 else 10_000)
                        controlsVisible = true
                    },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        val showArtwork = player == null || state.audioOnly || state.loading || state.error != null
        if (player != null && !state.audioOnly) {
            BoxWithAspect(state.videoAspect) {
                PlayerSurface(player, Modifier.fillMaxSize(), SURFACE_TYPE_SURFACE_VIEW)
            }
        }
        if (showArtwork) {
            NetworkImage(state.video?.thumbnailUrl, null, Modifier.fillMaxSize(), shape = androidx.compose.ui.graphics.RectangleShape)
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = if (state.audioOnly) 0.55f else 0.25f)))
        }
        if (state.audioOnly && state.error == null && (!controlsVisible || bare)) {
            Row(Modifier.align(Alignment.Center), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Headphones, null, tint = Color.White)
                Text("Audio only", Modifier.padding(start = 8.dp), style = Type.BodyStrong, color = Color.White)
            }
        }

        if (bare) {
            if (state.loading || state.isBuffering) CircularProgressIndicator(Modifier.size(36.dp), color = Color.White, strokeWidth = 3.dp)
        } else if (state.error != null) {
            StageError(state.error, actions)
        } else {
            AnimatedVisibility(controlsVisible || state.loading, enter = fadeIn(Motion.standard(Motion.Quick)), exit = fadeOut(Motion.standard(Motion.Standard))) {
                StageControls(state, fullscreen, actions) { scrubbing = it }
            }
            // A thin progress line stays visible in portrait when the controls are hidden.
            if (!controlsVisible && !fullscreen && state.durationMs > 0) {
                Box(Modifier.align(Alignment.BottomStart).fillMaxWidth(state.progress).height(2.dp).background(NeptubeTheme.colors.accent))
            }
        }
    }
}

@Composable
private fun BoxScope.BoxWithAspect(aspect: Float, content: @Composable () -> Unit) {
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val container = maxWidth.value / maxHeight.value.coerceAtLeast(1f)
        Box(Modifier.aspectRatio(aspect, matchHeightConstraintsFirst = aspect < container)) { content() }
    }
}

@Composable
private fun StageError(message: String, actions: StageActions) {
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.6f))) {
        RoundControl(Icons.Rounded.KeyboardArrowDown, "Minimize player", actions.collapse, Modifier.align(Alignment.TopStart).padding(8.dp))
        androidx.compose.foundation.layout.Column(Modifier.align(Alignment.Center).padding(horizontal = 32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(message, style = Type.Body, color = Color.White, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            Spacer(Modifier.height(12.dp))
            Text(
                "Try again",
                Modifier.clip(CircleShape).background(Color.White).clickable(role = Role.Button, onClick = actions.retry).padding(horizontal = 20.dp, vertical = 10.dp),
                style = Type.BodyStrong,
                color = Color.Black,
            )
        }
    }
}

@Composable
private fun StageControls(state: PlayerUiState, fullscreen: Boolean, actions: StageActions, onScrubbing: (Boolean) -> Unit) {
    val edge = if (fullscreen) 24.dp else 8.dp
    Box(
        Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.38f)),
    ) {
        Row(Modifier.align(Alignment.TopStart).fillMaxWidth().padding(horizontal = edge, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            RoundControl(Icons.Rounded.KeyboardArrowDown, "Minimize player", actions.collapse)
            Spacer(Modifier.weight(1f))
            RoundControl(Icons.Rounded.Tune, "Quality and speed", actions.openPlaybackOptions)
        }

        Row(Modifier.align(Alignment.Center), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(28.dp)) {
            val live = state.video?.isLive == true
            if (!live) RoundControl(Icons.Rounded.Replay10, "Back 10 seconds", { actions.seekBy(-10_000) })
            Box(Modifier.size(68.dp), contentAlignment = Alignment.Center) {
                if (state.loading || state.isBuffering) {
                    CircularProgressIndicator(Modifier.size(52.dp), color = Color.White, strokeWidth = 3.dp)
                } else {
                    val icon = when {
                        state.ended -> Icons.Rounded.Replay
                        state.isPlaying -> Icons.Rounded.Pause
                        else -> Icons.Rounded.PlayArrow
                    }
                    RoundControl(icon, if (state.isPlaying) "Pause" else "Play", actions.togglePlay, size = 68.dp, iconSize = 40.dp)
                }
            }
            if (!live) RoundControl(Icons.Rounded.Forward10, "Forward 10 seconds", { actions.seekBy(10_000) })
        }

        Row(
            Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(start = edge + 8.dp, end = edge, bottom = if (fullscreen) 12.dp else 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (state.video?.isLive == true) {
                Text("LIVE", Modifier.clip(CircleShape).background(NeptubeTheme.colors.live).padding(horizontal = 10.dp, vertical = 4.dp), style = Type.Caption, color = Color.White)
                Spacer(Modifier.weight(1f))
            } else {
                Text("${formatTime(state.positionMs)} / ${formatTime(state.durationMs)}", style = Type.Label, color = Color.White)
                Scrubber(
                    positionMs = state.positionMs,
                    durationMs = state.durationMs,
                    bufferedMs = state.bufferedMs,
                    segments = state.segments.map { it.startMs to it.endMs },
                    onSeek = actions.seekTo,
                    onScrubbing = onScrubbing,
                    modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
                )
            }
            RoundControl(
                if (fullscreen) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen,
                if (fullscreen) "Exit full screen" else "Full screen",
                actions.toggleFullscreen,
                background = Color.Transparent,
            )
        }
    }
}

@Composable
private fun RoundControl(
    icon: ImageVector,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 48.dp,
    iconSize: Dp = 26.dp,
    background: Color = Color.Black.copy(alpha = 0.32f),
) {
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier
            .pressScale(interaction, pressedScale = 0.88f)
            .size(size)
            .clip(CircleShape)
            .background(background)
            .clickable(interaction, indication = null, role = Role.Button, onClickLabel = description, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, null, Modifier.size(iconSize), tint = Color.White)
    }
}

/**
 * Seek bar with buffered range and SponsorBlock segments drawn on the track. Dragging previews
 * the new position and only seeks on release, so scrubbing does not thrash the network.
 */
@Composable
fun Scrubber(
    positionMs: Long,
    durationMs: Long,
    bufferedMs: Long,
    segments: List<Pair<Long, Long>>,
    onSeek: (Long) -> Unit,
    onScrubbing: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    /** A hairline along the bottom edge that thickens and grows a thumb only while it is dragged. */
    slim: Boolean = false,
    /** The position under the finger while dragging, null once it lifts. */
    onPreview: (Long?) -> Unit = {},
) {
    val accent = NeptubeTheme.colors.accent
    val preview by rememberUpdatedState(onPreview)
    var dragFraction by remember { mutableStateOf<Float?>(null) }
    val duration by rememberUpdatedState(durationMs)
    val seek by rememberUpdatedState(onSeek)
    val scrubbingChanged by rememberUpdatedState(onScrubbing)

    val played = dragFraction ?: if (durationMs > 0) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
    val thumb by animateFloatAsState(if (dragFraction != null) 9f else if (slim) 0f else 6f, Motion.liquid(), label = "thumb")
    val track by animateFloatAsState(if (!slim) 4f else if (dragFraction != null) 5f else 2f, Motion.liquid(), label = "track")

    Canvas(
        modifier
            .height(if (slim) 28.dp else 40.dp)
            .progressSemantics(played)
            .semantics {
                contentDescription = "Seek"
                stateDescription = "${formatTime((played * durationMs).toLong())} of ${formatTime(durationMs)}"
                setProgress { target ->
                    seek((target.coerceIn(0f, 1f) * duration).toLong())
                    true
                }
            }
            .pointerInput(Unit) {
                detectTapGestures { offset -> if (duration > 0) seek((offset.x / size.width * duration).toLong()) }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        dragFraction = (offset.x / size.width).coerceIn(0f, 1f).also { preview((it * duration).toLong()) }
                        scrubbingChanged(true)
                    },
                    onDragEnd = {
                        dragFraction?.let { if (duration > 0) seek((it * duration).toLong()) }
                        dragFraction = null
                        preview(null)
                        scrubbingChanged(false)
                    },
                    onDragCancel = {
                        dragFraction = null
                        preview(null)
                        scrubbingChanged(false)
                    },
                ) { change, _ ->
                    change.consume()
                    dragFraction = (change.position.x / size.width).coerceIn(0f, 1f).also { preview((it * duration).toLong()) }
                }
            },
    ) {
        val trackHeight = track.dp.toPx()
        // The slim bar hugs the bottom edge; the touch area reaches up from it.
        val top = if (slim) size.height - trackHeight else (size.height - trackHeight) / 2f
        val radius = if (slim) CornerRadius.Zero else CornerRadius(trackHeight / 2f)
        fun bar(color: Color, from: Float, to: Float) {
            if (to > from) drawRoundRect(color, Offset(size.width * from, top), Size(size.width * (to - from), trackHeight), radius)
        }

        bar(Color.White.copy(alpha = 0.28f), 0f, 1f)
        if (durationMs > 0) {
            bar(Color.White.copy(alpha = 0.45f), 0f, (bufferedMs.toFloat() / durationMs).coerceIn(0f, 1f))
            segments.forEach { (start, end) ->
                bar(accent.copy(alpha = 0.85f), (start.toFloat() / durationMs).coerceIn(0f, 1f), (end.toFloat() / durationMs).coerceIn(0f, 1f))
            }
        }
        bar(Color.White, 0f, played)
        if (thumb > 0f) drawCircle(Color.White, thumb.dp.toPx(), Offset(size.width * played, top + trackHeight / 2f))
    }
}

