package app.neptube.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import app.neptube.data.model.DiscoverTopic
import app.neptube.data.model.DiscoverTopics
import app.neptube.data.model.VideoItem
import app.neptube.data.youtube.YouTubeRepository
import app.neptube.ui.components.ChipRow
import app.neptube.ui.components.GlassScaffold
import app.neptube.ui.components.ScreenTitle
import app.neptube.ui.glass.GlassIconButton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class HomeViewModel(private val youtube: YouTubeRepository) : ViewModel() {
    private val cache = mutableMapOf<String, ListState<VideoItem>>()
    private var job: Job? = null

    private val _topic = MutableStateFlow(DiscoverTopics.first())
    val topic: StateFlow<DiscoverTopic> = _topic.asStateFlow()

    private val _state = MutableStateFlow(ListState<VideoItem>())
    val state: StateFlow<ListState<VideoItem>> = _state.asStateFlow()

    init {
        load(refresh = false)
    }

    fun select(topic: DiscoverTopic) {
        if (topic == _topic.value) return
        cache[_topic.value.id] = _state.value
        _topic.value = topic
        val cached = cache[topic.id]
        if (cached != null && cached.items.isNotEmpty()) {
            job?.cancel()
            _state.value = cached.copy(loading = false, refreshing = false, loadingMore = false)
        } else {
            load(refresh = false)
        }
    }

    fun refresh() = load(refresh = true)

    fun retry() = load(refresh = false)

    fun loadMore() {
        val current = _state.value
        val token = current.next ?: return
        if (current.loadingMore || current.loading) return
        _state.update { it.copy(loadingMore = true) }
        job = viewModelScope.launch {
            try {
                val page = youtube.moreVideos(token)
                _state.update { state ->
                    state.copy(items = (state.items + page.items).distinctBy { it.id }, next = page.next, loadingMore = false)
                }
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Exception) {
                // Leave what is already on screen and stop paging; pulling to refresh starts over.
                _state.update { it.copy(loadingMore = false, next = null) }
            }
        }
    }

    private fun load(refresh: Boolean) {
        job?.cancel()
        val topic = _topic.value
        _state.update {
            if (refresh) it.copy(refreshing = true, error = null) else ListState(loading = true)
        }
        job = viewModelScope.launch {
            try {
                val page = youtube.discover(topic)
                _state.value = ListState(items = page.items, loading = false, next = page.next)
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (failure: Exception) {
                _state.update { it.copy(loading = false, refreshing = false, error = failure.userMessage()) }
            }
        }
    }
}

@Composable
fun HomeRoute() {
    val container = LocalContainer.current
    val viewModel = viewModel { HomeViewModel(container.youtube) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val topic by viewModel.topic.collectAsStateWithLifecycle()
    HomeScreen(state, topic, viewModel::select, viewModel::refresh, viewModel::retry, viewModel::loadMore)
}

@Composable
fun HomeScreen(
    state: ListState<VideoItem>,
    topic: DiscoverTopic,
    onSelectTopic: (DiscoverTopic) -> Unit,
    onRefresh: () -> Unit,
    onRetry: () -> Unit,
    onLoadMore: () -> Unit,
) {
    val nav = LocalNav.current
    val gridState = rememberLazyGridState()
    LaunchedEffect(topic) { gridState.scrollToItem(0) }

    GlassScaffold(
        topBar = { GlassIconButton(Icons.Rounded.Settings, "Settings", nav.openSettings, Modifier.align(Alignment.CenterEnd)) },
    ) { padding ->
        VideoGrid(
            state = state,
            padding = padding,
            onRetry = onRetry,
            gridState = gridState,
            onLoadMore = onLoadMore,
            onRefresh = onRefresh,
        ) {
            fullWidth("title") {
                Column {
                    ScreenTitle("Discover")
                    ChipRow(DiscoverTopics, topic, { it.label }, onSelectTopic, Modifier.padding(top = 16.dp))
                }
            }
        }
    }
}
