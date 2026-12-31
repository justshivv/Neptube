package app.neptube.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.neptube.data.model.ChannelItem
import app.neptube.data.model.PlaylistItem
import app.neptube.data.model.VideoItem
import app.neptube.ui.glass.pressScale
import app.neptube.ui.theme.NeptubeTheme
import app.neptube.ui.theme.Type
import coil3.compose.AsyncImage

val ThumbnailShape = RoundedCornerShape(20.dp)
val SmallThumbnailShape = RoundedCornerShape(14.dp)

/** Remote image on a quiet placeholder, so a slow thumbnail never shows as a hole. */
@Composable
fun NetworkImage(
    url: String?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    shape: Shape = ThumbnailShape,
    contentScale: ContentScale = ContentScale.Crop,
) {
    AsyncImage(
        model = url,
        contentDescription = contentDescription,
        contentScale = contentScale,
        modifier = modifier.clip(shape).background(NeptubeTheme.colors.skeleton),
    )
}

@Composable
fun Avatar(url: String?, name: String, modifier: Modifier = Modifier, size: Dp = 36.dp) {
    val colors = NeptubeTheme.colors
    Box(modifier.size(size).clip(CircleShape).background(colors.surfaceHigh), contentAlignment = Alignment.Center) {
        // Initial shows through until the image arrives, and stays when there is none.
        Text(name.trim().take(1).uppercase(), style = Type.BodyStrong, color = colors.muted)
        if (url != null) {
            AsyncImage(url, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        }
    }
}

@Composable
private fun Badge(text: String, modifier: Modifier = Modifier, background: Color = Color.Black.copy(alpha = 0.72f), content: Color = Color.White) {
    Text(
        text,
        modifier.clip(RoundedCornerShape(8.dp)).background(background).padding(horizontal = 6.dp, vertical = 3.dp),
        style = Type.Caption,
        color = content,
    )
}

@Composable
fun VideoThumbnail(video: VideoItem, modifier: Modifier = Modifier, shape: Shape = ThumbnailShape, progress: Float = 0f) {
    val colors = NeptubeTheme.colors
    Box(modifier.aspectRatio(16f / 9f).clip(shape)) {
        NetworkImage(video.thumbnailUrl, null, Modifier.fillMaxSize(), shape)
        when {
            video.isLive -> Badge("LIVE", Modifier.align(Alignment.BottomEnd).padding(8.dp), colors.live, colors.onLive)
            video.durationSeconds > 0 -> Badge(formatDuration(video.durationSeconds), Modifier.align(Alignment.BottomEnd).padding(8.dp))
        }
        if (progress > 0.02f) {
            Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(3.dp).background(Color.White.copy(alpha = 0.3f))) {
                Box(Modifier.fillMaxWidth(progress).fillMaxHeight().background(colors.accent))
            }
        }
    }
}

/** Full-width video entry for feeds: large artwork, then title and meta beside the channel avatar. */
@Composable
fun VideoCard(
    video: VideoItem,
    onClick: () -> Unit,
    onChannelClick: (() -> Unit)?,
    onMore: () -> Unit,
    modifier: Modifier = Modifier,
    showAvatar: Boolean = true,
    /** On phones the artwork runs the full width of the screen, square-cornered. */
    edgeToEdge: Boolean = false,
) {
    val colors = NeptubeTheme.colors
    val interaction = remember { MutableInteractionSource() }
    Column(
        modifier
            .then(if (edgeToEdge) Modifier else Modifier.pressScale(interaction, pressedScale = 0.98f))
            .clickable(interaction, indication = null, onClick = onClick)
            .padding(horizontal = if (edgeToEdge) 0.dp else 16.dp),
    ) {
        VideoThumbnail(video, Modifier.fillMaxWidth(), if (edgeToEdge) RectangleShape else ThumbnailShape)
        Row(Modifier.padding(top = 12.dp, start = if (edgeToEdge) 12.dp else 0.dp, end = if (edgeToEdge) 4.dp else 0.dp), verticalAlignment = Alignment.Top) {
            if (showAvatar) {
                Avatar(
                    video.channelAvatarUrl,
                    video.channelName,
                    Modifier.then(if (onChannelClick != null) Modifier.clip(CircleShape).clickable(onClick = onChannelClick) else Modifier),
                )
                Spacer(Modifier.width(12.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(video.title, style = Type.BodyStrong, color = colors.ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(
                    video.metaLine(),
                    Modifier.padding(top = 3.dp),
                    style = Type.Label,
                    color = colors.muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            IconButton(onClick = onMore, modifier = Modifier.size(40.dp)) {
                Icon(Icons.Rounded.MoreVert, "More options", tint = colors.muted)
            }
        }
    }
}

/** Compact video entry for dense lists: small artwork on the left, text on the right. */
@Composable
fun VideoRow(
    video: VideoItem,
    onClick: () -> Unit,
    onMore: (() -> Unit)?,
    modifier: Modifier = Modifier,
    progress: Float = 0f,
) {
    val colors = NeptubeTheme.colors
    Row(
        modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.Top,
    ) {
        VideoThumbnail(video, Modifier.width(152.dp), SmallThumbnailShape, progress)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f).padding(top = 2.dp)) {
            Text(video.title, style = Type.BodyStrong, color = colors.ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(video.channelName, Modifier.padding(top = 4.dp), style = Type.Label, color = colors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val meta = video.metaLine(includeChannel = false)
            if (meta.isNotEmpty()) {
                Text(meta, style = Type.Label, color = colors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (onMore != null) {
            IconButton(onClick = onMore, modifier = Modifier.size(40.dp)) {
                Icon(Icons.Rounded.MoreVert, "More options", tint = colors.muted)
            }
        }
    }
}

@Composable
fun ChannelRow(channel: ChannelItem, onClick: () -> Unit, modifier: Modifier = Modifier, trailing: @Composable (() -> Unit)? = null) {
    val colors = NeptubeTheme.colors
    Row(
        modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Avatar(channel.avatarUrl, channel.name, size = 56.dp)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(channel.name, Modifier.weight(1f, fill = false), style = Type.Headline, color = colors.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (channel.verified) {
                    Icon(Icons.Rounded.Verified, "Verified", Modifier.padding(start = 6.dp).size(16.dp), tint = colors.muted)
                }
            }
            val subs = formatSubscribers(channel.subscriberCount)
            if (subs.isNotEmpty()) Text(subs, style = Type.Label, color = colors.muted)
        }
        trailing?.invoke()
    }
}

@Composable
fun PlaylistRow(playlist: PlaylistItem, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = NeptubeTheme.colors
    Row(
        modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(152.dp).aspectRatio(16f / 9f).clip(SmallThumbnailShape)) {
            NetworkImage(playlist.thumbnailUrl, null, Modifier.fillMaxSize(), SmallThumbnailShape)
            Row(
                Modifier.align(Alignment.BottomEnd).padding(8.dp).clip(RoundedCornerShape(8.dp)).background(Color.Black.copy(alpha = 0.72f)).padding(horizontal = 6.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.PlaylistPlay, null, Modifier.size(14.dp), tint = Color.White)
                if (playlist.videoCount >= 0) {
                    Text(playlist.videoCount.toString(), Modifier.padding(start = 3.dp), style = Type.Caption, color = Color.White)
                }
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(playlist.title, style = Type.BodyStrong, color = colors.ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(
                listOfNotNull(playlist.uploaderName, "Playlist").joinToString(" · "),
                Modifier.padding(top = 4.dp),
                style = Type.Label,
                color = colors.muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** Slow breathing placeholder. Used in place of content that is still loading. */
@Composable
fun Modifier.skeleton(shape: Shape = RoundedCornerShape(10.dp)): Modifier {
    val pulse by rememberInfiniteTransition(label = "skeleton").animateFloat(
        initialValue = 0.55f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
        label = "skeletonAlpha",
    )
    return graphicsLayer { alpha = pulse }.clip(shape).background(NeptubeTheme.colors.skeleton)
}

@Composable
fun VideoCardSkeleton(modifier: Modifier = Modifier, edgeToEdge: Boolean = false) {
    Column(modifier.padding(horizontal = if (edgeToEdge) 0.dp else 16.dp)) {
        Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).skeleton(if (edgeToEdge) RectangleShape else ThumbnailShape))
        Row(Modifier.padding(top = 12.dp, start = if (edgeToEdge) 12.dp else 0.dp, end = if (edgeToEdge) 12.dp else 0.dp)) {
            Box(Modifier.size(36.dp).skeleton(CircleShape))
            Spacer(Modifier.width(12.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.fillMaxWidth(0.9f).height(14.dp).skeleton())
                Box(Modifier.fillMaxWidth(0.55f).height(12.dp).skeleton())
            }
        }
    }
}

@Composable
fun VideoRowSkeleton(modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
        Box(Modifier.width(152.dp).aspectRatio(16f / 9f).skeleton(SmallThumbnailShape))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.padding(top = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.fillMaxWidth().height(14.dp).skeleton())
            Box(Modifier.fillMaxWidth(0.7f).height(14.dp).skeleton())
            Box(Modifier.fillMaxWidth(0.4f).height(12.dp).skeleton())
        }
    }
}
