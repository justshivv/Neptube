package app.neptube.ui.screens

import app.neptube.ui.components.ChipRow
import app.neptube.data.model.ChannelDetails
import androidx.compose.ui.layout.layout
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material.icons.rounded.VideocamOff
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import app.neptube.data.LibraryRepository
import app.neptube.data.model.ChannelItem
import app.neptube.data.model.VideoItem
import app.neptube.data.youtube.YouTubeRepository
import app.neptube.ui.components.Avatar
import app.neptube.ui.components.DetailTopBar
import app.neptube.ui.components.EmptyState
import app.neptube.ui.components.GlassScaffold
import app.neptube.ui.components.NetworkImage
import app.neptube.ui.components.SubscribeButton
import app.neptube.ui.components.formatSubscribers
import app.neptube.ui.components.skeleton
import app.neptube.ui.theme.NeptubeTheme
import app.neptube.ui.theme.Type
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class ChannelSection(val label: String) { Videos("Videos"), Shorts("Shorts") }

data class ChannelState(
    val channel: ChannelItem? = null,
    val bannerUrl: String? = null,
    val videos: ListState<VideoItem> = ListState(),
    val hasShorts: Boolean = false,
    val section: ChannelSection = ChannelSection.Videos,
    val shorts: ListState<VideoItem> = ListState(),
)

class ChannelViewModel(
    private val channelId: String,
    private val youtube: YouTubeRepository,
    private val library: LibraryRepository,
) : ViewModel() {
    private val _state = MutableStateFlow(ChannelState())
    val state: StateFlow<ChannelState> = _state.asStateFlow()

    private var details: ChannelDetails? = null
    private var shortsRequested = false

    val subscribed: StateFlow<Boolean> =
        library.isSubscribed(channelId).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    init {
        load()
    }

    fun load() {
        _state.update { it.copy(videos = ListState(loading = true)) }
        viewModelScope.launch {
            try {
                val details = youtube.channel(channelId)
                this@ChannelViewModel.details = details
                shortsRequested = false
                _state.value = ChannelState(
                    channel = details.channel,
                    bannerUrl = details.bannerUrl,
                    videos = ListState(items = details.videos.items, loading = false, next = details.videos.next),
                    hasShorts = details.hasShorts,
                )
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (failure: Exception) {
                _state.update { it.copy(videos = ListState(loading = false, error = failure.userMessage())) }
            }
        }
    }

    fun select(section: ChannelSection) {
        _state.update { it.copy(section = section) }
        if (section == ChannelSection.Shorts && !shortsRequested) loadShorts()
    }

    fun loadShorts() {
        val details = details ?: return
        shortsRequested = true
        _state.update { it.copy(shorts = ListState(loading = true)) }
        viewModelScope.launch {
            try {
                val page = youtube.channelShorts(details)
                _state.update { it.copy(shorts = ListState(items = page.items, loading = false, next = page.next)) }
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (failure: Exception) {
                _state.update { it.copy(shorts = ListState(loading = false, error = failure.userMessage())) }
            }
        }
    }

    fun loadMoreShorts() {
        val shorts = _state.value.shorts
        val token = shorts.next ?: return
        if (shorts.loadingMore || shorts.loading) return
        _state.update { it.copy(shorts = it.shorts.copy(loadingMore = true)) }
        viewModelScope.launch {
            try {
                val page = youtube.moreVideos(token)
                val channel = _state.value.channel
                val items = page.items.map { it.copy(isShort = true, channelId = channelId, channelName = it.channelName.ifBlank { channel?.name.orEmpty() }) }
                _state.update {
                    it.copy(shorts = it.shorts.copy(items = (it.shorts.items + items).distinctBy(VideoItem::id), next = page.next, loadingMore = false))
                }
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Exception) {
                _state.update { it.copy(shorts = it.shorts.copy(loadingMore = false, next = null)) }
            }
        }
    }

    fun loadMore() {
        val videos = _state.value.videos
        val token = videos.next ?: return
        if (videos.loadingMore || videos.loading) return
        _state.update { it.copy(videos = it.videos.copy(loadingMore = true)) }
        viewModelScope.launch {
            try {
                val page = youtube.moreVideos(token)
                _state.update {
                    it.copy(videos = it.videos.copy(items = (it.videos.items + page.items).distinctBy(VideoItem::id), next = page.next, loadingMore = false))
                }
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Exception) {
                _state.update { it.copy(videos = it.videos.copy(loadingMore = false, next = null)) }
            }
        }
    }

    fun toggleSubscription() {
        val channel = _state.value.channel ?: return
        viewModelScope.launch {
            // Store under the id this screen was opened with, so the two always agree.
            if (library.isSubscribed(channelId).first()) library.unsubscribe(channelId)
            else library.subscribe(channel.copy(id = channelId))
        }
    }
}

@Composable
fun ChannelRoute(channelId: String) {
    val container = LocalContainer.current
    val viewModel = viewModel(key = "channel:$channelId") { ChannelViewModel(channelId, container.youtube, container.library) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val subscribed by viewModel.subscribed.collectAsStateWithLifecycle()
    ChannelScreen(
        state, subscribed, viewModel::toggleSubscription, viewModel::load, viewModel::loadMore,
        onSelectSection = viewModel::select,
        onRetryShorts = viewModel::loadShorts,
        onLoadMoreShorts = viewModel::loadMoreShorts,
    )
}

@Composable
fun ChannelScreen(
    state: ChannelState,
    subscribed: Boolean,
    onToggleSubscription: () -> Unit,
    onRetry: () -> Unit,
    onLoadMore: () -> Unit,
    onSelectSection: (ChannelSection) -> Unit = {},
    onRetryShorts: () -> Unit = {},
    onLoadMoreShorts: () -> Unit = {},
) {
    val nav = LocalNav.current
    val header: @Composable () -> Unit = {
        Column {
            ChannelHeader(state, subscribed, onToggleSubscription)
            if (state.hasShorts) {
                ChipRow(ChannelSection.entries, state.section, { it.label }, onSelectSection, Modifier.padding(top = 20.dp))
            }
        }
    }
    GlassScaffold(topBar = { DetailTopBar(nav.back) }) { padding ->
        if (state.section == ChannelSection.Shorts) {
            ShortsGrid(
                state = state.shorts,
                padding = padding,
                onOpen = { index -> nav.openShorts(state.shorts.items, index) },
                onRetry = onRetryShorts,
                onLoadMore = onLoadMoreShorts,
            ) {
                // The grid is inset; the header runs edge to edge like everywhere else.
                fullWidth("header") {
                    Box(Modifier.layout { measurable, constraints ->
                        val bleed = 16.dp.roundToPx()
                        val placeable = measurable.measure(constraints.copy(maxWidth = constraints.maxWidth + bleed * 2, minWidth = 0))
                        layout(constraints.maxWidth, placeable.height + 8.dp.roundToPx()) { placeable.place(-bleed, 0) }
                    }) { header() }
                }
            }
        } else {
            VideoGrid(
                state = state.videos,
                padding = padding,
                onRetry = onRetry,
                onLoadMore = onLoadMore,
                showAvatars = false,
                empty = { EmptyState(Icons.Rounded.VideocamOff, "No videos yet", "This channel hasn't published any videos.") },
            ) {
                fullWidth("header") { header() }
            }
        }
    }
}

@Composable
private fun ChannelHeader(state: ChannelState, subscribed: Boolean, onToggleSubscription: () -> Unit) {
    val colors = NeptubeTheme.colors
    val channel = state.channel
    Column(Modifier.padding(horizontal = 16.dp)) {
        if (state.bannerUrl != null) {
            NetworkImage(state.bannerUrl, null, Modifier.fillMaxWidth().aspectRatio(3.2f), RoundedCornerShape(20.dp))
            Spacer(Modifier.height(16.dp))
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (channel == null) {
                Box(Modifier.size(72.dp).skeleton(androidx.compose.foundation.shape.CircleShape))
                Spacer(Modifier.width(16.dp))
                Column {
                    Box(Modifier.width(180.dp).height(22.dp).skeleton())
                    Spacer(Modifier.height(8.dp))
                    Box(Modifier.width(110.dp).height(14.dp).skeleton())
                }
            } else {
                Avatar(channel.avatarUrl, channel.name, size = 72.dp)
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(channel.name, Modifier.weight(1f, fill = false), style = Type.Title, color = colors.ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        if (channel.verified) {
                            Icon(Icons.Rounded.Verified, "Verified", Modifier.padding(start = 6.dp).size(18.dp), tint = colors.muted)
                        }
                    }
                    val subs = formatSubscribers(channel.subscriberCount)
                    if (subs.isNotEmpty()) Text(subs, Modifier.padding(top = 2.dp), style = Type.Label, color = colors.muted)
                }
            }
        }
        if (channel != null) {
            Spacer(Modifier.height(16.dp))
            SubscribeButton(subscribed, onToggleSubscription)
            channel.description?.takeIf { it.isNotBlank() }?.let {
                Text(it, Modifier.padding(top = 16.dp), style = Type.Body, color = colors.muted, maxLines = 3, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}
