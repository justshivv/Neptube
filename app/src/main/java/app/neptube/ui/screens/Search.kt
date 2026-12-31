package app.neptube.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.NorthWest
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import app.neptube.data.LibraryRepository
import app.neptube.data.model.FeedEntry
import app.neptube.data.youtube.SearchFilter
import app.neptube.data.youtube.YouTubeRepository
import app.neptube.ui.components.ChannelRow
import app.neptube.ui.components.ChipRow
import app.neptube.ui.components.EmptyState
import app.neptube.ui.components.GlassScaffold
import app.neptube.ui.components.PlaylistRow
import app.neptube.ui.components.TopBarHeight
import app.neptube.ui.components.VideoCard
import app.neptube.ui.components.VideoRowSkeleton
import app.neptube.ui.glass.GlassIconButton
import app.neptube.ui.glass.GlassSurface
import app.neptube.ui.theme.NeptubeTheme
import app.neptube.ui.theme.Type
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SearchState(
    val text: String = "",
    /** The query whose results are showing, or null while the user is still typing. */
    val submitted: String? = null,
    val filter: SearchFilter = SearchFilter.All,
    val results: ListState<FeedEntry> = ListState(loading = false),
)

@OptIn(FlowPreview::class, kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class SearchViewModel(
    private val youtube: YouTubeRepository,
    private val library: LibraryRepository,
) : ViewModel() {
    private val _state = MutableStateFlow(SearchState())
    val state: StateFlow<SearchState> = _state.asStateFlow()
    private var job: Job? = null

    private val typed = MutableStateFlow("")

    val suggestions: StateFlow<List<String>> = typed
        .debounce(180)
        .distinctUntilChanged()
        .mapLatest { youtube.suggestions(it.trim()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val recent: StateFlow<List<String>> =
        library.recentSearches().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun onTextChange(text: String) {
        typed.value = text
        _state.update { it.copy(text = text, submitted = null) }
    }

    fun submit(query: String = _state.value.text) {
        val clean = query.trim()
        if (clean.isEmpty()) return
        typed.value = clean
        _state.update { it.copy(text = clean, submitted = clean) }
        viewModelScope.launch { library.recordSearch(clean) }
        load()
    }

    fun setFilter(filter: SearchFilter) {
        if (filter == _state.value.filter) return
        _state.update { it.copy(filter = filter) }
        if (_state.value.submitted != null) load()
    }

    fun retry() = load()

    fun removeRecent(query: String) {
        viewModelScope.launch { library.removeSearch(query) }
    }

    fun loadMore() {
        val results = _state.value.results
        val token = results.next ?: return
        if (results.loadingMore || results.loading) return
        _state.update { it.copy(results = it.results.copy(loadingMore = true)) }
        job = viewModelScope.launch {
            try {
                val page = youtube.more(token)
                _state.update {
                    it.copy(results = it.results.copy(items = (it.results.items + page.items).distinctBy(FeedEntry::key), next = page.next, loadingMore = false))
                }
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Exception) {
                _state.update { it.copy(results = it.results.copy(loadingMore = false, next = null)) }
            }
        }
    }

    private fun load() {
        val query = _state.value.submitted ?: return
        val filter = _state.value.filter
        job?.cancel()
        _state.update { it.copy(results = ListState(loading = true)) }
        job = viewModelScope.launch {
            try {
                val page = youtube.search(query, filter)
                _state.update { it.copy(results = ListState(items = page.items, loading = false, next = page.next)) }
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (failure: Exception) {
                _state.update { it.copy(results = ListState(loading = false, error = failure.userMessage())) }
            }
        }
    }
}

@Composable
fun SearchRoute() {
    val container = LocalContainer.current
    val viewModel = viewModel { SearchViewModel(container.youtube, container.library) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val suggestions by viewModel.suggestions.collectAsStateWithLifecycle()
    val recent by viewModel.recent.collectAsStateWithLifecycle()
    SearchScreen(
        state = state,
        suggestions = suggestions,
        recent = recent,
        onTextChange = viewModel::onTextChange,
        onSubmit = viewModel::submit,
        onFilter = viewModel::setFilter,
        onRetry = viewModel::retry,
        onLoadMore = viewModel::loadMore,
        onRemoveRecent = viewModel::removeRecent,
    )
}

@Composable
fun SearchScreen(
    state: SearchState,
    suggestions: List<String>,
    recent: List<String>,
    onTextChange: (String) -> Unit,
    onSubmit: (String) -> Unit,
    onFilter: (SearchFilter) -> Unit,
    onRetry: () -> Unit,
    onLoadMore: () -> Unit,
    onRemoveRecent: (String) -> Unit,
    autoFocus: Boolean = true,
) {
    val nav = LocalNav.current
    val colors = NeptubeTheme.colors
    val focusManager = LocalFocusManager.current
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) { if (autoFocus && state.submitted == null) focusRequester.requestFocus() }

    val submit: (String) -> Unit = {
        focusManager.clearFocus()
        onSubmit(it)
    }

    GlassScaffold(
        topBar = {
            Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GlassIconButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back", nav.back)
                GlassSurface(Modifier.weight(1f).height(TopBarHeight)) {
                    Row(Modifier.fillMaxSize().padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Search, null, Modifier.size(20.dp), tint = colors.muted)
                        Spacer(Modifier.width(10.dp))
                        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                            if (state.text.isEmpty()) {
                                Text("Search videos and channels", style = Type.Body, color = colors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            BasicTextField(
                                value = state.text,
                                onValueChange = onTextChange,
                                modifier = Modifier.fillMaxWidth().focusRequester(focusRequester),
                                singleLine = true,
                                textStyle = Type.Body.copy(color = colors.ink),
                                cursorBrush = SolidColor(colors.primaryText),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                keyboardActions = KeyboardActions(onSearch = { submit(state.text) }),
                            )
                        }
                        if (state.text.isNotEmpty()) {
                            IconButton(onClick = {
                                onTextChange("")
                                focusRequester.requestFocus()
                            }) {
                                Icon(Icons.Rounded.Close, "Clear search", Modifier.size(20.dp), tint = colors.muted)
                            }
                        }
                    }
                }
            }
        },
    ) { padding ->
        if (state.submitted == null) {
            val typing = state.text.isNotBlank()
            val rows = if (typing) suggestions else recent
            LazyColumn(Modifier.fillMaxSize().imePadding(), contentPadding = padding) {
                if (rows.isEmpty() && !typing) {
                    item {
                        EmptyState(Icons.Rounded.Search, "Search YouTube", "Find videos, channels and playlists. Your recent searches will show up here.")
                    }
                }
                items(rows, key = { it }) { text ->
                    SuggestionRow(
                        text = text,
                        isRecent = !typing,
                        onClick = { submit(text) },
                        onFill = { onTextChange(text) },
                        onRemove = { onRemoveRecent(text) },
                        modifier = Modifier.animateItem(),
                    )
                }
            }
        } else {
            SearchResults(state, padding, onFilter, onRetry, onLoadMore)
        }
    }
}

@Composable
private fun SuggestionRow(
    text: String,
    isRecent: Boolean,
    onClick: () -> Unit,
    onFill: () -> Unit,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = NeptubeTheme.colors
    Row(
        modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).padding(start = 20.dp, end = 8.dp).height(52.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(if (isRecent) Icons.Rounded.History else Icons.Rounded.Search, null, Modifier.size(20.dp), tint = colors.muted)
        Text(text, Modifier.weight(1f).padding(horizontal = 16.dp), style = Type.Body, color = colors.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (isRecent) {
            IconButton(onClick = onRemove) { Icon(Icons.Rounded.Close, "Remove from recent searches", Modifier.size(18.dp), tint = colors.muted) }
        } else {
            IconButton(onClick = onFill) { Icon(Icons.Rounded.NorthWest, "Edit this suggestion", Modifier.size(18.dp), tint = colors.muted) }
        }
    }
}

@Composable
private fun SearchResults(
    state: SearchState,
    padding: androidx.compose.foundation.layout.PaddingValues,
    onFilter: (SearchFilter) -> Unit,
    onRetry: () -> Unit,
    onLoadMore: () -> Unit,
) {
    val nav = LocalNav.current
    val colors = NeptubeTheme.colors
    val results = state.results
    val listState = rememberLazyListState()
    val loadMore by rememberUpdatedState(onLoadMore)

    LaunchedEffect(listState) {
        snapshotFlow {
            val last = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1
            last >= 0 && last >= listState.layoutInfo.totalItemsCount - 4
        }.distinctUntilChanged().filter { it }.collect { loadMore() }
    }
    LaunchedEffect(state.submitted, state.filter) { listState.scrollToItem(0) }

    val compact = isCompactWidth()
    LazyColumn(Modifier.fillMaxSize(), state = listState, contentPadding = padding, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item("filters") {
            ChipRow(SearchFilter.entries, state.filter, { it.label }, onFilter, Modifier.padding(bottom = 8.dp))
        }
        when {
            results.loading -> items(6) { VideoRowSkeleton() }
            results.error != null -> item { ErrorState(results.error, onRetry) }
            results.items.isEmpty() -> item {
                EmptyState(Icons.Rounded.SearchOff, "No results", "Nothing matched \"${state.submitted}\". Check the spelling or try fewer words.")
            }
            else -> {
                items(results.items, key = { it.key }, contentType = { it::class }) { entry ->
                    when (entry) {
                        is FeedEntry.Video -> VideoCard(
                            video = entry.video,
                            onClick = { nav.playVideo(entry.video, emptyList()) },
                            onChannelClick = entry.video.channelId?.let { id -> { nav.openChannel(id) } },
                            onMore = { nav.videoMenu(entry.video) },
                            modifier = Modifier.padding(vertical = 8.dp),
                            edgeToEdge = compact,
                        )
                        is FeedEntry.Channel -> ChannelRow(entry.channel, { nav.openChannel(entry.channel.id) })
                        is FeedEntry.Playlist -> PlaylistRow(entry.playlist, { nav.openPlaylist(entry.playlist.id, entry.playlist.title, false) })
                    }
                }
                if (results.loadingMore) {
                    item {
                        Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(Modifier.size(28.dp), color = colors.primaryText, strokeWidth = 3.dp)
                        }
                    }
                }
            }
        }
    }
}
