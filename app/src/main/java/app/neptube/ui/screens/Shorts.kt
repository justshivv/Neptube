package app.neptube.ui.screens

import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Comment
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.ThumbUp
import androidx.compose.material.icons.rounded.VideocamOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.layout.layout
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Constraints
import kotlin.math.roundToInt
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.layout.offset
import kotlinx.coroutines.delay
import app.neptube.ui.components.formatTime
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.compose.PlayerSurface
import androidx.media3.ui.compose.SURFACE_TYPE_TEXTURE_VIEW
import app.neptube.data.model.ChannelItem
import app.neptube.data.model.VideoItem
import app.neptube.data.youtube.YouTubeRepository
import app.neptube.player.PlayerUiState
import app.neptube.ui.components.Avatar
import app.neptube.ui.components.EmptyState
import app.neptube.ui.components.LocalBottomChromeHeight
import app.neptube.ui.components.NetworkImage
import app.neptube.ui.components.formatCount
import app.neptube.ui.components.skeleton
import app.neptube.ui.glass.pressScale
import app.neptube.ui.theme.DarkColors
import app.neptube.ui.theme.LocalNeptubeColors
import app.neptube.ui.theme.Motion
import app.neptube.ui.theme.NeptubeTheme
import app.neptube.ui.theme.Type
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@Immutable
data class ShortsFeedState(
    val items: List<VideoItem> = emptyList(),
    val loading: Boolean = true,
    val error: String? = null,
    val continuation: String? = null,
    val loadingMore: Boolean = false,
)

class ShortsViewModel(private val youtube: YouTubeRepository) : ViewModel() {
    private val _state = MutableStateFlow(ShortsFeedState())
    val state: StateFlow<ShortsFeedState> = _state.asStateFlow()

    init {
        load()
    }

    fun load() {
        _state.value = ShortsFeedState()
        viewModelScope.launch {
            try {
                val page = youtube.shortsFeed()
                _state.value = ShortsFeedState(page.items, loading = false, continuation = page.continuation)
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (failure: Exception) {
                _state.value = ShortsFeedState(loading = false, error = failure.userMessage())
            }
        }
    }

    fun loadMore() {
        val current = _state.value
        val continuation = current.continuation ?: return
        if (current.loading || current.loadingMore) return
        _state.update { it.copy(loadingMore = true) }
        viewModelScope.launch {
            try {
                val page = youtube.shortsFeed(continuation)
                _state.update {
                    it.copy(items = (it.items + page.items).distinctBy(VideoItem::id), continuation = page.continuation, loadingMore = false)
                }
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Exception) {
                // Keep what is on screen. Reaching the end again will ask once more.
                _state.update { it.copy(loadingMore = false) }
            }
        }
    }
}

class ShortsActions(
    /** A short is on screen or about to land there; [upcoming] are the ones below it. */
    val onShown: (video: VideoItem, upcoming: List<VideoItem>) -> Unit = { _, _ -> },
    val loadMore: () -> Unit = {},
    val togglePlay: () -> Unit = {},
    val seekBy: (Long) -> Unit = {},
    val seekTo: (Long) -> Unit = {},
    val retry: () -> Unit = {},
    val toggleSubscription: (VideoItem) -> Unit = {},
    val openChannel: (String) -> Unit = {},
    val openComments: (VideoItem) -> Unit = {},
    val save: (VideoItem) -> Unit = {},
    val share: (VideoItem) -> Unit = {},
    val retryFeed: () -> Unit = {},
    /** Set when the pager was pushed on top of another screen. */
    val back: (() -> Unit)? = null,
)

/** The Shorts tab: YouTube's signed-out Shorts feed, one short per page. */
@Composable
fun ShortsRoute() {
    val container = LocalContainer.current
    val viewModel = viewModel { ShortsViewModel(container.youtube) }
    val feed by viewModel.state.collectAsStateWithLifecycle()
    ShortsHost(feed, startIndex = 0, onLoadMore = viewModel::loadMore, onRetryFeed = viewModel::load, pushed = false)
}

/** A fixed list of shorts opened from somewhere else, such as a channel's Shorts tab. */
@Composable
fun ShortsPlayerRoute() {
    val container = LocalContainer.current
    val nav = LocalNav.current
    val handoff = remember { container.shortsHandoff }
    // The list lives in memory only. If the process was restarted there is nothing to show.
    LaunchedEffect(handoff) { if (handoff.videos.isEmpty()) nav.back() }
    ShortsHost(ShortsFeedState(handoff.videos, loading = false), handoff.index, onLoadMore = {}, onRetryFeed = {}, pushed = true)
}

@Composable
private fun ShortsHost(feed: ShortsFeedState, startIndex: Int, onLoadMore: () -> Unit, onRetryFeed: () -> Unit, pushed: Boolean) {
    val container = LocalContainer.current
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    val context = androidx.compose.ui.platform.LocalContext.current
    val playerState by container.player.state.collectAsStateWithLifecycle()
    val player by container.player.player.collectAsStateWithLifecycle()
    var commentsFor by remember { mutableStateOf<VideoItem?>(null) }

    val current = playerState.video?.takeIf { playerState.shorts }
    val subscribed by remember(current?.channelId) {
        current?.channelId?.let(container.library::isSubscribed) ?: flowOf(false)
    }.collectAsState(false)

    // Shorts only play while this screen is showing.
    DisposableEffect(Unit) {
        onDispose { if (container.player.state.value.shorts) container.player.close() }
    }

    val actions = remember(pushed) {
        ShortsActions(
            onShown = { video, upcoming ->
                val state = container.player.state.value
                if (!state.shorts || state.video?.id != video.id) container.player.play(video, shorts = true)
                upcoming.forEach { container.player.prefetch(it, warm = true) }
            },
            loadMore = onLoadMore,
            togglePlay = container.player::togglePlay,
            seekBy = container.player::seekBy,
            seekTo = container.player::seekTo,
            retry = container.player::retry,
            toggleSubscription = { video ->
                val channelId = video.channelId
                if (channelId != null) {
                    scope.launch {
                        if (container.library.isSubscribedNow(channelId)) container.library.unsubscribe(channelId)
                        else container.library.subscribe(ChannelItem(channelId, video.channelName, video.channelAvatarUrl))
                    }
                }
            },
            openChannel = nav.openChannel,
            openComments = { commentsFor = it },
            save = nav.videoMenu,
            share = { video ->
                val send = android.content.Intent(android.content.Intent.ACTION_SEND)
                    .setType("text/plain")
                    .putExtra(android.content.Intent.EXTRA_TEXT, "https://www.youtube.com/shorts/${video.id}")
                context.startActivity(android.content.Intent.createChooser(send, null))
            },
            retryFeed = onRetryFeed,
            back = if (pushed) nav.back else null,
        )
    }

    ShortsScreen(feed, startIndex, playerState, player, subscribed, actions)

    commentsFor?.let { video -> ShortCommentsSheet(video, onDismiss = { commentsFor = null }) }
}

@Composable
private fun ShortCommentsSheet(video: VideoItem, onDismiss: () -> Unit) {
    val container = LocalContainer.current
    val colors = NeptubeTheme.colors
    var state by remember(video.id) { mutableStateOf(CommentsState(open = true, loading = true)) }
    LaunchedEffect(video.id) {
        state = try {
            CommentsState(open = true, comments = container.youtube.comments(video.id))
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (failure: Exception) {
            CommentsState(open = true, error = failure.userMessage())
        }
    }
    NeptubeSheet(onDismiss) {
        Text("Comments", Modifier.padding(horizontal = 16.dp).padding(bottom = 8.dp), style = Type.Section, color = colors.ink)
        when {
            state.loading -> Box(Modifier.fillMaxWidth().height(160.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(Modifier.size(28.dp), color = colors.primaryText, strokeWidth = 3.dp)
            }
            state.error != null -> Text(state.error.orEmpty(), Modifier.padding(16.dp), style = Type.Body, color = colors.muted)
            state.comments.isEmpty() -> Text("No comments, or comments are turned off for this short.", Modifier.padding(16.dp), style = Type.Body, color = colors.muted)
            else -> state.comments.forEach { CommentRow(it) }
        }
    }
}

/**
 * One short per page, swiped vertically. The page that has settled plays; its neighbours show
 * their frame until it is their turn. Always dark, whatever the app theme: it is a video surface.
 */
@Composable
fun ShortsScreen(
    feed: ShortsFeedState,
    startIndex: Int,
    playerState: PlayerUiState,
    player: Player?,
    subscribed: Boolean,
    actions: ShortsActions,
) {
    CompositionLocalProvider(LocalNeptubeColors provides DarkColors) {
        val colors = NeptubeTheme.colors
        val statusBar = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            when {
                feed.loading -> CircularProgressIndicator(Modifier.align(Alignment.Center).size(36.dp), color = Color.White, strokeWidth = 3.dp)
                feed.error != null -> Box(Modifier.fillMaxSize().padding(top = statusBar + 96.dp)) { ErrorState(feed.error, actions.retryFeed) }
                feed.items.isEmpty() -> Box(Modifier.fillMaxSize().padding(top = statusBar + 96.dp)) {
                    EmptyState(Icons.Rounded.VideocamOff, "No Shorts right now", "YouTube didn't return any Shorts. Try again in a little while.")
                }
                else -> ShortsPager(feed.items, startIndex, playerState, player, subscribed, actions)
            }

            actions.back?.let { back ->
                Box(
                    Modifier.padding(top = statusBar + 4.dp, start = 4.dp).size(48.dp).clip(CircleShape)
                        .clickable(role = Role.Button, onClickLabel = "Back", onClick = back),
                    contentAlignment = Alignment.Center,
                ) { VideoIcon(Icons.AutoMirrored.Rounded.ArrowBack, 26.dp, "Back") }
            }
        }
    }
}

@Composable
private fun ShortsPager(
    videos: List<VideoItem>,
    startIndex: Int,
    playerState: PlayerUiState,
    player: Player?,
    subscribed: Boolean,
    actions: ShortsActions,
) {
    val pagerState = rememberPagerState(initialPage = startIndex.coerceIn(0, videos.lastIndex)) { videos.size }
    val latestVideos by rememberUpdatedState(videos)
    val latestActions by rememberUpdatedState(actions)

    val dragged by pagerState.interactionSource.collectIsDraggedAsState()

    // Playback moves to the next short the moment the finger lifts and the pager knows where it
    // is heading, not after the slide has finished. While the finger is down nothing changes.
    LaunchedEffect(pagerState) {
        snapshotFlow { (if (dragged) -1 else pagerState.targetPage) to latestVideos.size }.collect { (page, count) ->
            if (page < 0) return@collect
            latestVideos.getOrNull(page)?.let { latestActions.onShown(it, latestVideos.drop(page + 1).take(2)) }
            if (page >= count - 3) latestActions.loadMore()
        }
    }

    VerticalPager(
        state = pagerState,
        modifier = Modifier.fillMaxSize(),
        beyondViewportPageCount = 1,
        key = { videos[it].id },
    ) { page ->
        val video = videos[page]
        val active = playerState.shorts && playerState.video?.id == video.id
        ShortPage(
            // Once loaded, the player knows the title and channel that the feed does not.
            video = if (active) playerState.video ?: video else video,
            frameUrl = video.thumbnailUrl,
            state = if (active) playerState else null,
            player = player,
            subscribed = active && subscribed,
            actions = actions,
        )
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun ShortPage(
    video: VideoItem,
    frameUrl: String?,
    /** The player's state when this page is the one playing, null for its neighbours. */
    state: PlayerUiState?,
    player: Player?,
    subscribed: Boolean,
    actions: ShortsActions,
) {
    val chrome = LocalBottomChromeHeight.current
    val statusBar = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val error = state?.error
    val waiting = state != null && error == null && (state.loading || state.isBuffering)
    val started = state != null && !state.loading && error == null && player != null
    val paused = started && state?.isPlaying == false && !waiting && !state.ended
    val latest by rememberUpdatedState(actions)

    // The still covers the video until its first frames are showing, and not again when it loops.
    var shown by remember { mutableStateOf(false) }
    val moving = started && (state?.positionMs ?: 0L) >= 80L
    LaunchedEffect(started, moving) {
        if (!started) shown = false else if (moving) shown = true
    }

    // Which side was double-tapped last, for the brief "10 seconds" mark.
    var skip by remember { mutableStateOf(0) }
    var skips by remember { mutableStateOf(0) }
    LaunchedEffect(skips) {
        if (skip != 0) {
            delay(600)
            skip = 0
        }
    }
    var scrubTo by remember { mutableStateOf<Long?>(null) }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .pointerInput(started) {
                if (!started) return@pointerInput
                detectTapGestures(
                    onTap = { latest.togglePlay() },
                    onDoubleTap = { offset ->
                        val forward = offset.x > size.width / 2f
                        latest.seekBy(if (forward) 10_000 else -10_000)
                        skip = if (forward) 1 else -1
                        skips++
                    },
                )
            }
            .semantics {
                if (started) {
                    onClick(if (paused) "Play" else "Pause") {
                        latest.togglePlay()
                        true
                    }
                }
            },
    ) {
        // The video has everything between the status bar and the dock. Upright shorts are scaled
        // to cover that space, trimming a little off the sides; anything wider is fitted on black.
        Box(Modifier.fillMaxSize().padding(top = statusBar, bottom = chrome)) {
            val aspect = state?.videoAspect ?: (9f / 16f)
            Box(Modifier.fillMaxSize().clipToBounds()) {
                Box(Modifier.videoFrame(aspect)) {
                    // A texture view, unlike a surface view, draws inside the page, so it scrolls with the pager.
                    if (started) PlayerSurface(player!!, Modifier.fillMaxSize(), SURFACE_TYPE_TEXTURE_VIEW)
                    if (!shown) NetworkImage(frameUrl, null, Modifier.fillMaxSize(), RectangleShape, ContentScale.Crop)
                }
            }

            // Keeps the caption and channel readable on bright video.
            Box(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(220.dp)
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.6f)))),
            )

            if (waiting) CircularProgressIndicator(Modifier.align(Alignment.Center).size(44.dp), color = Color.White, strokeWidth = 3.dp)

            AnimatedVisibility(
                visible = paused && scrubTo == null,
                modifier = Modifier.align(Alignment.Center),
                enter = fadeIn(Motion.standard(Motion.Quick)) + scaleIn(Motion.standard(Motion.Quick), initialScale = 0.8f),
                exit = fadeOut(Motion.standard(Motion.Quick)) + scaleOut(Motion.standard(Motion.Quick), targetScale = 1.15f),
            ) {
                Box(Modifier.size(76.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.45f)), contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.PlayArrow, null, Modifier.size(44.dp), tint = Color.White)
                }
            }

            SkipMark(visible = skip < 0, Icons.Rounded.Replay10, Modifier.align(Alignment.CenterStart).padding(start = 40.dp))
            SkipMark(visible = skip > 0, Icons.Rounded.Forward10, Modifier.align(Alignment.CenterEnd).padding(end = 40.dp))

            if (error != null) {
                Column(Modifier.align(Alignment.Center).padding(horizontal = 40.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(error, style = Type.Body.onVideo(), color = Color.White, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(14.dp))
                    Text(
                        "Try again",
                        Modifier.clip(CircleShape).background(Color.White).clickable(role = Role.Button, onClick = actions.retry).padding(horizontal = 20.dp, vertical = 10.dp),
                        style = Type.BodyStrong,
                        color = Color.Black,
                    )
                }
            }

            // Who made it and what it is, bottom left.
            Column(Modifier.align(Alignment.BottomStart).padding(start = 16.dp, end = 76.dp, bottom = 30.dp)) {
                val channelId = video.channelId
                if (video.channelName.isNotBlank()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Row(
                            Modifier
                                .weight(1f, fill = false)
                                .clip(CircleShape)
                                .clickable(enabled = channelId != null, onClickLabel = "Open channel") { channelId?.let(actions.openChannel) },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Avatar(video.channelAvatarUrl, video.channelName, size = 38.dp)
                            Text(
                                video.channelName,
                                Modifier.padding(start = 10.dp, end = 12.dp),
                                style = Type.BodyStrong.onVideo(),
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (channelId != null) {
                            val interaction = remember { MutableInteractionSource() }
                            Text(
                                if (subscribed) "Subscribed" else "Subscribe",
                                Modifier
                                    .pressScale(interaction)
                                    .clip(CircleShape)
                                    .background(if (subscribed) Color.White.copy(alpha = 0.22f) else Color.White)
                                    .clickable(interaction, indication = null, role = Role.Button) { actions.toggleSubscription(video) }
                                    .padding(horizontal = 14.dp, vertical = 8.dp),
                                style = Type.Label.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold),
                                color = if (subscribed) Color.White else Color.Black,
                                maxLines = 1,
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                }
                if (video.title.isNotBlank()) {
                    Text(video.title, style = Type.Body.onVideo(), color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis)
                } else if (error == null) {
                    Box(Modifier.fillMaxWidth(0.5f).height(14.dp).skeleton())
                    Spacer(Modifier.height(8.dp))
                    Box(Modifier.fillMaxWidth(0.85f).height(14.dp).skeleton())
                }
            }

            // What you can do with it, bottom right.
            Column(
                Modifier.align(Alignment.BottomEnd).padding(end = 4.dp, bottom = 30.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                val likes = state?.details?.likeCount ?: -1
                // Likes are a number only: they cannot be given without an account.
                if (likes >= 0) ShortAction(Icons.Rounded.ThumbUp, formatCount(likes), description = "$likes likes", onClick = null)
                ShortAction(Icons.AutoMirrored.Rounded.Comment, "Comments") { actions.openComments(video) }
                ShortAction(Icons.AutoMirrored.Rounded.PlaylistAdd, "Save") { actions.save(video) }
                ShortAction(Icons.Rounded.Share, "Share") { actions.share(video) }
            }

            val duration = state?.durationMs ?: 0L
            if (started && duration > 0L) {
                scrubTo?.let { target ->
                    Text(
                        "${formatTime(target)} / ${formatTime(duration)}",
                        Modifier.align(Alignment.BottomCenter).padding(bottom = 40.dp)
                            .clip(CircleShape).background(Color.Black.copy(alpha = 0.6f)).padding(horizontal = 14.dp, vertical = 8.dp),
                        style = Type.BodyStrong,
                        color = Color.White,
                    )
                }
                // Sits on the bottom edge of the video; drag or tap it to move through the short.
                Scrubber(
                    positionMs = state!!.positionMs,
                    durationMs = duration,
                    bufferedMs = 0,
                    segments = emptyList(),
                    onSeek = actions.seekTo,
                    onScrubbing = { if (!it) scrubTo = null },
                    modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth(),
                    slim = true,
                    onPreview = { scrubTo = it },
                )
            }
        }
    }
}

/** The mark that flashes on the side of the video that was double-tapped. */
@Composable
private fun SkipMark(visible: Boolean, icon: ImageVector, modifier: Modifier = Modifier) {
    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = fadeIn(Motion.standard(Motion.Quick)) + scaleIn(Motion.standard(Motion.Quick), initialScale = 0.8f),
        exit = fadeOut(Motion.standard()),
    ) {
        Box(Modifier.size(64.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.45f)), contentAlignment = Alignment.Center) {
            Icon(icon, null, Modifier.size(34.dp), tint = Color.White)
        }
    }
}

/** White text straight on video: a soft dark shadow keeps it readable on bright frames. */
private fun TextStyle.onVideo() = copy(shadow = Shadow(Color.Black.copy(alpha = 0.75f), Offset(0f, 1f), blurRadius = 8f))

/** A white icon straight on video, with a dark copy just beneath it standing in for a shadow. */
@Composable
private fun VideoIcon(icon: ImageVector, size: Dp, description: String? = null) {
    Box(contentAlignment = Alignment.Center) {
        Icon(icon, null, Modifier.size(size).offset(y = 1.dp), tint = Color.Black.copy(alpha = 0.4f))
        Icon(icon, description, Modifier.size(size), tint = Color.White)
    }
}

/**
 * Sizes the video for its page. An upright video covers the page when that trims no more than
 * a fifth of it; otherwise the whole picture is fitted inside.
 */
private fun Modifier.videoFrame(aspect: Float) = layout { measurable, constraints ->
    val width = constraints.maxWidth
    val height = constraints.maxHeight
    val page = width.toFloat() / height.coerceAtLeast(1)
    val trimmed = 1f - minOf(page / aspect, aspect / page)
    val cover = aspect < 1f && trimmed <= 0.2f
    // Covering matches the tighter side and lets the other overflow; fitting does the opposite.
    val matchWidth = if (cover) aspect < page else aspect > page
    val w = if (matchWidth) width else (height * aspect).roundToInt()
    val h = if (matchWidth) (width / aspect).roundToInt() else height
    val placeable = measurable.measure(Constraints.fixed(w.coerceAtLeast(1), h.coerceAtLeast(1)))
    layout(width, height) { placeable.place((width - w) / 2, (height - h) / 2) }
}

/** An icon with a caption beneath it. Without [onClick] it only reports a number. */
@Composable
private fun ShortAction(icon: ImageVector, label: String, description: String? = null, onClick: (() -> Unit)?) {
    val interaction = remember { MutableInteractionSource() }
    Column(
        Modifier
            .width(64.dp)
            .then(
                if (onClick == null) Modifier.semantics(mergeDescendants = true) { description?.let { contentDescription = it } }
                else Modifier
                    .pressScale(interaction, pressedScale = 0.88f)
                    .clip(RoundedCornerShape(16.dp))
                    .clickable(interaction, indication = null, role = Role.Button, onClick = onClick),
            )
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        VideoIcon(icon, 30.dp)
        Text(label, Modifier.padding(top = 5.dp), style = Type.Caption.onVideo(), color = Color.White, maxLines = 1)
    }
}

/** Upright tiles for a list of shorts, three or more to a row. */
@Composable
fun ShortsGrid(
    state: ListState<VideoItem>,
    padding: PaddingValues,
    onOpen: (index: Int) -> Unit,
    onRetry: () -> Unit,
    onLoadMore: () -> Unit,
    modifier: Modifier = Modifier,
    header: LazyGridScope.() -> Unit = {},
) {
    val gridState = rememberLazyGridState()
    gridState.OnBottomReached(onBottomReached = onLoadMore)
    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 108.dp),
        state = gridState,
        contentPadding = padding,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier.fillMaxSize().padding(horizontal = 16.dp),
    ) {
        header()
        when {
            state.loading && state.items.isEmpty() ->
                items(9, contentType = { "skeleton" }) { Box(Modifier.aspectRatio(9f / 16f).skeleton(RoundedCornerShape(14.dp))) }

            state.error != null && state.items.isEmpty() ->
                item(span = { GridItemSpan(maxLineSpan) }) { ErrorState(state.error, onRetry) }

            state.items.isEmpty() ->
                item(span = { GridItemSpan(maxLineSpan) }) {
                    EmptyState(Icons.Rounded.VideocamOff, "No Shorts yet", "This channel hasn't published any Shorts.")
                }

            else -> itemsIndexed(state.items, key = { _, video -> video.id }, contentType = { _, _ -> "short" }) { index, video ->
                ShortTile(video, { onOpen(index) }, Modifier.animateItem())
            }
        }
    }
}

@Composable
fun ShortTile(video: VideoItem, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val interaction = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(14.dp)
    Box(
        modifier
            .pressScale(interaction, pressedScale = 0.96f)
            .aspectRatio(9f / 16f)
            .clip(shape)
            .clickable(interaction, indication = null, role = Role.Button, onClick = onClick),
    ) {
        NetworkImage(video.thumbnailUrl, null, Modifier.fillMaxSize(), shape)
        Column(Modifier.align(Alignment.BottomStart).padding(8.dp)) {
            Text(video.title, style = Type.Label.onVideo(), color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (video.viewCount >= 0) {
                Text("${formatCount(video.viewCount)} views", style = Type.Caption.onVideo(), color = Color.White, maxLines = 1)
            }
        }
    }
}
