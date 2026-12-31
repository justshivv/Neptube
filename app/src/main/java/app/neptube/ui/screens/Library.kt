package app.neptube.ui.screens

import app.neptube.ui.components.TabScaffold
import app.neptube.ui.components.AppBarAction
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Subscriptions
import androidx.compose.material.icons.rounded.ThumbUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.shape.RoundedCornerShape
import app.neptube.ui.glass.pressScale
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import app.neptube.data.LibraryRepository
import app.neptube.data.WatchedVideo
import app.neptube.data.db.PlaylistSummary
import app.neptube.data.google.GoogleAccount
import app.neptube.data.model.ChannelItem
import app.neptube.data.model.PlaylistItem
import app.neptube.data.model.VideoItem
import app.neptube.data.settings.GoogleProfile
import app.neptube.data.settings.SettingsStore
import app.neptube.ui.components.ChannelRow
import app.neptube.ui.components.DetailTopBar
import app.neptube.ui.components.EmptyState
import app.neptube.ui.components.GlassScaffold
import app.neptube.ui.components.NetworkImage
import app.neptube.ui.components.PrimaryButton
import app.neptube.ui.components.QuietButton
import app.neptube.ui.components.ScreenTitle
import app.neptube.ui.components.SectionHeader
import app.neptube.ui.components.SmallThumbnailShape
import app.neptube.ui.components.SubscribeButton
import app.neptube.ui.components.VideoRow
import app.neptube.ui.components.VideoThumbnail
import app.neptube.ui.glass.GlassIconButton
import app.neptube.ui.theme.NeptubeTheme
import app.neptube.ui.theme.Type
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class LibraryState(
    val history: List<WatchedVideo> = emptyList(),
    val playlists: List<PlaylistSummary> = emptyList(),
    val channelCount: Int = 0,
    val account: GoogleProfile? = null,
    val accountPlaylists: List<PlaylistItem> = emptyList(),
)

class LibraryViewModel(
    private val library: LibraryRepository,
    private val google: GoogleAccount,
    settings: SettingsStore,
) : ViewModel() {
    private val accountPlaylists = MutableStateFlow<List<PlaylistItem>>(emptyList())

    val state: StateFlow<LibraryState> = combine(
        library.history(limit = 12),
        library.playlists(),
        library.subscriptions(),
        settings.googleProfile,
        accountPlaylists,
    ) { history, playlists, channels, account, remote ->
        LibraryState(history, playlists, channels.size, account, if (account != null) remote else emptyList())
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LibraryState())

    init {
        viewModelScope.launch {
            settings.googleProfile.collect { profile ->
                accountPlaylists.value = if (profile == null) emptyList() else runCatching { google.playlists() }.getOrDefault(emptyList())
            }
        }
    }

    fun createPlaylist(name: String) {
        viewModelScope.launch { library.createPlaylist(name) }
    }
}

@Composable
fun LibraryRoute() {
    val container = LocalContainer.current
    val viewModel = viewModel { LibraryViewModel(container.library, container.google, container.settings) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    LibraryScreen(state, viewModel::createPlaylist)
}

@Composable
fun LibraryScreen(state: LibraryState, onCreatePlaylist: (String) -> Unit) {
    val nav = LocalNav.current
    var naming by rememberSaveable { mutableStateOf(false) }

    TabScaffold(
        title = "Library",
        actions = { AppBarAction(Icons.Rounded.Settings, "Settings", nav.openSettings) },
    ) { padding ->
        LazyColumn(Modifier.fillMaxSize(), contentPadding = padding) {

            // The three places people come here for, one tap each.
            item("shortcuts") {
                val watchLater = state.playlists.firstOrNull { it.watchLater }
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ShortcutTile(Icons.Rounded.History, "History", if (state.history.isEmpty()) "Nothing yet" else "Recent", nav.openHistory)
                    ShortcutTile(
                        Icons.Rounded.Schedule,
                        "Watch later",
                        countLabel(watchLater?.videoCount ?: 0),
                        onClick = { watchLater?.let { nav.openLocalPlaylist(it.id) } },
                    )
                    ShortcutTile(
                        Icons.Rounded.Subscriptions,
                        "Channels",
                        if (state.channelCount == 0) "None yet" else "${state.channelCount} subscribed",
                        nav.openChannels,
                    )
                }
            }

            if (state.history.isNotEmpty()) {
                item("history") {
                    SectionHeader("Continue watching", Modifier.padding(top = 22.dp), actionLabel = "See all", onAction = nav.openHistory)
                    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(state.history, key = { it.video.id }) { entry ->
                            HistoryCard(entry, { nav.playVideo(entry.video, emptyList()) })
                        }
                    }
                }
            }

            item("playlists-header") {
                SectionHeader("Playlists", Modifier.padding(top = 22.dp), actionLabel = "New", onAction = { naming = true })
            }
            val ownPlaylists = state.playlists.filterNot { it.watchLater }
            if (ownPlaylists.isEmpty()) {
                item("playlists-empty") { Hint("Save videos into playlists of your own. They stay on this phone.") }
            }
            items(ownPlaylists, key = { "local:${it.id}" }) { playlist ->
                LibraryRow(
                    icon = Icons.AutoMirrored.Rounded.PlaylistPlay,
                    title = playlist.name,
                    subtitle = countLabel(playlist.videoCount),
                    coverUrl = playlist.coverUrl,
                    onClick = { nav.openLocalPlaylist(playlist.id) },
                    modifier = Modifier.animateItem(),
                )
            }

            item("account-header") { SectionHeader("YouTube account", Modifier.padding(top = 22.dp)) }
            if (state.account == null) {
                item("account-connect") {
                    Column(Modifier.padding(horizontal = 16.dp)) {
                        Hint("Sign in to bring over your subscriptions and see your YouTube playlists and liked videos. Neptube only reads them.", padded = false)
                        Spacer(Modifier.size(12.dp))
                        QuietButton("Sign in from Settings", nav.openSettings)
                    }
                }
            } else {
                items(state.accountPlaylists, key = { "google:${it.id}" }) { playlist ->
                    LibraryRow(
                        icon = if (playlist.id == GoogleAccount.LIKED_PLAYLIST_ID) Icons.Rounded.ThumbUp else Icons.AutoMirrored.Rounded.PlaylistPlay,
                        title = playlist.title,
                        subtitle = if (playlist.videoCount >= 0) countLabel(playlist.videoCount.toInt()) else "From ${state.account.name}",
                        coverUrl = playlist.thumbnailUrl,
                        onClick = { nav.openPlaylist(playlist.id, playlist.title, true) },
                    )
                }
            }
        }
    }

    if (naming) {
        NameDialog("New playlist", "", "Create", onDismiss = { naming = false }) {
            onCreatePlaylist(it)
            naming = false
        }
    }
}

private fun countLabel(count: Int) = when (count) {
    0 -> "No videos"
    1 -> "1 video"
    else -> "$count videos"
}

@Composable
private fun Hint(text: String, padded: Boolean = true) {
    Text(text, Modifier.padding(horizontal = if (padded) 16.dp else 0.dp), style = Type.Body, color = NeptubeTheme.colors.muted)
}

/** A square-ish shortcut at the top of the library: icon, name, and one line about what is inside. */
@Composable
private fun RowScope.ShortcutTile(icon: ImageVector, title: String, subtitle: String, onClick: () -> Unit) {
    val colors = NeptubeTheme.colors
    val interaction = remember { MutableInteractionSource() }
    Column(
        Modifier
            .weight(1f)
            .pressScale(interaction, pressedScale = 0.96f)
            .clip(RoundedCornerShape(22.dp))
            .background(colors.ink.copy(alpha = 0.06f))
            .clickable(interaction, indication = null, role = Role.Button, onClick = onClick)
            .padding(14.dp),
    ) {
        Box(Modifier.size(38.dp).clip(RoundedCornerShape(13.dp)).background(colors.ink.copy(alpha = 0.09f)), contentAlignment = Alignment.Center) {
            Icon(icon, null, Modifier.size(22.dp), tint = colors.ink)
        }
        Text(title, Modifier.padding(top = 14.dp), style = Type.BodyStrong, color = colors.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(subtitle, Modifier.padding(top = 3.dp), style = Type.Label, color = colors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun HistoryCard(entry: WatchedVideo, onClick: () -> Unit) {
    val colors = NeptubeTheme.colors
    Column(Modifier.width(220.dp).clip(SmallThumbnailShape).clickable(onClick = onClick)) {
        VideoThumbnail(entry.video, Modifier.fillMaxWidth(), SmallThumbnailShape, entry.progress)
        Text(entry.video.title, Modifier.padding(top = 8.dp), style = Type.BodyStrong, color = colors.ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text(entry.video.channelName, Modifier.padding(top = 2.dp, bottom = 4.dp), style = Type.Label, color = colors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun LibraryRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    coverUrl: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = NeptubeTheme.colors
    Row(
        modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(96.dp).aspectRatio(16f / 9f).clip(SmallThumbnailShape).background(colors.ink.copy(alpha = 0.07f)), contentAlignment = Alignment.Center) {
            if (coverUrl != null) NetworkImage(coverUrl, null, Modifier.fillMaxSize(), SmallThumbnailShape)
            else Icon(icon, null, Modifier.size(26.dp), tint = colors.primaryText)
        }
        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
            Text(title, style = Type.Headline, color = colors.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(subtitle, style = Type.Label, color = colors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Icon(Icons.Rounded.ChevronRight, null, tint = colors.muted)
    }
}

@Composable
fun NameDialog(title: String, initial: String, confirmLabel: String, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var name by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, style = Type.Section) },
        text = {
            OutlinedTextField(name, { name = it.take(80) }, singleLine = true, label = { Text("Name") }, modifier = Modifier.fillMaxWidth())
        },
        confirmButton = { TextButton(onClick = { onConfirm(name) }, enabled = name.isNotBlank()) { Text(confirmLabel) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

// History

@Composable
fun HistoryRoute() {
    val container = LocalContainer.current
    val scope = container.appScope
    val history by remember { container.library.history() }.collectAsStateWithLifecycle(null)
    HistoryScreen(history, onClear = { scope.launch { container.library.clearHistory() } })
}

@Composable
fun HistoryScreen(history: List<WatchedVideo>?, onClear: () -> Unit) {
    val nav = LocalNav.current
    var confirming by remember { mutableStateOf(false) }
    GlassScaffold(
        topBar = {
            DetailTopBar(nav.back, "History") {
                if (!history.isNullOrEmpty()) GlassIconButton(Icons.Rounded.DeleteOutline, "Clear history", { confirming = true })
            }
        },
    ) { padding ->
        LazyColumn(Modifier.fillMaxSize(), contentPadding = padding) {
            if (history != null && history.isEmpty()) {
                item { EmptyState(Icons.Rounded.History, "No history yet", "Videos you watch are remembered on this device only. You can turn this off in Settings.") }
            }
            items(history.orEmpty(), key = { it.video.id }) { entry ->
                VideoRow(entry.video, { nav.playVideo(entry.video, emptyList()) }, { nav.videoMenu(entry.video) }, Modifier.animateItem(), entry.progress)
            }
        }
    }
    if (confirming) {
        AlertDialog(
            onDismissRequest = { confirming = false },
            title = { Text("Clear watch history?", style = Type.Section) },
            text = { Text("This removes every video from your history and forgets where you stopped watching. It can't be undone.") },
            confirmButton = {
                TextButton(onClick = {
                    onClear()
                    confirming = false
                }) { Text("Clear history") }
            },
            dismissButton = { TextButton(onClick = { confirming = false }) { Text("Cancel") } },
        )
    }
}

// A playlist stored on the device

@Composable
fun LocalPlaylistRoute(playlistId: Long) {
    val container = LocalContainer.current
    val scope = container.appScope
    val nav = LocalNav.current
    val playlist by remember(playlistId) { container.library.playlist(playlistId) }.collectAsStateWithLifecycle(null)
    val videos by remember(playlistId) { container.library.playlistVideos(playlistId) }.collectAsStateWithLifecycle(null)
    PlaylistScreen(
        title = playlist?.name ?: "",
        videos = videos?.let { ListState(items = it, loading = false) } ?: ListState(),
        editable = playlist?.watchLater == false,
        onRetry = {},
        onRename = { name -> scope.launch { container.library.renamePlaylist(playlistId, name) } },
        onDelete = {
            scope.launch { container.library.deletePlaylist(playlistId) }
            nav.back()
        },
        emptyMessage = "Add videos from the menu on any video.",
    )
}

// A playlist that lives on YouTube

class RemotePlaylistViewModel(
    private val playlistId: String,
    private val fromGoogle: Boolean,
    private val container: app.neptube.AppContainer,
) : ViewModel() {
    val state = MutableStateFlow(ListState<VideoItem>())

    init {
        load()
    }

    fun load() {
        state.value = ListState(loading = true)
        viewModelScope.launch {
            state.value = try {
                if (fromGoogle) {
                    ListState(items = container.google.playlistVideos(playlistId), loading = false)
                } else {
                    val details = container.youtube.playlist(playlistId)
                    ListState(items = details.videos.items, loading = false, next = details.videos.next)
                }
            } catch (cancel: kotlinx.coroutines.CancellationException) {
                throw cancel
            } catch (failure: Exception) {
                ListState(loading = false, error = failure.message?.takeIf { fromGoogle } ?: failure.userMessage())
            }
        }
    }

    fun loadMore() {
        val current = state.value
        val token = current.next ?: return
        if (current.loadingMore) return
        state.value = current.copy(loadingMore = true)
        viewModelScope.launch {
            val page = runCatching { container.youtube.moreVideos(token) }.getOrNull()
            state.value = state.value.let {
                if (page == null) it.copy(loadingMore = false, next = null)
                else it.copy(items = (it.items + page.items).distinctBy(VideoItem::id), next = page.next, loadingMore = false)
            }
        }
    }
}

@Composable
fun RemotePlaylistRoute(playlistId: String, title: String, fromGoogle: Boolean) {
    val container = LocalContainer.current
    val viewModel = viewModel(key = "playlist:$playlistId:$fromGoogle") { RemotePlaylistViewModel(playlistId, fromGoogle, container) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    PlaylistScreen(title, state, editable = false, onRetry = viewModel::load, onLoadMore = viewModel::loadMore, emptyMessage = "This playlist has no playable videos.")
}

@Composable
fun PlaylistScreen(
    title: String,
    videos: ListState<VideoItem>,
    editable: Boolean,
    onRetry: () -> Unit,
    emptyMessage: String,
    onLoadMore: () -> Unit = {},
    onRename: (String) -> Unit = {},
    onDelete: () -> Unit = {},
) {
    val nav = LocalNav.current
    val colors = NeptubeTheme.colors
    var renaming by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }

    GlassScaffold(
        topBar = {
            DetailTopBar(nav.back) {
                if (editable) GlassIconButton(Icons.Rounded.DeleteOutline, "Delete playlist", { deleting = true })
            }
        },
    ) { padding ->
        LazyColumn(Modifier.fillMaxSize(), contentPadding = padding) {
            item("header") {
                Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 12.dp)) {
                    Text(
                        title,
                        Modifier.then(if (editable) Modifier.clickable(onClickLabel = "Rename") { renaming = true } else Modifier),
                        style = Type.LargeTitle,
                        color = colors.ink,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (!videos.loading && videos.error == null) {
                        Text(countLabel(videos.items.size) + if (videos.next != null) " loaded" else "", Modifier.padding(top = 4.dp), style = Type.Body, color = colors.muted)
                    }
                    if (videos.items.isNotEmpty()) {
                        Spacer(Modifier.size(16.dp))
                        PrimaryButton("Play all", { nav.playVideo(videos.items.first(), videos.items) }, icon = Icons.Rounded.PlayArrow)
                    }
                }
            }
            when {
                videos.loading -> items(6) { app.neptube.ui.components.VideoRowSkeleton() }
                videos.error != null -> item { ErrorState(videos.error, onRetry) }
                videos.items.isEmpty() -> item { EmptyState(Icons.AutoMirrored.Rounded.PlaylistPlay, "Nothing here yet", emptyMessage) }
                else -> {
                    items(videos.items, key = { it.id }) { video ->
                        VideoRow(video, { nav.playVideo(video, videos.items) }, { nav.videoMenu(video) }, Modifier.animateItem())
                    }
                    if (videos.next != null) {
                        item("more") {
                            Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                                QuietButton(if (videos.loadingMore) "Loading…" else "Load more", onLoadMore)
                            }
                        }
                    }
                }
            }
        }
    }

    if (renaming) {
        NameDialog("Rename playlist", title, "Save", onDismiss = { renaming = false }) {
            onRename(it)
            renaming = false
        }
    }
    if (deleting) {
        AlertDialog(
            onDismissRequest = { deleting = false },
            title = { Text("Delete \"$title\"?", style = Type.Section) },
            text = { Text("The playlist and its list of videos will be removed from this device.") },
            confirmButton = {
                TextButton(onClick = {
                    deleting = false
                    onDelete()
                }) { Text("Delete playlist") }
            },
            dismissButton = { TextButton(onClick = { deleting = false }) { Text("Cancel") } },
        )
    }
}

// Channels the user follows

@Composable
fun ChannelsRoute() {
    val container = LocalContainer.current
    val scope = container.appScope
    val channels by remember { container.library.subscriptions() }.collectAsStateWithLifecycle(null)
    ChannelsScreen(
        channels = channels,
        onUnsubscribe = { scope.launch { container.library.unsubscribe(it.id) } },
        onResubscribe = { scope.launch { container.library.subscribe(it) } },
    )
}

@Composable
fun ChannelsScreen(channels: List<ChannelItem>?, onUnsubscribe: (ChannelItem) -> Unit, onResubscribe: (ChannelItem) -> Unit) {
    val nav = LocalNav.current
    // Keep unfollowed channels on screen until the user leaves, so a slip is one tap to undo.
    var removed by remember { mutableStateOf(emptyList<ChannelItem>()) }
    val rows = remember(channels, removed) {
        (channels.orEmpty() + removed.filter { gone -> channels.orEmpty().none { it.id == gone.id } }).sortedBy { it.name.lowercase() }
    }
    GlassScaffold(topBar = { DetailTopBar(nav.back, "Channels") }) { padding ->
        LazyColumn(Modifier.fillMaxSize(), contentPadding = padding) {
            if (channels != null && rows.isEmpty()) {
                item {
                    EmptyState(Icons.Rounded.Subscriptions, "No channels yet", "Open a channel and tap Subscribe. Everything stays on this device.") {
                        PrimaryButton("Find channels", nav.openSearch)
                    }
                }
            }
            items(rows, key = { it.id }) { channel ->
                val following = removed.none { it.id == channel.id }
                ChannelRow(channel, { nav.openChannel(channel.id) }, Modifier.animateItem()) {
                    SubscribeButton(following, {
                        if (following) {
                            removed = removed + channel
                            onUnsubscribe(channel)
                        } else {
                            removed = removed.filterNot { it.id == channel.id }
                            onResubscribe(channel)
                        }
                    })
                }
            }
        }
    }
}

