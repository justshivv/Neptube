package app.neptube.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import kotlinx.coroutines.CancellationException
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.core.Animatable
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Subscriptions
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Subscriptions
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Spacer
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.foundation.layout.width
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.scaleOut
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.navigation.NavBackStackEntry
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import app.neptube.AppContainer
import app.neptube.data.model.ChannelItem
import app.neptube.data.model.ShortsHandoff
import app.neptube.data.model.VideoItem
import app.neptube.data.settings.Settings
import app.neptube.data.settings.SkipCategory
import app.neptube.player.PlayerEvent
import app.neptube.player.PlayerUiState
import app.neptube.ui.components.DockSurface
import app.neptube.ui.components.TabBar
import app.neptube.ui.components.TabBarHeight
import app.neptube.ui.components.LocalBottomChromeHeight
import app.neptube.ui.components.MiniPlayer
import app.neptube.ui.components.MiniPlayerHeight
import app.neptube.ui.components.NavTab
import app.neptube.ui.glass.LocalBackdrop
import app.neptube.ui.screens.ChannelRoute
import app.neptube.ui.screens.ChannelsRoute
import app.neptube.ui.screens.CommentsState
import app.neptube.ui.screens.HistoryRoute
import app.neptube.ui.screens.HomeRoute
import app.neptube.ui.screens.LibraryRoute
import app.neptube.ui.screens.LocalContainer
import app.neptube.ui.screens.LocalNav
import app.neptube.ui.screens.LocalPlaylistRoute
import app.neptube.ui.screens.NameDialog
import app.neptube.ui.screens.Nav
import app.neptube.ui.screens.PlaybackOptionsSheet
import app.neptube.ui.screens.RemotePlaylistRoute
import app.neptube.ui.screens.SearchRoute
import app.neptube.ui.screens.SettingsRoute
import app.neptube.ui.screens.SignInRoute
import app.neptube.ui.screens.ShortsPlayerRoute
import app.neptube.ui.screens.ShortsRoute
import app.neptube.ui.screens.StageActions
import app.neptube.ui.screens.SubscriptionsRoute
import app.neptube.ui.screens.VideoMenuSheet
import app.neptube.ui.screens.VideoStage
import app.neptube.ui.screens.WatchActions
import app.neptube.ui.screens.WatchExtras
import app.neptube.ui.screens.WatchScreen
import app.neptube.ui.screens.userMessage
import app.neptube.ui.theme.DarkColors
import app.neptube.ui.theme.LocalNeptubeColors
import app.neptube.ui.theme.Motion
import app.neptube.ui.theme.NeptubeTheme
import app.neptube.ui.theme.Type
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

@Serializable data object HomeDest
@Serializable data object ShortsDest
@Serializable data object ShortsPlayerDest
@Serializable data object SubscriptionsDest
@Serializable data object LibraryDest
@Serializable data object SearchDest
@Serializable data object SettingsDest
@Serializable data object SignInDest
@Serializable data object HistoryDest
@Serializable data object ChannelsDest
@Serializable data class ChannelDest(val id: String)
@Serializable data class PlaylistDest(val id: String, val title: String, val fromGoogle: Boolean)
@Serializable data class LocalPlaylistDest(val id: Long)

/** Something the app was asked to open from outside: a tapped link or shared text. */
sealed interface DeepLink {
    data class Video(val id: String) : DeepLink
    data class Short(val id: String) : DeepLink
    data class Playlist(val id: String) : DeepLink
    data class Channel(val id: String) : DeepLink
}

/** What the root needs from the activity for picture-in-picture. */
@Stable
class PipHandle(val available: Boolean = false, val active: Boolean = false, val enter: () -> Unit = {})

private val Tabs = listOf(
    NavTab("Discover", Icons.Outlined.Home, Icons.Rounded.Home),
    NavTab("Shorts", Icons.Outlined.Bolt, Icons.Rounded.Bolt),
    NavTab("Subscriptions", Icons.Outlined.Subscriptions, Icons.Rounded.Subscriptions),
    NavTab("Library", Icons.Outlined.VideoLibrary, Icons.Rounded.VideoLibrary),
)
private val TabDests: List<Any> = listOf(HomeDest, ShortsDest, SubscriptionsDest, LibraryDest)

private data class MenuRequest(val video: VideoItem, val startInPlaylists: Boolean)

@Composable
fun NeptubeRoot(
    container: AppContainer,
    pip: PipHandle = PipHandle(),
    link: DeepLink? = null,
    onLinkHandled: () -> Unit = {},
) {
    val settings by container.settings.settings.collectAsStateWithLifecycle(Settings())
    val playerState by container.player.state.collectAsStateWithLifecycle()
    val player by container.player.player.collectAsStateWithLifecycle()
    NeptubeTheme(settings.themeMode, settings.reduceTransparency) {
        if (pip.active) {
            VideoStage(playerState, player, true, StageActions(), Modifier.fillMaxSize(), bare = true)
            return@NeptubeTheme
        }

        val navController = rememberNavController()
        var menu by remember { mutableStateOf<MenuRequest?>(null) }
        val nav = remember(navController) {
            Nav(
                playVideo = { video, queue -> container.player.play(video, queue) },
                videoMenu = { menu = MenuRequest(it, false) },
                openChannel = { navController.navigate(ChannelDest(it)) },
                openPlaylist = { id, title, fromGoogle -> navController.navigate(PlaylistDest(id, title, fromGoogle)) },
                openLocalPlaylist = { navController.navigate(LocalPlaylistDest(it)) },
                openSearch = { navController.navigate(SearchDest) { launchSingleTop = true } },
                openSettings = { navController.navigate(SettingsDest) { launchSingleTop = true } },
                openSignIn = { navController.navigate(SignInDest) { launchSingleTop = true } },
                openHistory = { navController.navigate(HistoryDest) },
                openChannels = { navController.navigate(ChannelsDest) },
                openShorts = { videos, index ->
                    container.shortsHandoff = ShortsHandoff(videos, index)
                    navController.navigate(ShortsPlayerDest) { launchSingleTop = true }
                },
                back = { navController.popBackStack() },
            )
        }

        LaunchedEffect(link) {
            when (link) {
                null -> return@LaunchedEffect
                is DeepLink.Video -> container.player.play(VideoItem(id = link.id, title = ""), emptyList())
                is DeepLink.Short -> {
                    container.player.setExpanded(false)
                    nav.openShorts(listOf(VideoItem(id = link.id, title = "", thumbnailUrl = "https://i.ytimg.com/vi/${link.id}/oar2.jpg", isShort = true)), 0)
                }
                is DeepLink.Playlist -> {
                    container.player.setExpanded(false)
                    navController.navigate(PlaylistDest(link.id, "", false))
                }
                is DeepLink.Channel -> {
                    container.player.setExpanded(false)
                    navController.navigate(ChannelDest(link.id))
                }
            }
            onLinkHandled()
        }

        CompositionLocalProvider(LocalContainer provides container, LocalNav provides nav) {
            Shell(navController, playerState, player, pip, onMenu = { video, playlists -> menu = MenuRequest(video, playlists) })
            menu?.let { request -> VideoMenuHost(request, navController, onDismiss = { menu = null }) }
        }
    }
}

@Composable
private fun Shell(
    navController: NavHostController,
    playerState: PlayerUiState,
    player: androidx.media3.common.Player?,
    pip: PipHandle,
    onMenu: (VideoItem, Boolean) -> Unit,
) {
    val container = LocalContainer.current
    val entry by navController.currentBackStackEntryAsState()
    val destination = entry?.destination
    val currentTab = TabDests.indexOfFirst { destination?.hasRoute(it::class) == true }
    // A page opened from a tab still belongs to it, so that tab stays marked in the dock.
    var owningTab by rememberSaveable { mutableIntStateOf(0) }
    LaunchedEffect(currentTab) { if (currentTab >= 0) owningTab = currentTab }
    val selectedTab = if (currentTab >= 0) currentTab else owningTab
    val immersiveRoute = destination?.hasRoute(SearchDest::class) == true || destination?.hasRoute(SettingsDest::class) == true ||
        destination?.hasRoute(SignInDest::class) == true

    val onShorts = destination?.hasRoute(ShortsDest::class) == true || destination?.hasRoute(ShortsPlayerDest::class) == true
    val expanded = playerState.expanded && playerState.hasMedia && !playerState.shorts
    val showMini = playerState.hasMedia && !playerState.expanded && !playerState.shorts
    val showTabs = !immersiveRoute

    val fullscreen = rememberFullscreen(expanded, playerState.videoAspect)
    SystemBars(
        hidden = fullscreen.active,
        keepScreenOn = (expanded || playerState.shorts) && playerState.isPlaying,
        overVideo = expanded || onShorts,
    )

    AppFrame(
        selectedTab = selectedTab,
        showTabs = showTabs,
        miniVideo = playerState.video.takeIf { showMini },
        isPlaying = playerState.isPlaying,
        progress = playerState.progress,
        darkChrome = onShorts,
        onSelectTab = { index ->
            // A tab that is already underneath what is showing (Home under a channel opened from
            // search, say) is returned to by going back to it. Navigating to it would save
            // those pages and restore them at once, which looks like the tap did nothing.
            if (!navController.popBackStack(TabDests[index], inclusive = false)) {
                navController.navigate(TabDests[index]) {
                    popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                    launchSingleTop = true
                    restoreState = true
                }
            }
        },
        onSearch = { navController.navigate(SearchDest) { launchSingleTop = true } },
        onExpandPlayer = { container.player.setExpanded(true) },
        onTogglePlay = container.player::togglePlay,
        onClosePlayer = container.player::close,
        overlay = {
            AnimatedVisibility(
                visible = expanded,
                enter = slideInVertically(Motion.liquid()) { it } + fadeIn(Motion.standard(Motion.Quick)),
                // Leaves the way it came, downwards into the mini player, without fading on the way.
                exit = slideOutVertically(Motion.standard(PageMs)) { it },
            ) {
                WatchHost(playerState, player, pip, fullscreen, onSave = { onMenu(it, true) })
            }
            SkipToast(Modifier.align(Alignment.TopCenter))
        },
    ) {
        NavHost(
            navController = navController,
            startDestination = HomeDest,
            // Pages stack like cards. Going deeper, the new page slides in from the right over the
            // old one, which drifts a little to the left. Going back is the same motion reversed:
            // the top page slides off to the right and uncovers the one beneath. Both pages stay
            // solid throughout, and a back swipe moves the top page with the finger.
            // Switching between tabs is not a move in either direction, so it only fades.
            enterTransition = {
                if (betweenTabs()) fadeIn(Motion.standard())
                else slideInHorizontally(Motion.standard(PageMs)) { it }
            },
            exitTransition = {
                if (betweenTabs()) fadeOut(Motion.standard(Motion.Quick))
                else slideOutHorizontally(Motion.standard(PageMs)) { -it / 4 } + fadeOut(Motion.standard(PageMs), targetAlpha = UnderAlpha)
            },
            popEnterTransition = {
                if (betweenTabs()) fadeIn(Motion.standard())
                else slideInHorizontally(Motion.standard(PageMs)) { -it / 4 } + fadeIn(Motion.standard(PageMs), initialAlpha = UnderAlpha)
            },
            popExitTransition = {
                if (betweenTabs()) fadeOut(Motion.standard(Motion.Quick))
                else slideOutHorizontally(Motion.standard(PageMs)) { it }
            },
        ) {
            composable<HomeDest> { HomeRoute() }
            composable<SubscriptionsDest> { SubscriptionsRoute() }
            composable<ShortsDest> { ShortsRoute() }
            composable<ShortsPlayerDest> { ShortsPlayerRoute() }
            composable<LibraryDest> { LibraryRoute() }
            composable<SearchDest> { SearchRoute() }
            composable<SettingsDest> { SettingsRoute() }
            composable<SignInDest> { SignInRoute() }
            composable<HistoryDest> { HistoryRoute() }
            composable<ChannelsDest> { ChannelsRoute() }
            composable<ChannelDest> { ChannelRoute(it.toRoute<ChannelDest>().id) }
            composable<LocalPlaylistDest> { LocalPlaylistRoute(it.toRoute<LocalPlaylistDest>().id) }
            composable<PlaylistDest> {
                val dest = it.toRoute<PlaylistDest>()
                RemotePlaylistRoute(dest.id, dest.title, dest.fromGoogle)
            }
        }
    }
}

/**
 * The page with its floating chrome: the mini player sits on top of the tab bar, and both
 * refract whatever [content] draws behind them. [overlay] is drawn above everything.
 */
@Composable
fun AppFrame(
    selectedTab: Int,
    showTabs: Boolean,
    miniVideo: VideoItem?,
    isPlaying: Boolean,
    progress: Float,
    onSelectTab: (Int) -> Unit,
    onSearch: () -> Unit,
    onExpandPlayer: () -> Unit,
    onTogglePlay: () -> Unit,
    onClosePlayer: () -> Unit,
    overlay: @Composable BoxScope.() -> Unit = {},
    /** A solid black dock whatever the theme, for when the page is video. */
    darkChrome: Boolean = false,
    /** Start with the dock lifted into its pill, as it is after scrolling down a feed. */
    startPilled: Boolean = false,
    content: @Composable () -> Unit,
) {
    val colors = NeptubeTheme.colors
    val showMini = miniVideo != null
    val systemBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    // Room for the dock in either of its shapes, so lists do not jump when it changes.
    val chromeHeight = systemBottom + DockPillGap +
        (if (showTabs) TabBarHeight else 0.dp) +
        (if (showMini) MiniPlayerHeight else 0.dp)

    // Swiping up through a feed lifts the dock into a floating pill, out of the way of what is
    // being read. Swiping back down settles it against the bottom edge again.
    var pilled by remember { mutableStateOf(startPilled) }
    val flip = with(LocalDensity.current) { 14.dp.toPx() }
    val scrollWatcher = remember(flip) {
        object : NestedScrollConnection {
            private var travelled = 0f

            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                val dy = available.y
                if (dy != 0f) {
                    // Count distance in one direction; turning round starts the count again.
                    if ((dy < 0f) != (travelled < 0f)) travelled = 0f
                    travelled += dy
                    if (travelled < -flip) pilled = true else if (travelled > flip) pilled = false
                }
                return Offset.Zero
            }
        }
    }
    // A new tab starts at the top of its page, so the dock starts settled.
    LaunchedEffect(selectedTab, showTabs) { if (!startPilled) pilled = false }
    // The value sizes paddings and corners, which cannot go negative, so the spring must not
    // overshoot either end. It is critically damped, and clamped in case it is ever changed.
    val pillSpring by animateFloatAsState(if (pilled && !darkChrome) 1f else 0f, Motion.settle(), label = "dockPill")
    val pill = pillSpring.coerceIn(0f, 1f)
    val windowWidth = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.width.toDp() }

    Box(Modifier.fillMaxSize().background(colors.background)) {
        val backdrop = rememberLayerBackdrop()
        Box(Modifier.fillMaxSize().layerBackdrop(backdrop).nestedScroll(scrollWatcher)) {
            CompositionLocalProvider(LocalBottomChromeHeight provides chromeHeight, content = content)
        }

        CompositionLocalProvider(
            LocalBackdrop provides backdrop,
            LocalNeptubeColors provides if (darkChrome) DarkColors else colors,
        ) {
            AnimatedVisibility(
                visible = showTabs || showMini,
                modifier = Modifier.align(Alignment.BottomCenter),
                enter = slideInVertically(Motion.liquid()) { it },
                exit = slideOutVertically(Motion.standard(Motion.Quick)) { it },
            ) {
                // Docked it spans the window and runs behind the gesture area. As a pill it pulls
                // in from the sides, floats above the gesture area, and stops growing on tablets.
                val pillWidth = minOf(windowWidth - DockPillInset * 2, 560.dp)
                DockSurface(
                    solid = darkChrome,
                    pill = pill,
                    modifier = Modifier
                        .padding(bottom = (systemBottom + DockPillGap) * pill)
                        .width(windowWidth + (pillWidth - windowWidth) * pill),
                ) {
                    AnimatedVisibility(
                        visible = showMini,
                        enter = fadeIn(Motion.standard()) + expandVertically(Motion.liquid()),
                        exit = fadeOut(Motion.standard(Motion.Quick)) + shrinkVertically(Motion.standard(Motion.Quick)),
                    ) {
                        // The last video stays on screen while the row animates out after closing.
                        var shown by remember { mutableStateOf(miniVideo) }
                        if (miniVideo != null) shown = miniVideo
                        shown?.let { video -> MiniPlayer(video, isPlaying, progress, onExpandPlayer, onTogglePlay, onClosePlayer) }
                    }
                    AnimatedVisibility(
                        visible = showTabs,
                        enter = fadeIn(Motion.standard()) + expandVertically(Motion.liquid()),
                        exit = fadeOut(Motion.standard(Motion.Quick)) + shrinkVertically(Motion.standard(Motion.Quick)),
                    ) {
                        TabBar(Tabs, selectedTab, onSelectTab, onSearch, pill = pill)
                    }
                    // The bar's own colour carries on behind the system gesture area.
                    Spacer(Modifier.height(systemBottom * (1f - pill)))
                }
            }
        }

        overlay()
    }
}

private const val PageMs = 360

/** How faint the page underneath gets while another covers it. It sits on its own background colour, so nothing shows through. */
private const val UnderAlpha = 0.55f

private fun NavBackStackEntry.isTab() = TabDests.any { destination.hasRoute(it::class) }

/** True when a transition runs from one tab to another, not into or out of a pushed page. */
private fun AnimatedContentTransitionScope<NavBackStackEntry>.betweenTabs() = initialState.isTab() && targetState.isTab()

private val DockPillInset = 16.dp
private val DockPillGap = 8.dp

/** Binds the watch page to the library, comments and the sheets it can open. */
@Composable
private fun WatchHost(
    state: PlayerUiState,
    player: androidx.media3.common.Player?,
    pip: PipHandle,
    fullscreen: FullscreenState,
    onSave: (VideoItem) -> Unit,
) {
    val container = LocalContainer.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    // Keep showing the last video while the page slides away after the player is closed.
    var lastState by remember { mutableStateOf(state) }
    if (state.hasMedia) lastState = state
    val shown = lastState
    val video = shown.video ?: return

    val subscribed by remember(video.channelId) {
        video.channelId?.let(container.library::isSubscribed) ?: flowOf(false)
    }.collectAsState(false)
    val playlists by remember { container.library.playlists() }.collectAsState(emptyList())
    val containing by remember(video.id) { container.library.playlistsContaining(video.id) }.collectAsState(emptySet())
    val watchLater = playlists.firstOrNull { it.watchLater }

    var comments by remember(video.id) { mutableStateOf(CommentsState()) }
    var showOptions by remember { mutableStateOf(false) }

    // A back swipe pulls the page down and shrinks it a little while the finger moves, so it is
    // clear where it is going; letting go finishes the move into the mini player.
    val pull = remember { Animatable(0f) }
    PredictiveBackHandler { events ->
        val closing = !fullscreen.active
        try {
            events.collect { if (closing) pull.snapTo(it.progress) }
            if (closing) container.player.setExpanded(false) else fullscreen.toggle()
        } catch (cancelled: CancellationException) {
            scope.launch { pull.animateTo(0f, Motion.settle()) }
            throw cancelled
        }
    }

    val actions = remember(video, subscribed, watchLater, containing, comments.open, fullscreen) {
        WatchActions(
            stage = StageActions(
                togglePlay = container.player::togglePlay,
                seekBy = container.player::seekBy,
                seekTo = container.player::seekTo,
                collapse = {
                    if (fullscreen.active) fullscreen.toggle()
                    container.player.setExpanded(false)
                },
                toggleFullscreen = fullscreen.toggle,
                openPlaybackOptions = { showOptions = true },
                retry = container.player::retry,
            ),
            toggleSubscription = {
                val channelId = video.channelId ?: return@WatchActions
                scope.launch {
                    if (subscribed) container.library.unsubscribe(channelId)
                    else container.library.subscribe(ChannelItem(channelId, video.channelName, video.channelAvatarUrl))
                }
            },
            toggleWatchLater = {
                scope.launch {
                    val id = watchLater?.id ?: container.library.ensureWatchLater()
                    if (id in containing) container.library.removeFromPlaylist(id, video.id) else container.library.addToPlaylist(id, video)
                }
            },
            save = { onSave(video) },
            share = { context.shareVideo(video) },
            toggleAudioOnly = { container.player.setAudioOnly(!container.player.state.value.audioOnly) },
            enterPip = pip.enter,
            toggleComments = {
                if (comments.open) {
                    comments = comments.copy(open = false)
                } else {
                    val alreadyLoaded = comments.comments.isNotEmpty()
                    comments = comments.copy(open = true, loading = !alreadyLoaded, error = null)
                    if (!alreadyLoaded) {
                        scope.launch {
                            comments = try {
                                CommentsState(open = true, comments = container.youtube.comments(video.id))
                            } catch (failure: Exception) {
                                CommentsState(open = true, error = failure.userMessage())
                            }
                        }
                    }
                }
            },
        )
    }

    val pullModifier = Modifier.fillMaxSize().graphicsLayer {
        val amount = pull.value
        if (amount > 0f) {
            translationY = size.height * 0.08f * amount
            scaleX = 1f - 0.07f * amount
            scaleY = scaleX
            shape = RoundedCornerShape((30f * amount).dp)
            clip = true
        }
    }
    Box(pullModifier) {
    WatchScreen(
        state = shown,
        player = player,
        extras = WatchExtras(
            subscribed = subscribed,
            inWatchLater = watchLater != null && watchLater.id in containing,
            comments = comments,
            pipAvailable = pip.available && !shown.audioOnly,
        ),
        actions = actions,
        fullscreen = fullscreen.active,
    )
    }

    if (showOptions) {
        PlaybackOptionsSheet(
            state = shown,
            onMaxHeight = container.player::setMaxHeight,
            onSpeed = container.player::setSpeed,
            onAudioOnly = container.player::setAudioOnly,
            onDismiss = { showOptions = false },
        )
    }
}

@Composable
private fun VideoMenuHost(request: MenuRequest, navController: NavHostController, onDismiss: () -> Unit) {
    val container = LocalContainer.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val video = request.video
    val playlists by remember { container.library.playlists() }.collectAsState(emptyList())
    val containing by remember(video.id) { container.library.playlistsContaining(video.id) }.collectAsState(emptySet())
    val entry by navController.currentBackStackEntryAsState()
    var naming by remember { mutableStateOf(false) }
    val playerExpanded = container.player.state.collectAsStateWithLifecycle().value.expanded

    VideoMenuSheet(
        video = video,
        playlists = playlists,
        containing = containing,
        inHistory = entry?.destination?.hasRoute(HistoryDest::class) == true && !playerExpanded,
        startInPlaylists = request.startInPlaylists,
        onTogglePlaylist = { playlist ->
            scope.launch {
                if (playlist.id in containing) container.library.removeFromPlaylist(playlist.id, video.id)
                else container.library.addToPlaylist(playlist.id, video)
            }
        },
        onNewPlaylist = { naming = true },
        onOpenChannel = video.channelId?.let { channelId ->
            {
                onDismiss()
                container.player.setExpanded(false)
                navController.navigate(ChannelDest(channelId))
            }
        },
        onShare = {
            onDismiss()
            context.shareVideo(video)
        },
        onRemoveFromHistory = {
            onDismiss()
            scope.launch { container.library.removeFromHistory(video.id) }
        },
        onDismiss = onDismiss,
    )

    if (naming) {
        NameDialog("New playlist", "", "Create", onDismiss = { naming = false }) { name ->
            naming = false
            scope.launch {
                val id = container.library.createPlaylist(name)
                container.library.addToPlaylist(id, video)
            }
        }
    }
}

/** A short note at the top of the screen whenever SponsorBlock jumps over something. */
@Composable
private fun SkipToast(modifier: Modifier = Modifier) {
    val container = LocalContainer.current
    val colors = NeptubeTheme.colors
    var message by remember { mutableStateOf<String?>(null) }
    var shown by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        container.player.events.collect { event ->
            if (event is PlayerEvent.Skipped) {
                val label = SkipCategory.byId(event.category)?.label?.lowercase() ?: "segment"
                shown = "Skipped: $label"
                message = shown
            }
        }
    }
    LaunchedEffect(message) {
        if (message != null) {
            delay(2400)
            message = null
        }
    }

    AnimatedVisibility(
        visible = message != null,
        modifier = modifier.padding(top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + 12.dp),
        enter = fadeIn(Motion.standard()) + slideInVertically(Motion.liquid()) { -it },
        exit = fadeOut(Motion.standard()) + slideOutVertically(Motion.standard()) { -it },
    ) {
        Box(
            Modifier
                .clip(CircleShape)
                .background(colors.accent)
                .semantics { liveRegion = LiveRegionMode.Polite }
                .height(36.dp)
                .padding(horizontal = 16.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(shown, style = Type.BodyStrong, color = colors.onAccent)
        }
    }
}

@Stable
private class FullscreenState(val active: Boolean, val toggle: () -> Unit)

/**
 * Fullscreen is either asked for with the button or implied by holding a phone sideways.
 * Leaving it from a sideways phone pins the page to portrait until the player is put away,
 * otherwise the sensor would flip straight back.
 */
@Composable
private fun rememberFullscreen(expanded: Boolean, videoAspect: Float): FullscreenState {
    val activity = LocalContext.current.findActivity()
    val config = LocalConfiguration.current
    val phoneLandscape = config.orientation == Configuration.ORIENTATION_LANDSCAPE && config.screenHeightDp < 500
    var requested by rememberSaveable { mutableStateOf(false) }
    var portraitLock by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(expanded) {
        if (!expanded) {
            requested = false
            portraitLock = false
        }
    }

    val active = expanded && (requested || (phoneLandscape && !portraitLock))
    val wide = videoAspect >= 1f

    LaunchedEffect(expanded, requested, portraitLock, wide) {
        activity?.requestedOrientation = when {
            expanded && requested && wide -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            expanded && portraitLock -> ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            else -> ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    return remember(active, phoneLandscape) {
        FullscreenState(active) {
            if (active) {
                requested = false
                portraitLock = phoneLandscape
            } else {
                portraitLock = false
                requested = true
            }
        }
    }
}

@Composable
private fun SystemBars(hidden: Boolean, keepScreenOn: Boolean, overVideo: Boolean) {
    val view = LocalView.current
    val activity = LocalContext.current.findActivity() ?: return
    val dark = NeptubeTheme.colors.isDark

    SideEffect {
        val controller = WindowCompat.getInsetsController(activity.window, view)
        // Dark status icons only on a light page; video always sits on black.
        controller.isAppearanceLightStatusBars = !dark && !hidden && !overVideo
        controller.isAppearanceLightNavigationBars = !dark && !hidden
    }
    DisposableEffect(hidden) {
        val controller = WindowCompat.getInsetsController(activity.window, view)
        if (hidden) {
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            controller.show(WindowInsetsCompat.Type.systemBars())
        }
        onDispose { controller.show(WindowInsetsCompat.Type.systemBars()) }
    }
    DisposableEffect(keepScreenOn) {
        view.keepScreenOn = keepScreenOn
        onDispose { view.keepScreenOn = false }
    }
}

private fun Context.findActivity(): Activity? {
    var context = this
    while (context is ContextWrapper) {
        if (context is Activity) return context
        context = context.baseContext
    }
    return null
}

private fun Context.shareVideo(video: VideoItem) {
    val send = Intent(Intent.ACTION_SEND)
        .setType("text/plain")
        .putExtra(Intent.EXTRA_SUBJECT, video.title)
        .putExtra(Intent.EXTRA_TEXT, video.watchUrl)
    startActivity(Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}

