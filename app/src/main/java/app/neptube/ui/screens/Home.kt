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
import app.neptube.data.google.GoogleAccount
import app.neptube.data.google.GoogleAuthException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** The signed-in home feed. Only offered while an account is connected. */
val ForYouTopic = DiscoverTopic("for-you", "For you", null, "")

class HomeViewModel(
    private val youtube: YouTubeRepository,
    private val google: GoogleAccount,
    signedIn: Flow<Boolean>,
) : ViewModel() {
    private val cache = mutableMapOf<String, ListState<VideoItem>>()
    private var job: Job? = null
    private var forYouNext: String? = null

    private val _topics = MutableStateFlow(DiscoverTopics)
    val topics: StateFlow<List<DiscoverTopic>> = _topics.asStateFlow()

    private val _topic = MutableStateFlow(DiscoverTopics.first())
    val topic: StateFlow<DiscoverTopic> = _topic.asStateFlow()

    private val _state = MutableStateFlow(ListState<VideoItem>())
    val state: StateFlow<ListState<VideoItem>> = _state.asStateFlow()

    init {
        load(refresh = false)
        viewModelScope.launch {
            signedIn.distinctUntilChanged().collect { on ->
                _topics.value = if (on) listOf(ForYouTopic) + DiscoverTopics else DiscoverTopics
                when {
                    // Signing in puts the personal feed first; signing out takes it away.
                    on -> select(ForYouTopic)
                    _topic.value == ForYouTopic -> {
                        cache.remove(ForYouTopic.id)
                        select(DiscoverTopics.first())
                    }
                }
            }
        }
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
        if (current.loadingMore || current.loading) return
        val forYou = _topic.value == ForYouTopic
        val token = current.next
        val continuation = forYouNext
        if (if (forYou) continuation == null else token == null) return
        _state.update { it.copy(loadingMore = true) }
        job = viewModelScope.launch {
            try {
                if (forYou) {
                    val page = google.homeFeed(continuation)
                    forYouNext = page.continuation
                    _state.update { state -> state.copy(items = (state.items + page.videos).distinctBy { it.id }, loadingMore = false) }
                    return@launch
                }
                val page = youtube.moreVideos(token!!)
                _state.update { state ->
                    state.copy(items = (state.items + page.items).distinctBy { it.id }, next = page.next, loadingMore = false)
                }
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Exception) {
                // Leave what is already on screen and stop paging; pulling to refresh starts over.
                if (forYou) forYouNext = null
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
                if (topic == ForYouTopic) {
                    val page = google.homeFeed()
                    forYouNext = page.continuation
                    _state.value = ListState(items = page.videos, loading = false)
                    return@launch
                }
                val page = youtube.discover(topic)
                _state.value = ListState(items = page.items, loading = false, next = page.next)
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (failure: Exception) {
                val message = (failure as? GoogleAuthException)?.message ?: failure.userMessage()
                _state.update { it.copy(loading = false, refreshing = false, error = message) }
            }
        }
    }
}

@Composable
fun HomeRoute() {
    val container = LocalContainer.current
    val viewModel = viewModel { HomeViewModel(container.youtube, container.google, container.settings.googleProfile.map { it != null }) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val topic by viewModel.topic.collectAsStateWithLifecycle()
    val topics by viewModel.topics.collectAsStateWithLifecycle()
    HomeScreen(state, topic, topics, viewModel::select, viewModel::refresh, viewModel::retry, viewModel::loadMore)
}

@Composable
fun HomeScreen(
    state: ListState<VideoItem>,
    topic: DiscoverTopic,
    topics: List<DiscoverTopic>,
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
                    ScreenTitle(if (topic == ForYouTopic) "For you" else "Discover")
                    ChipRow(topics, topic, { it.label }, onSelectTopic, Modifier.padding(top = 16.dp))
                }
            }
        }
    }
}
