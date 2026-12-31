package app.neptube.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.dp
import app.neptube.AppContainer
import app.neptube.data.model.PageToken
import app.neptube.data.model.VideoItem
import app.neptube.ui.components.EmptyState
import app.neptube.ui.components.PrimaryButton
import app.neptube.ui.components.VideoCard
import app.neptube.ui.components.VideoCardSkeleton
import app.neptube.ui.theme.NeptubeTheme
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import org.schabi.newpipe.extractor.exceptions.AgeRestrictedContentException
import org.schabi.newpipe.extractor.exceptions.ContentNotAvailableException
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException
import java.io.IOException

val LocalContainer = staticCompositionLocalOf<AppContainer> { error("AppContainer is not provided") }

/** Where taps go. Provided once at the root so screens do not thread a dozen lambdas. */
@Stable
class Nav(
    val playVideo: (video: VideoItem, queue: List<VideoItem>) -> Unit = { _, _ -> },
    val videoMenu: (VideoItem) -> Unit = {},
    val openChannel: (channelId: String) -> Unit = {},
    val openPlaylist: (id: String, title: String, fromGoogle: Boolean) -> Unit = { _, _, _ -> },
    val openLocalPlaylist: (Long) -> Unit = {},
    val openSearch: () -> Unit = {},
    val openSettings: () -> Unit = {},
    val openSignIn: () -> Unit = {},
    val openHistory: () -> Unit = {},
    val openChannels: () -> Unit = {},
    val openShorts: (videos: List<VideoItem>, index: Int) -> Unit = { _, _ -> },
    val back: () -> Unit = {},
)

val LocalNav = staticCompositionLocalOf { Nav() }

@Immutable
data class ListState<T>(
    val items: List<T> = emptyList(),
    val loading: Boolean = true,
    val refreshing: Boolean = false,
    val error: String? = null,
    val next: PageToken? = null,
    val loadingMore: Boolean = false,
)

fun Throwable.userMessage(): String = when (this) {
    is ReCaptchaException -> "YouTube is rate-limiting this connection. Wait a little and try again."
    is AgeRestrictedContentException -> "This video is age-restricted and can't be played without signing in to YouTube."
    is ContentNotAvailableException -> message?.takeIf { it.isNotBlank() } ?: "This content isn't available."
    is IOException -> "Couldn't reach YouTube. Check your connection and try again."
    else -> "Something went wrong while loading this."
}

/** Calls [onBottomReached] when the user scrolls within a few rows of the end. */
@Composable
fun LazyGridState.OnBottomReached(buffer: Int = 4, onBottomReached: () -> Unit) {
    val callback by rememberUpdatedState(onBottomReached)
    LaunchedEffect(this) {
        snapshotFlow {
            val last = layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1
            last >= 0 && last >= layoutInfo.totalItemsCount - 1 - buffer
        }.distinctUntilChanged().filter { it }.collect { callback() }
    }
}

@Composable
fun ErrorState(message: String, onRetry: () -> Unit, modifier: Modifier = Modifier) {
    EmptyState(Icons.Rounded.CloudOff, "Couldn't load", message, modifier) {
        PrimaryButton("Try again", onRetry, icon = Icons.Rounded.Refresh)
    }
}

/**
 * The feed layout shared by every tab: one column of large cards on phones, more columns as
 * the window widens. Handles loading skeletons, errors, paging and pull to refresh.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VideoGrid(
    state: ListState<VideoItem>,
    padding: PaddingValues,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    gridState: LazyGridState = rememberLazyGridState(),
    onLoadMore: () -> Unit = {},
    onRefresh: (() -> Unit)? = null,
    showAvatars: Boolean = true,
    empty: @Composable () -> Unit = {},
    header: LazyGridScope.() -> Unit = {},
) {
    val nav = LocalNav.current
    val colors = NeptubeTheme.colors
    val compact = isCompactWidth()
    gridState.OnBottomReached(onBottomReached = onLoadMore)

    val grid = @Composable {
        LazyVerticalGrid(
            // Phones get one column of full-bleed artwork; wider windows get a grid of cards.
            columns = if (compact) GridCells.Fixed(1) else GridCells.Adaptive(minSize = 320.dp),
            state = gridState,
            contentPadding = padding,
            verticalArrangement = Arrangement.spacedBy(if (compact) 20.dp else 24.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            header()
            when {
                state.loading && state.items.isEmpty() ->
                    items(6, contentType = { "skeleton" }) { VideoCardSkeleton(edgeToEdge = compact) }

                state.error != null && state.items.isEmpty() ->
                    item(span = { GridItemSpan(maxLineSpan) }) { ErrorState(state.error, onRetry) }

                state.items.isEmpty() ->
                    item(span = { GridItemSpan(maxLineSpan) }) { empty() }

                else -> {
                    items(state.items, key = { it.id }, contentType = { "video" }) { video ->
                        VideoCard(
                            video = video,
                            onClick = { nav.playVideo(video, emptyList()) },
                            onChannelClick = video.channelId?.let { id -> { nav.openChannel(id) } },
                            onMore = { nav.videoMenu(video) },
                            modifier = Modifier.animateItem(),
                            showAvatar = showAvatars,
                            edgeToEdge = compact,
                        )
                    }
                    if (state.loadingMore) {
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator(Modifier.size(28.dp), color = colors.primaryText, strokeWidth = 3.dp)
                            }
                        }
                    }
                }
            }
        }
    }

    if (onRefresh == null) {
        Box(modifier.fillMaxSize()) { grid() }
    } else {
        val refreshState = rememberPullToRefreshState()
        PullToRefreshBox(
            isRefreshing = state.refreshing,
            onRefresh = onRefresh,
            modifier = modifier.fillMaxSize(),
            state = refreshState,
            indicator = {
                PullToRefreshDefaults.Indicator(
                    state = refreshState,
                    isRefreshing = state.refreshing,
                    modifier = Modifier.align(Alignment.TopCenter).padding(top = padding.calculateTopPadding()),
                    containerColor = colors.surfaceHigh,
                    color = colors.primaryText,
                )
            },
        ) { grid() }
    }
}

/** True on phones held upright: the layouts there run edge to edge in a single column. */
@Composable
fun isCompactWidth(): Boolean {
    val widthPx = LocalWindowInfo.current.containerSize.width
    return with(LocalDensity.current) { widthPx.toDp() } < 600.dp
}

/** A header row that spans every column of the grid. */
fun LazyGridScope.fullWidth(key: Any? = null, content: @Composable () -> Unit) {
    item(key = key, span = { GridItemSpan(maxLineSpan) }, contentType = "header") { content() }
}
