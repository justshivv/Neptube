package app.neptube.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Subscriptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import app.neptube.data.LibraryRepository
import app.neptube.data.model.ChannelItem
import app.neptube.data.model.VideoItem
import app.neptube.ui.components.Avatar
import app.neptube.ui.components.EmptyState
import app.neptube.ui.components.GlassScaffold
import app.neptube.ui.components.PrimaryButton
import app.neptube.ui.components.QuietButton
import app.neptube.ui.components.ScreenTitle
import app.neptube.ui.components.SectionHeader
import app.neptube.ui.glass.GlassIconButton
import app.neptube.ui.theme.NeptubeTheme
import app.neptube.ui.theme.Type
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class SubscriptionsState(
    val channels: List<ChannelItem> = emptyList(),
    val feed: ListState<VideoItem> = ListState(),
)

class SubscriptionsViewModel(private val library: LibraryRepository) : ViewModel() {
    private val refreshing = MutableStateFlow(false)
    private val notice = MutableStateFlow<String?>(null)
    private val loaded = MutableStateFlow(false)

    val state: StateFlow<SubscriptionsState> =
        combine(library.subscriptions(), library.feed(), refreshing, notice, loaded) { channels, feed, refreshing, notice, loaded ->
            SubscriptionsState(
                channels = channels,
                feed = ListState(
                    items = feed,
                    // Until the first refresh finishes, an empty cache means "loading", not "nothing".
                    loading = feed.isEmpty() && channels.isNotEmpty() && !loaded,
                    refreshing = refreshing && feed.isNotEmpty(),
                    error = notice.takeIf { feed.isEmpty() },
                ),
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SubscriptionsState())

    init {
        refresh()
    }

    fun refresh() {
        if (refreshing.value) return
        viewModelScope.launch {
            val channelCount = library.subscriptions().first().size
            if (channelCount == 0) {
                loaded.value = true
                return@launch
            }
            refreshing.value = true
            val failed = runCatching { library.refreshFeed() }.getOrDefault(channelCount)
            notice.value = if (failed >= channelCount) "Couldn't reach YouTube. Check your connection and try again." else null
            refreshing.value = false
            loaded.value = true
        }
    }
}

@Composable
fun SubscriptionsRoute() {
    val container = LocalContainer.current
    val viewModel = viewModel { SubscriptionsViewModel(container.library) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    SubscriptionsScreen(state, viewModel::refresh)
}

@Composable
fun SubscriptionsScreen(state: SubscriptionsState, onRefresh: () -> Unit) {
    val nav = LocalNav.current
    GlassScaffold(
        topBar = { GlassIconButton(Icons.Rounded.Settings, "Settings", nav.openSettings, Modifier.align(Alignment.CenterEnd)) },
    ) { padding ->
        VideoGrid(
            state = if (state.channels.isEmpty()) state.feed.copy(loading = false, items = emptyList()) else state.feed,
            padding = padding,
            onRetry = onRefresh,
            onRefresh = if (state.channels.isEmpty()) null else onRefresh,
            empty = {
                if (state.channels.isEmpty()) {
                    EmptyState(
                        Icons.Rounded.Subscriptions,
                        "Subscribe to a few channels",
                        "Subscriptions are kept on this device. Find channels in search, or bring over the ones from your YouTube account in Settings.",
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            PrimaryButton("Find channels", nav.openSearch, icon = Icons.Rounded.Search)
                            QuietButton("Import from YouTube", nav.openSettings)
                        }
                    }
                } else {
                    EmptyState(
                        Icons.Rounded.Subscriptions,
                        "Nothing new yet",
                        "Your channels haven't posted recently. Pull down to check again.",
                    )
                }
            },
        ) {
            fullWidth("title") {
                Column {
                    ScreenTitle("Subscriptions")
                    if (state.channels.isNotEmpty()) {
                        SectionHeader(
                            "${state.channels.size} ${if (state.channels.size == 1) "channel" else "channels"}",
                            Modifier.padding(top = 8.dp),
                            actionLabel = "Manage",
                            onAction = nav.openChannels,
                        )
                        ChannelStrip(state.channels, nav.openChannel)
                    }
                }
            }
        }
    }
}

@Composable
private fun ChannelStrip(channels: List<ChannelItem>, onOpen: (String) -> Unit) {
    val colors = NeptubeTheme.colors
    LazyRow(contentPadding = PaddingValues(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        items(channels, key = { it.id }) { channel ->
            Column(
                Modifier.width(76.dp).clip(RoundedCornerShape(16.dp)).clickable { onOpen(channel.id) }.padding(vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Avatar(channel.avatarUrl, channel.name, size = 56.dp)
                Text(
                    channel.name,
                    Modifier.padding(top = 6.dp, start = 4.dp, end = 4.dp),
                    style = Type.Caption,
                    color = colors.muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

