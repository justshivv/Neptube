package app.neptube.ui.screens

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.ThumbUp
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.fromHtml
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.RowScope
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import app.neptube.ui.glass.pressScale
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import app.neptube.data.model.Comment
import app.neptube.data.model.FeedEntry
import app.neptube.player.PlayerUiState
import app.neptube.ui.components.Avatar
import app.neptube.ui.components.ChannelRow
import app.neptube.ui.components.PlaylistRow
import app.neptube.ui.components.SectionHeader
import app.neptube.ui.components.SubscribeButton
import app.neptube.ui.components.VideoCard
import app.neptube.ui.components.VideoCardSkeleton
import app.neptube.ui.components.VideoRow
import app.neptube.ui.components.VideoRowSkeleton
import app.neptube.ui.components.formatCount
import app.neptube.ui.components.formatSubscribers
import app.neptube.ui.components.metaLine
import app.neptube.ui.components.skeleton
import app.neptube.ui.glass.GlassPill
import app.neptube.ui.glass.LocalBackdrop
import app.neptube.ui.theme.Motion
import app.neptube.ui.theme.NeptubeTheme
import app.neptube.ui.theme.Type
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import kotlinx.coroutines.launch

@Immutable
data class CommentsState(
    val open: Boolean = false,
    val loading: Boolean = false,
    val comments: List<Comment> = emptyList(),
    val error: String? = null,
)

/** State of the watch page that does not belong to the player itself. */
@Immutable
data class WatchExtras(
    val subscribed: Boolean = false,
    val inWatchLater: Boolean = false,
    val comments: CommentsState = CommentsState(),
    val pipAvailable: Boolean = true,
)

class WatchActions(
    val stage: StageActions = StageActions(),
    val toggleSubscription: () -> Unit = {},
    val toggleWatchLater: () -> Unit = {},
    val save: () -> Unit = {},
    val share: () -> Unit = {},
    val toggleAudioOnly: () -> Unit = {},
    val enterPip: () -> Unit = {},
    val toggleComments: () -> Unit = {},
)

/**
 * The full watch page: video pinned at the top, details scrolling beneath. Dragging the video
 * down shrinks the page into the mini player.
 */
@Composable
fun WatchScreen(
    state: PlayerUiState,
    player: Player?,
    extras: WatchExtras,
    actions: WatchActions,
    fullscreen: Boolean,
    modifier: Modifier = Modifier,
) {
    val colors = NeptubeTheme.colors
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    var dragY by remember { mutableFloatStateOf(0f) }
    val settle = remember { androidx.compose.animation.core.Animatable(0f) }
    val dismissDistance = with(density) { 140.dp.toPx() }

    val dragToMinimize = Modifier.draggable(
        state = rememberDraggableState { delta -> dragY = (dragY + delta).coerceAtLeast(0f) },
        orientation = Orientation.Vertical,
        enabled = !fullscreen,
        onDragStopped = { velocity ->
            if (dragY > dismissDistance || velocity > 1400f) {
                actions.stage.collapse()
            } else {
                scope.launch {
                    settle.snapTo(dragY)
                    settle.animateTo(0f, Motion.settle()) { dragY = value }
                }
            }
        },
    )

    if (fullscreen) {
        VideoStage(state, player, true, actions.stage, modifier.fillMaxSize())
        return
    }

    Box(
        modifier
            .fillMaxSize()
            .graphicsLayer {
                translationY = dragY
                // The page fades a little as it is pulled away, hinting that it will let go.
                alpha = 1f - (dragY / (dismissDistance * 4f)).coerceIn(0f, 0.35f)
            }
            .background(colors.background),
    ) {
        val backdrop = rememberLayerBackdrop()
        Box(Modifier.fillMaxSize().background(colors.background).layerBackdrop(backdrop))

        Column(Modifier.fillMaxSize()) {
            // Black behind the status bar, so its icons sit on the same field as the video.
            Box(Modifier.fillMaxWidth().height(WindowInsets.statusBars.asPaddingValues().calculateTopPadding()).background(Color.Black))
            VideoStage(state, player, false, actions.stage, Modifier.fillMaxWidth().aspectRatio(16f / 9f).then(dragToMinimize))
            CompositionLocalProvider(LocalBackdrop provides backdrop) {
                WatchDetails(state, extras, actions)
            }
        }
    }
}

@Composable
private fun WatchDetails(state: PlayerUiState, extras: WatchExtras, actions: WatchActions) {
    val nav = LocalNav.current
    val colors = NeptubeTheme.colors
    val video = state.video ?: return
    val details = state.details
    val listState = rememberLazyListState()
    LaunchedEffect(video.id) { listState.scrollToItem(0) }

    LazyColumn(
        Modifier.fillMaxSize(),
        state = listState,
        contentPadding = PaddingValues(top = 16.dp, bottom = 24.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()),
    ) {
        item("title") {
            Column(Modifier.padding(horizontal = 16.dp)) {
                if (video.title.isBlank()) {
                    Box(Modifier.fillMaxWidth(0.8f).height(22.dp).skeleton())
                } else {
                    Text(video.title, style = Type.VideoTitle, color = colors.ink, maxLines = 3, overflow = TextOverflow.Ellipsis)
                }
                val likes = details?.likeCount ?: -1
                val meta = listOfNotNull(
                    video.metaLine(includeChannel = false).takeIf { it.isNotEmpty() },
                    if (likes >= 0) "${formatCount(likes)} likes" else null,
                ).joinToString(" · ")
                if (meta.isNotEmpty()) Text(meta, Modifier.padding(top = 6.dp), style = Type.Label, color = colors.muted)
            }
        }

        // The channel has its own panel: tap it for the channel page, or subscribe from here.
        item("channel") {
            Row(
                Modifier
                    .padding(start = 12.dp, end = 12.dp, top = 14.dp)
                    .fillMaxWidth()
                    .clip(WatchPanelShape)
                    .background(colors.ink.copy(alpha = 0.06f))
                    .clickable(enabled = video.channelId != null, onClickLabel = "Open channel") {
                        actions.stage.collapse()
                        video.channelId?.let(nav.openChannel)
                    }
                    .padding(start = 12.dp, end = 10.dp, top = 10.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Avatar(video.channelAvatarUrl, video.channelName, size = 44.dp)
                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                    Text(video.channelName, style = Type.Headline, color = colors.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    val subs = formatSubscribers(details?.subscriberCount ?: -1)
                    if (subs.isNotEmpty()) Text(subs, style = Type.Label, color = colors.muted)
                }
                if (video.channelId != null) SubscribeButton(extras.subscribed, actions.toggleSubscription)
            }
        }

        // Everything you can do with the video, as one row of tiles that all fit on screen.
        item("actions") {
            Row(
                Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ActionTile(Icons.Rounded.Schedule, if (extras.inWatchLater) "Saved" else "Later", actions.toggleWatchLater, active = extras.inWatchLater, description = "Watch later")
                ActionTile(Icons.AutoMirrored.Rounded.PlaylistAdd, "Save", actions.save, description = "Save to a playlist")
                ActionTile(Icons.Rounded.Headphones, "Audio", actions.toggleAudioOnly, active = state.audioOnly, description = "Audio only")
                if (extras.pipAvailable) ActionTile(Icons.Rounded.PictureInPictureAlt, "Pop out", actions.enterPip)
                ActionTile(Icons.Rounded.Share, "Share", actions.share)
            }
        }

        if (state.segments.isNotEmpty()) {
            item("skips") {
                val count = state.segments.size
                Text(
                    "SponsorBlock will skip $count ${if (count == 1) "segment" else "segments"} in this video.",
                    Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                    style = Type.Label,
                    color = colors.muted,
                )
            }
        }

        item("description") {
            when {
                details == null && state.error == null -> Box(Modifier.padding(16.dp).fillMaxWidth().height(72.dp).skeleton(RoundedCornerShape(20.dp)))
                details != null && details.descriptionHtml.isNotBlank() -> Description(details.descriptionHtml)
            }
        }

        item("comments") { CommentsPanel(extras.comments, actions.toggleComments) }

        item("up-next-header") { SectionHeader("Up next", Modifier.padding(top = 8.dp)) }
        if (details == null && state.error == null) {
            items(4, key = { "related-skeleton-$it" }) {
                VideoRowSkeleton()
            }
        }
        items(details?.related.orEmpty(), key = { it.key }, contentType = { it::class }) { entry ->
            when (entry) {
                is FeedEntry.Video ->
                    VideoRow(entry.video, { nav.playVideo(entry.video, state.queue) }, { nav.videoMenu(entry.video) })
                is FeedEntry.Channel -> ChannelRow(entry.channel, {
                    actions.stage.collapse()
                    nav.openChannel(entry.channel.id)
                })
                is FeedEntry.Playlist -> PlaylistRow(entry.playlist, {
                    actions.stage.collapse()
                    nav.openPlaylist(entry.playlist.id, entry.playlist.title, false)
                })
            }
        }
    }
}

private val WatchPanelShape = RoundedCornerShape(22.dp)

/** One action under the video: an icon over a short label. Tinted while it is switched on. */
@Composable
private fun RowScope.ActionTile(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    active: Boolean = false,
    description: String = label,
) {
    val colors = NeptubeTheme.colors
    val interaction = remember { MutableInteractionSource() }
    val fill by animateColorAsState(
        if (active) colors.accent.copy(alpha = if (colors.isDark) 0.24f else 0.4f) else colors.ink.copy(alpha = 0.06f),
        Motion.standard(),
        label = "tile",
    )
    Column(
        Modifier
            .weight(1f)
            .pressScale(interaction, pressedScale = 0.94f)
            .clip(RoundedCornerShape(18.dp))
            .background(fill)
            .clickable(interaction, indication = null, role = Role.Button, onClickLabel = description, onClick = onClick)
            .semantics { if (active) stateDescription = "On" }
            .padding(vertical = 12.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, null, Modifier.size(24.dp), tint = colors.ink)
        Text(label, Modifier.padding(top = 6.dp), style = Type.Caption, color = colors.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun Description(html: String) {
    val colors = NeptubeTheme.colors
    var expanded by rememberSaveable(html) { mutableStateOf(false) }
    val text = remember(html, colors.link) {
        AnnotatedString.fromHtml(html, linkStyles = TextLinkStyles(SpanStyle(color = colors.link)))
    }
    Column(
        Modifier
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(colors.ink.copy(alpha = 0.06f))
            .clickable(onClickLabel = if (expanded) "Show less" else "Show more") { expanded = !expanded }
            .animateContentSize(Motion.standard())
            .padding(16.dp),
    ) {
        Text(text, style = Type.Body, color = colors.ink, maxLines = if (expanded) Int.MAX_VALUE else 3, overflow = TextOverflow.Ellipsis)
        Text(if (expanded) "Show less" else "Show more", Modifier.padding(top = 8.dp), style = Type.BodyStrong, color = colors.primaryText)
    }
}

@Composable
private fun CommentsPanel(state: CommentsState, onToggle: () -> Unit) {
    val colors = NeptubeTheme.colors
    Column(
        Modifier
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(colors.ink.copy(alpha = 0.06f))
            .animateContentSize(Motion.standard()),
    ) {
        Row(
            Modifier.fillMaxWidth().clickable(onClickLabel = if (state.open) "Hide comments" else "Show comments", onClick = onToggle).padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Comments", Modifier.weight(1f), style = Type.Headline, color = colors.ink)
            Text(if (state.open) "Hide" else "Show", style = Type.BodyStrong, color = colors.primaryText)
        }
        if (state.open) {
            when {
                state.loading -> repeat(3) {
                    Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                        Box(Modifier.size(32.dp).skeleton(CircleShape))
                        Spacer(Modifier.width(12.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Box(Modifier.width(120.dp).height(12.dp).skeleton())
                            Box(Modifier.fillMaxWidth().height(12.dp).skeleton())
                        }
                    }
                }
                state.error != null -> Text(state.error, Modifier.padding(horizontal = 16.dp).padding(bottom = 16.dp), style = Type.Body, color = colors.muted)
                state.comments.isEmpty() -> Text("No comments, or comments are turned off for this video.", Modifier.padding(horizontal = 16.dp).padding(bottom = 16.dp), style = Type.Body, color = colors.muted)
                else -> state.comments.forEach { CommentRow(it) }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
internal fun CommentRow(comment: Comment) {
    val colors = NeptubeTheme.colors
    Row(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
        Avatar(comment.authorAvatarUrl, comment.author.removePrefix("@"), size = 32.dp)
        Column(Modifier.padding(start = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (comment.pinned) Icon(Icons.Rounded.PushPin, "Pinned", Modifier.padding(end = 4.dp).size(14.dp), tint = colors.muted)
                Text(
                    listOfNotNull(comment.author, comment.uploadedText).joinToString(" · "),
                    style = Type.Label,
                    color = colors.muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(comment.text, Modifier.padding(top = 2.dp), style = Type.Body, color = colors.ink)
            Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                comment.likeCountText?.let {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.ThumbUp, "Likes", Modifier.size(13.dp), tint = colors.muted)
                        Text(it, Modifier.padding(start = 4.dp), style = Type.Caption, color = colors.muted)
                    }
                }
                if (comment.hearted) Icon(Icons.Rounded.Favorite, "Liked by the creator", Modifier.size(13.dp), tint = colors.live)
                if (comment.replyCount > 0) {
                    Text("${comment.replyCount} ${if (comment.replyCount == 1) "reply" else "replies"}", style = Type.Caption, color = colors.muted)
                }
            }
        }
    }
}

