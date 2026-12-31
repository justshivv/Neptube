package app.neptube.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.Sensors
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material.icons.rounded.VideocamOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import app.neptube.data.LibraryRepository
import app.neptube.data.model.ChannelDetails
import app.neptube.data.model.ChannelItem
import app.neptube.data.model.FeedEntry
import app.neptube.data.model.Paged
import app.neptube.data.model.PlaylistItem
import app.neptube.data.model.VideoItem
import app.neptube.data.youtube.YouTubeRepository
import app.neptube.ui.components.Avatar
import app.neptube.ui.components.EmptyState
import app.neptube.ui.components.LocalBottomChromeHeight
import app.neptube.ui.components.NetworkImage
import app.neptube.ui.components.PlaylistRow
import app.neptube.ui.components.SubscribeButton
import app.neptube.ui.components.VideoRow
import app.neptube.ui.components.VideoRowSkeleton
import app.neptube.ui.components.formatSubscribers
import app.neptube.ui.components.skeleton
import app.neptube.ui.theme.Motion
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

enum class ChannelSection(val label: String) { Videos("Videos"), Shorts("Shorts"), Live("Live"), Playlists("Playlists") }

data class ChannelState(
    val channel: ChannelItem? = null,
    val bannerUrl: String? = null,
    val videos: ListState<VideoItem> = ListState(),
    /** The tabs this channel has something under, in the order they are shown. */
    val sections: List<ChannelSection> = listOf(ChannelSection.Videos),
    val section: ChannelSection = ChannelSection.Videos,
    val shorts: ListState<VideoItem> = ListState(),
    val live: ListState<VideoItem> = ListState(),
    val playlists: ListState<PlaylistItem> = ListState(),
)

private fun ChannelState.videosOf(section: ChannelSection): ListState<VideoItem> = when (section) {
    ChannelSection.Shorts -> shorts
    ChannelSection.Live -> live
    else -> videos
}

private fun ChannelState.with(section: ChannelSection, list: ListState<VideoItem>): ChannelState = when (section) {
    ChannelSection.Shorts -> copy(shorts = list)
    ChannelSection.Live -> copy(live = list)
    else -> copy(videos = list)
}

class ChannelViewModel(
    private val channelId: String,
    private val youtube: YouTubeRepository,
    private val library: LibraryRepository,
) : ViewModel() {
    private val _state = MutableStateFlow(ChannelState())
    val state: StateFlow<ChannelState> = _state.asStateFlow()

    private var details: ChannelDetails? = null
    private val requested = mutableSetOf<ChannelSection>()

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
                requested.clear()
                // A channel that only posts Shorts has nothing under Videos, so that tab is left
                // out and the page opens on the first tab that has something.
                val sections = buildList {
                    if (details.videos.items.isNotEmpty()) add(ChannelSection.Videos)
                    if (details.hasShorts) add(ChannelSection.Shorts)
                    if (details.hasLive) add(ChannelSection.Live)
                    if (details.hasPlaylists) add(ChannelSection.Playlists)
                }.ifEmpty { listOf(ChannelSection.Videos) }
                _state.value = ChannelState(
                    channel = details.channel,
                    bannerUrl = details.bannerUrl,
                    videos = ListState(items = details.videos.items, loading = false, next = details.videos.next),
                    sections = sections,
                    section = sections.first(),
                )
                if (sections.first() != ChannelSection.Videos) loadSection(sections.first())
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (failure: Exception) {
                _state.update { it.copy(videos = ListState(loading = false, error = failure.userMessage())) }
            }
        }
    }

    fun select(section: ChannelSection) {
        _state.update { it.copy(section = section) }
        if (section != ChannelSection.Videos && section !in requested) loadSection(section)
    }

    /** Loads a tab from the start. Also what Retry does. */
    fun loadSection(section: ChannelSection) {
        val details = details
        if (section == ChannelSection.Videos || details == null) return load()
        requested += section
        if (section == ChannelSection.Playlists) {
            _state.update { it.copy(playlists = ListState(loading = true)) }
            viewModelScope.launch {
                try {
                    val page = youtube.channelPlaylists(details)
                    _state.update { it.copy(playlists = ListState(items = page.items.playlists(), loading = false, next = page.next)) }
                } catch (cancel: CancellationException) {
                    throw cancel
                } catch (failure: Exception) {
                    _state.update { it.copy(playlists = ListState(loading = false, error = failure.userMessage())) }
                }
            }
            return
        }
        _state.update { it.with(section, ListState(loading = true)) }
        viewModelScope.launch {
            try {
                val page = when (section) {
                    ChannelSection.Shorts -> youtube.channelShorts(details)
                    else -> youtube.channelLive(details).let { Paged(it.items.mapNotNull { entry -> (entry as? FeedEntry.Video)?.video }, it.next) }
                }
                _state.update { it.with(section, ListState(items = page.items, loading = false, next = page.next)) }
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (failure: Exception) {
                _state.update { it.with(section, ListState(loading = false, error = failure.userMessage())) }
            }
        }
    }

    fun loadMore(section: ChannelSection) {
        if (section == ChannelSection.Playlists) return loadMorePlaylists()
        val list = _state.value.videosOf(section)
        val token = list.next ?: return
        if (list.loadingMore || list.loading) return
        _state.update { it.with(section, it.videosOf(section).copy(loadingMore = true)) }
        viewModelScope.launch {
            try {
                val page = youtube.moreVideos(token)
                val channel = _state.value.channel
                val items = if (section != ChannelSection.Shorts) page.items else page.items.map {
                    it.copy(isShort = true, channelId = channelId, channelName = it.channelName.ifBlank { channel?.name.orEmpty() })
                }
                _state.update {
                    val current = it.videosOf(section)
                    it.with(section, current.copy(items = (current.items + items).distinctBy(VideoItem::id), next = page.next, loadingMore = false))
                }
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Exception) {
                _state.update { it.with(section, it.videosOf(section).copy(loadingMore = false, next = null)) }
            }
        }
    }

    private fun loadMorePlaylists() {
        val list = _state.value.playlists
        val token = list.next ?: return
        if (list.loadingMore || list.loading) return
        _state.update { it.copy(playlists = it.playlists.copy(loadingMore = true)) }
        viewModelScope.launch {
            try {
                val page = youtube.more(token)
                _state.update {
                    it.copy(
                        playlists = it.playlists.copy(
                            items = (it.playlists.items + page.items.playlists()).distinctBy(PlaylistItem::id),
                            next = page.next,
                            loadingMore = false,
                        ),
                    )
                }
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Exception) {
                _state.update { it.copy(playlists = it.playlists.copy(loadingMore = false, next = null)) }
            }
        }
    }

    private fun List<FeedEntry>.playlists() = mapNotNull { (it as? FeedEntry.Playlist)?.playlist }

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
    ChannelScreen(state, subscribed, viewModel::toggleSubscription, viewModel::loadSection, viewModel::loadMore, viewModel::select)
}

private val ContentWidth = Modifier.widthIn(max = 760.dp)

@Composable
fun ChannelScreen(
    state: ChannelState,
    subscribed: Boolean,
    onToggleSubscription: () -> Unit,
    onRetry: (ChannelSection) -> Unit,
    onLoadMore: (ChannelSection) -> Unit,
    onSelectSection: (ChannelSection) -> Unit = {},
) {
    val nav = LocalNav.current
    val colors = NeptubeTheme.colors
    val listState = rememberLazyListState()
    // Once the header has scrolled away, the bar carries the channel's name.
    val pastHeader by remember { derivedStateOf { listState.firstVisibleItemIndex > 0 } }
    val section = state.section
    listState.OnBottomReached { onLoadMore(section) }
    // A tab chosen while scrolled down starts at its own top, right under the pinned tabs.
    LaunchedEffect(section) { if (listState.firstVisibleItemIndex > 0) listState.scrollToItem(1) }

    Column(Modifier.fillMaxSize().background(colors.background)) {
        ChannelBar(state.channel?.name.orEmpty(), pastHeader, nav.back)
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            val shortColumns = (maxWidth.coerceAtMost(760.dp) / 124.dp).toInt().coerceIn(3, 6)
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = LocalBottomChromeHeight.current + 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                item("header") { ChannelHeader(state, subscribed, onToggleSubscription) }
                stickyHeader("tabs") {
                    if (state.sections.size > 1) SectionTabs(state.sections, section, onSelectSection) else Spacer(Modifier.height(1.dp))
                }
                when (section) {
                    ChannelSection.Shorts -> shortRows(state.shorts, shortColumns) { onRetry(section) }
                    ChannelSection.Playlists -> playlistRows(state.playlists) { onRetry(section) }
                    else -> videoRows(section, state.videosOf(section)) { onRetry(section) }
                }
            }
        }
    }
}

/** Calls [onBottomReached] when the list is scrolled to within [buffer] rows of its end. */
@Composable
private fun LazyListState.OnBottomReached(buffer: Int = 4, onBottomReached: () -> Unit) {
    val callback by rememberUpdatedState(onBottomReached)
    val reached by remember {
        derivedStateOf {
            val last = layoutInfo.visibleItemsInfo.lastOrNull() ?: return@derivedStateOf -1
            if (last.index >= layoutInfo.totalItemsCount - 1 - buffer) layoutInfo.totalItemsCount else -1
        }
    }
    // Keyed on the row count, so it fires again after each page that still leaves the end in view.
    LaunchedEffect(reached) { if (reached > 0) callback() }
}

/** Back, and the channel's name once the header is out of view. */
@Composable
private fun ChannelBar(name: String, showName: Boolean, onBack: () -> Unit) {
    val colors = NeptubeTheme.colors
    Row(Modifier.fillMaxWidth().statusBarsPadding().height(56.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back", tint = colors.ink)
        }
        AnimatedVisibility(
            showName && name.isNotEmpty(),
            enter = fadeIn(Motion.standard()) + slideInVertically(Motion.standard()) { it / 3 },
            exit = fadeOut(Motion.standard(Motion.Quick)),
        ) {
            Text(name, Modifier.padding(start = 8.dp, end = 16.dp), style = Type.Section, color = colors.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun ChannelHeader(state: ChannelState, subscribed: Boolean, onToggleSubscription: () -> Unit) {
    val colors = NeptubeTheme.colors
    val channel = state.channel
    Column(ContentWidth.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 12.dp)) {
        if (state.bannerUrl != null) {
            NetworkImage(state.bannerUrl, null, Modifier.fillMaxWidth().aspectRatio(3.6f), RoundedCornerShape(18.dp))
            Spacer(Modifier.height(16.dp))
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (channel == null) {
                Box(Modifier.size(76.dp).skeleton(CircleShape))
                Spacer(Modifier.width(16.dp))
                Column {
                    Box(Modifier.width(180.dp).height(22.dp).skeleton())
                    Spacer(Modifier.height(8.dp))
                    Box(Modifier.width(110.dp).height(14.dp).skeleton())
                }
            } else {
                Avatar(channel.avatarUrl, channel.name, size = 76.dp)
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(channel.name, Modifier.weight(1f, fill = false), style = Type.Title, color = colors.ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        if (channel.verified) {
                            Icon(Icons.Rounded.Verified, "Verified", Modifier.padding(start = 6.dp).size(18.dp), tint = colors.muted)
                        }
                    }
                    val subs = formatSubscribers(channel.subscriberCount)
                    if (subs.isNotEmpty()) Text(subs, Modifier.padding(top = 4.dp), style = Type.Body, color = colors.muted)
                }
            }
        }
        if (channel != null) {
            channel.description?.takeIf { it.isNotBlank() }?.let { About(it) }
            SubscribeButton(subscribed, onToggleSubscription, Modifier.padding(top = 16.dp).fillMaxWidth().defaultMinSize(minHeight = 46.dp))
        }
    }
}

/** The channel's own description: two lines, opened in place when there is more. */
@Composable
private fun About(text: String) {
    val colors = NeptubeTheme.colors
    var expanded by rememberSaveable { mutableStateOf(false) }
    var overflows by remember { mutableStateOf(false) }
    val interaction = remember { MutableInteractionSource() }
    Column(
        Modifier
            .padding(top = 14.dp)
            .fillMaxWidth()
            .clickable(interaction, indication = null, enabled = overflows || expanded, onClickLabel = if (expanded) "Show less" else "Show more") { expanded = !expanded }
            .animateContentSize(Motion.settle()),
    ) {
        Text(
            text,
            style = Type.Body,
            color = colors.muted,
            maxLines = if (expanded) Int.MAX_VALUE else 2,
            overflow = TextOverflow.Ellipsis,
            onTextLayout = { if (!expanded) overflows = it.hasVisualOverflow },
        )
        if (overflows || expanded) {
            Text(if (expanded) "Show less" else "More", Modifier.padding(top = 6.dp), style = Type.BodyStrong, color = colors.ink)
        }
    }
}

/** The channel's tabs. They stay pinned under the bar while the list scrolls. */
@Composable
private fun SectionTabs(sections: List<ChannelSection>, selected: ChannelSection, onSelect: (ChannelSection) -> Unit) {
    val colors = NeptubeTheme.colors
    Column(Modifier.fillMaxWidth().background(colors.background), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(ContentWidth.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 4.dp).selectableGroup()) {
            sections.forEach { section ->
                val active = section == selected
                val mark by animateFloatAsState(if (active) 1f else 0f, Motion.settle(), label = "tabMark")
                val ink by animateColorAsState(if (active) colors.ink else colors.muted, Motion.standard(), label = "tabInk")
                Column(
                    Modifier
                        .selectable(active, role = Role.Tab, onClick = { onSelect(section) })
                        .padding(horizontal = 12.dp)
                        .width(IntrinsicSize.Max),
                ) {
                    Box(Modifier.fillMaxWidth().height(46.dp), contentAlignment = Alignment.Center) {
                        Text(section.label, style = Type.Headline, color = ink, maxLines = 1)
                    }
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(3.dp)
                            .graphicsLayer {
                                scaleX = mark
                                alpha = mark
                            }
                            .clip(RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp))
                            .background(colors.ink),
                    )
                }
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(colors.hairline))
    }
}

@Composable
private fun LoadingMore() {
    Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(Modifier.size(28.dp), color = NeptubeTheme.colors.primaryText, strokeWidth = 3.dp)
    }
}

private fun LazyListScope.videoRows(section: ChannelSection, list: ListState<VideoItem>, onRetry: () -> Unit) {
    item("$section-top") { Spacer(Modifier.height(8.dp)) }
    when {
        list.loading && list.items.isEmpty() -> items(6, key = { "$section-skeleton-$it" }, contentType = { "skeleton" }) { VideoRowSkeleton(ContentWidth) }

        list.error != null && list.items.isEmpty() -> item("$section-error") { ErrorState(list.error, onRetry) }

        list.items.isEmpty() -> item("$section-empty") {
            if (section == ChannelSection.Live) EmptyState(Icons.Rounded.Sensors, "No live streams", "This channel hasn't streamed anything yet.")
            else EmptyState(Icons.Rounded.VideocamOff, "No videos yet", "This channel hasn't published any videos.")
        }

        else -> {
            items(list.items, key = { "$section:${it.id}" }, contentType = { "video" }) { video ->
                val nav = LocalNav.current
                // Every row is this channel's, so its name is left out.
                VideoRow(video, { nav.playVideo(video, emptyList()) }, { nav.videoMenu(video) }, ContentWidth.animateItem(), showChannel = false)
            }
            if (list.loadingMore) item("$section-more") { LoadingMore() }
        }
    }
}

private fun LazyListScope.shortRows(list: ListState<VideoItem>, columns: Int, onRetry: () -> Unit) {
    val rowModifier = ContentWidth.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)
    item("shorts-top") { Spacer(Modifier.height(10.dp)) }
    when {
        list.loading && list.items.isEmpty() -> items(3, key = { "shorts-skeleton-$it" }, contentType = { "skeleton" }) {
            Row(rowModifier, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                repeat(columns) { Box(Modifier.weight(1f).aspectRatio(9f / 16f).skeleton(RoundedCornerShape(14.dp))) }
            }
        }

        list.error != null && list.items.isEmpty() -> item("shorts-error") { ErrorState(list.error, onRetry) }

        list.items.isEmpty() -> item("shorts-empty") {
            EmptyState(Icons.Rounded.VideocamOff, "No Shorts yet", "This channel hasn't published any Shorts.")
        }

        else -> {
            itemsIndexed(list.items.chunked(columns), key = { _, row -> "shorts:${row.first().id}" }, contentType = { _, _ -> "shorts" }) { rowIndex, row ->
                val nav = LocalNav.current
                Row(rowModifier, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEachIndexed { column, video ->
                        ShortTile(video, { nav.openShorts(list.items, rowIndex * columns + column) }, Modifier.weight(1f))
                    }
                    repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
            if (list.loadingMore) item("shorts-more") { LoadingMore() }
        }
    }
}

private fun LazyListScope.playlistRows(list: ListState<PlaylistItem>, onRetry: () -> Unit) {
    item("playlists-top") { Spacer(Modifier.height(8.dp)) }
    when {
        list.loading && list.items.isEmpty() -> items(5, key = { "playlists-skeleton-$it" }, contentType = { "skeleton" }) { VideoRowSkeleton(ContentWidth) }

        list.error != null && list.items.isEmpty() -> item("playlists-error") { ErrorState(list.error, onRetry) }

        list.items.isEmpty() -> item("playlists-empty") {
            EmptyState(Icons.AutoMirrored.Rounded.PlaylistPlay, "No playlists", "This channel hasn't made any playlists.")
        }

        else -> {
            items(list.items, key = { "playlist:${it.id}" }, contentType = { "playlist" }) { playlist ->
                val nav = LocalNav.current
                PlaylistRow(playlist, { nav.openPlaylist(playlist.id, playlist.title, false) }, ContentWidth.animateItem())
            }
            if (list.loadingMore) item("playlists-more") { LoadingMore() }
        }
    }
}
