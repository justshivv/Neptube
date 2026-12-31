package app.neptube

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ApplicationProvider
import app.neptube.data.WatchedVideo
import app.neptube.data.db.PlaylistSummary
import app.neptube.data.model.ChannelItem
import app.neptube.data.model.Comment
import app.neptube.data.model.DiscoverTopics
import app.neptube.data.model.FeedEntry
import app.neptube.data.model.PlaylistItem
import app.neptube.data.model.SkipSegment
import app.neptube.data.model.StreamDetails
import app.neptube.data.model.VideoItem
import app.neptube.data.settings.GoogleProfile
import app.neptube.data.settings.Settings
import app.neptube.data.settings.ThemeMode
import app.neptube.data.youtube.SearchFilter
import app.neptube.player.PlayerUiState
import app.neptube.ui.AppFrame
import app.neptube.ui.screens.AccountUiState
import app.neptube.ui.screens.ChannelScreen
import app.neptube.ui.screens.ChannelSection
import app.neptube.ui.screens.ChannelState
import app.neptube.ui.screens.ChannelsScreen
import app.neptube.ui.screens.CommentsState
import app.neptube.ui.screens.HistoryScreen
import app.neptube.ui.screens.HomeScreen
import app.neptube.ui.screens.LibraryScreen
import app.neptube.ui.screens.LibraryState
import app.neptube.ui.screens.ListState
import app.neptube.ui.screens.PlaybackOptionsSheet
import app.neptube.ui.screens.PlaylistScreen
import app.neptube.ui.screens.SearchScreen
import app.neptube.ui.screens.SearchState
import app.neptube.ui.screens.SettingsScreen
import app.neptube.ui.screens.SettingsPage
import app.neptube.ui.screens.OptionsPage
import app.neptube.ui.screens.SignInScreen
import app.neptube.ui.screens.SignInStage
import app.neptube.ui.screens.ShortsActions
import app.neptube.ui.screens.ShortsFeedState
import app.neptube.ui.screens.ShortsScreen
import app.neptube.ui.screens.SubscriptionsScreen
import app.neptube.ui.screens.SubscriptionsState
import app.neptube.ui.screens.VideoMenuSheet
import app.neptube.ui.screens.WatchActions
import app.neptube.ui.screens.WatchExtras
import app.neptube.ui.screens.WatchScreen
import app.neptube.ui.theme.NeptubeTheme
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.Uri
import coil3.asImage
import coil3.decode.DataSource
import coil3.fetch.FetchResult
import coil3.fetch.Fetcher
import coil3.fetch.ImageFetchResult
import com.github.takahirom.roborazzi.captureRoboImage
import com.github.takahirom.roborazzi.captureScreenRoboImage
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper

private fun artwork(key: String): Bitmap {
    // Spread similar URLs across the colour wheel so neighbouring thumbnails differ.
    val hue = ((key.hashCode() * 2654435761L ushr 9) % 360).toFloat()
    // Frames of shorts are upright, everything else is a 16:9 thumbnail.
    val (w, h) = if ("/frame/" in key) 180 to 320 else 320 to 180
    val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    fun paint(hueShift: Float, saturation: Float, value: Float) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.HSVToColor(floatArrayOf((hue + hueShift) % 360, saturation, value))
    }
    // A flat little landscape: sky, sun, two hills.
    canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), paint(0f, 0.45f, 0.92f))
    canvas.drawCircle(w * 0.72f, h * 0.34f, minOf(w, h) * 0.17f, paint(40f, 0.25f, 1f))
    canvas.drawOval(-w * 0.35f, h * 0.55f, w * 0.75f, h * 1.6f, paint(0f, 0.7f, 0.6f))
    canvas.drawOval(w * 0.3f, h * 0.68f, w * 1.4f, h * 1.7f, paint(0f, 0.8f, 0.4f))
    return bitmap
}

/** Paints a deterministic picture for any image URL, so screenshots have artwork. */
private class FakeArtwork(private val key: String) : Fetcher {
    override suspend fun fetch(): FetchResult =
        ImageFetchResult(artwork(key).asImage(), isSampled = false, dataSource = DataSource.MEMORY)
}

/** Replaces image loading with painted pictures: no network, and the same result on every run. */
internal fun installFakeArtwork() {
    val context = ApplicationProvider.getApplicationContext<android.content.Context>()
    SingletonImageLoader.setUnsafe(
        ImageLoader.Builder(context)
            .components { add(Fetcher.Factory<Uri> { data, _, _ -> FakeArtwork(data.toString()) }) }
            .build(),
    )
}

internal val SampleVideos = listOf(
    "Building a cabin in the woods, start to finish" to "Northern Timber",
    "The deep sea is stranger than you think" to "Blue Planet Lab",
    "I rode 1,000 km across Iceland on a folding bike" to "Slow Roads",
    "Synthwave mix for late night coding" to "Neon Tapes",
    "How bridges are designed to move" to "Practical Structures",
    "A calm morning at a Kyoto tea house" to "Quiet Japan",
).mapIndexed { index, (title, channel) ->
    VideoItem(
        id = "video$index",
        title = title,
        channelName = channel,
        channelId = "channel$index",
        thumbnailUrl = "https://example.invalid/thumb/$index",
        channelAvatarUrl = "https://example.invalid/avatar/$index",
        durationSeconds = 400L + index * 173,
        viewCount = 12_000L * (index + 1) * (index + 3),
        uploadedText = "${index + 2} days ago",
    )
}

private val SampleChannels = SampleVideos.mapIndexed { index, video ->
    ChannelItem(video.channelId!!, video.channelName, video.channelAvatarUrl, subscriberCount = 48_000L * (index + 1) * (index + 2), verified = index % 2 == 0)
}

private val SampleShorts = listOf(
    "Folding the bike in under ten seconds", "Tailwind for once", "Glacier lagoon at 5 am", "What is in my frame bag",
    "The ferry I nearly missed", "Puffins do not care about cyclists", "Fixing a flat in the rain", "Day 30",
).mapIndexed { index, title ->
    VideoItem(
        id = "short$index", title = title, channelName = "Slow Roads", channelId = "channel2",
        thumbnailUrl = "https://example.invalid/frame/$index", viewCount = 310_000L * (index + 2) * (index + 1), isShort = true,
    )
}

private val SamplePlaylists = listOf(
    PlaylistSummary(1, "Watch later", watchLater = true, videoCount = 7, coverUrl = SampleVideos[1].thumbnailUrl),
    PlaylistSummary(2, "Woodworking", watchLater = false, videoCount = 23, coverUrl = SampleVideos[0].thumbnailUrl),
    PlaylistSummary(3, "Bike trips to plan", watchLater = false, videoCount = 4, coverUrl = SampleVideos[2].thumbnailUrl),
)

private val SampleDetails = StreamDetails(
    video = SampleVideos[2],
    descriptionHtml = "Thirty days, one folding bike and a lot of wind.<br><br>Route and gear list: <a href=\"https://example.invalid/route\">example.invalid/route</a><br>Filmed in June on the ring road and the Westfjords.",
    likeCount = 48_213,
    subscriberCount = 312_000,
    hlsUrl = null,
    dashUrl = null,
    videoStreams = emptyList(),
    audioStreams = emptyList(),
    captions = emptyList(),
    related = SampleVideos.filterIndexed { i, _ -> i != 2 }.map { FeedEntry.Video(it) },
)

private val Playing = PlayerUiState(
    video = SampleVideos[2],
    details = SampleDetails,
    isPlaying = false,
    positionMs = 312_000,
    durationMs = 746_000,
    bufferedMs = 420_000,
    availableHeights = listOf(2160, 1440, 1080, 720, 480, 360),
    maxHeight = 1080,
    segments = listOf(SkipSegment(95_000, 152_000, "sponsor"), SkipSegment(600_000, 640_000, "selfpromo")),
    expanded = true,
)

private val SampleComments = listOf(
    Comment("c1", "@slowroads", "https://example.invalid/avatar/2", "Thanks for watching! The full route file is in the description.", "1.2K", "3 days ago", pinned = true, hearted = false, replyCount = 14),
    Comment("c2", "@maribikes", "https://example.invalid/avatar/8", "The headwind section at 6:40 made my legs hurt just watching.", "342", "2 days ago", pinned = false, hearted = true, replyCount = 3),
    Comment("c3", "@tomasz_k", "https://example.invalid/avatar/9", "Did the same road in 2019. It rained every single day and I would do it again.", "87", "1 day ago", pinned = false, hearted = false, replyCount = 0),
)

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w412dp-h915dp-420dpi", application = android.app.Application::class)
class Screenshots {
    @get:Rule
    val compose = createComposeRule()

    @Before
    fun fakeImages() = installFakeArtwork()

    private fun settle() = repeat(5) {
        compose.waitForIdle()
        Thread.sleep(120)
        ShadowLooper.idleMainLooper()
    }

    private fun capture(
        name: String,
        theme: ThemeMode = ThemeMode.Dark,
        wholeScreen: Boolean = false,
        content: @Composable () -> Unit,
    ) {
        compose.setContent { NeptubeTheme(themeMode = theme, content = content) }
        settle()
        if (wholeScreen) captureScreenRoboImage("build/screenshots/$name.png") else compose.onRoot().captureRoboImage("build/screenshots/$name.png")
    }

    @Composable
    private fun Framed(
        tab: Int,
        mini: VideoItem? = SampleVideos[3],
        showTabs: Boolean = true,
        darkChrome: Boolean = false,
        pilled: Boolean = false,
        content: @Composable () -> Unit,
    ) {
        AppFrame(tab, showTabs, mini, isPlaying = true, progress = 0.4f, {}, {}, {}, {}, {}, darkChrome = darkChrome, startPilled = pilled, content = content)
    }

    @Composable
    private fun Home(state: ListState<VideoItem> = ListState(SampleVideos, loading = false)) =
        HomeScreen(state, DiscoverTopics[2], DiscoverTopics, {}, {}, {}, {})

    @Test fun home() = capture("home") { Framed(0) { Home() } }

    /** Scrolling a feed up and back down changes the dock's shape twice, with the animations run to the end. */
    @Test
    fun dockSurvivesScrollingBothWays() {
        compose.setContent { NeptubeTheme(themeMode = ThemeMode.Dark) { Framed(0) { Home() } } }
        repeat(3) {
            compose.onRoot().performTouchInput { swipeUp(startY = centerY, endY = top + 40f) }
            compose.waitForIdle()
            compose.onRoot().performTouchInput { swipeDown(startY = centerY, endY = bottom - 40f) }
            compose.waitForIdle()
        }
        compose.onNodeWithText("Library").assertExists()
    }

    /** The dock as it looks after swiping up through the feed. */
    @Test fun homeScrolled() = capture("home-scrolled") { Framed(0, mini = null, pilled = true) { Home() } }

    @Test fun homeScrolledPlaying() = capture("home-scrolled-playing", ThemeMode.Light) { Framed(0, pilled = true) { Home() } }

    @Test fun homeLight() = capture("home-light", ThemeMode.Light) { Framed(0) { Home() } }

    @Test fun homeLoading() = capture("home-loading") { Framed(0, mini = null) { Home(ListState()) } }

    @Test fun homeError() = capture("home-error") {
        Framed(0, mini = null) { Home(ListState(loading = false, error = "Can't reach YouTube. Check your connection and try again.")) }
    }

    @Test
    @Config(qualifiers = "w840dp-h1100dp-320dpi")
    fun homeTablet() = capture("home-tablet") { Framed(0) { Home() } }

    @Test fun subscriptions() = capture("subscriptions") {
        Framed(2, mini = null) {
            SubscriptionsScreen(SubscriptionsState(SampleChannels, ListState(SampleVideos.reversed(), loading = false)), {})
        }
    }

    @Test fun subscriptionsEmpty() = capture("subscriptions-empty") {
        Framed(2, mini = null) { SubscriptionsScreen(SubscriptionsState(), {}) }
    }

    @Test fun library() = capture("library") { Framed(3) { Library() } }

    @Test fun libraryLight() = capture("library-light", ThemeMode.Light) { Framed(3, mini = null) { Library() } }

    @Test fun libraryEmpty() = capture("library-empty") {
        Framed(3, mini = null) { LibraryScreen(LibraryState(playlists = SamplePlaylists.take(1).map { it.copy(videoCount = 0, coverUrl = null) }), {}) }
    }

    @Composable
    private fun Library() = LibraryScreen(
        LibraryState(
            history = SampleVideos.mapIndexed { i, video -> WatchedVideo(video, 0L, video.durationSeconds * 1000 * (i + 1) / 7) },
            playlists = SamplePlaylists,
            channelCount = 42,
            account = GoogleProfile("Sample Viewer", "https://example.invalid/avatar/me"),
            accountPlaylists = listOf(
                PlaylistItem("LL", "Liked videos", SampleVideos[4].thumbnailUrl, videoCount = 318),
                PlaylistItem("PL1", "Road trip music", SampleVideos[3].thumbnailUrl, videoCount = 56),
            ),
        ),
        {},
    )

    @Test fun searchSuggestions() = capture("search-suggestions") {
        Framed(-1, mini = null, showTabs = false) {
            SearchScreen(
                SearchState(text = "folding bike"),
                suggestions = listOf("folding bike touring", "folding bike review", "folding bike iceland", "folding bike vs gravel bike"),
                recent = listOf("kyoto tea house", "synthwave mix"),
                {}, {}, {}, {}, {}, {}, autoFocus = false,
            )
        }
    }

    @Test fun searchRecent() = capture("search-recent") {
        Framed(-1, mini = null, showTabs = false) {
            SearchScreen(SearchState(), emptyList(), listOf("kyoto tea house", "synthwave mix", "how bridges move"), {}, {}, {}, {}, {}, {}, autoFocus = false)
        }
    }

    @Test fun searchResults() = capture("search-results") {
        Framed(-1, showTabs = false) {
            val results = listOf(
                FeedEntry.Channel(SampleChannels[2]),
                FeedEntry.Video(SampleVideos[2]),
                FeedEntry.Playlist(PlaylistItem("PL9", "Iceland by bike, full series", SampleVideos[5].thumbnailUrl, "Slow Roads", 12)),
                FeedEntry.Video(SampleVideos[0]),
                FeedEntry.Video(SampleVideos[4]),
                FeedEntry.Video(SampleVideos[1]),
            )
            SearchScreen(
                SearchState("folding bike", "folding bike", SearchFilter.All, ListState(results, loading = false)),
                emptyList(), emptyList(), {}, {}, {}, {}, {}, {}, autoFocus = false,
            )
        }
    }

    @Test fun channel() = capture("channel") {
        Framed(-1, mini = null) {
            ChannelScreen(
                ChannelState(
                    SampleChannels[2].copy(description = "Long rides on small wheels. New film every other Sunday."),
                    "https://example.invalid/banner/2",
                    ListState(SampleVideos.map { it.copy(channelName = "Slow Roads") }, loading = false),
                    sections = ChannelSection.entries,
                ),
                subscribed = false, {}, {}, {},
            )
        }
    }

    @Test fun channelShorts() = capture("channel-shorts") {
        Framed(-1, mini = null) {
            ChannelScreen(
                ChannelState(
                    SampleChannels[2], "https://example.invalid/banner/2",
                    sections = ChannelSection.entries, section = ChannelSection.Shorts,
                    shorts = ListState(SampleShorts, loading = false),
                ),
                subscribed = true, {}, {}, {},
            )
        }
    }

    private val shortPlaying = PlayerUiState(
        video = SampleShorts[0].copy(channelAvatarUrl = "https://example.invalid/avatar/2"),
        details = SampleDetails.copy(likeCount = 1_240_000),
        shorts = true, isPlaying = true, positionMs = 9_000, durationMs = 31_000, videoAspect = 9f / 16f,
    )

    @Test fun shorts() = capture("shorts") {
        Framed(1, mini = null, darkChrome = true) {
            ShortsScreen(ShortsFeedState(SampleShorts, loading = false), 0, shortPlaying, null, subscribed = false, ShortsActions())
        }
    }

    @Test fun shortsLightTheme() = capture("shorts-light", ThemeMode.Light) {
        Framed(1, mini = null, darkChrome = true) {
            // A short that has not been resolved yet: no title or channel, just its frame.
            val feed = SampleShorts.map { VideoItem(id = it.id, title = "", thumbnailUrl = it.thumbnailUrl, isShort = true) }
            ShortsScreen(ShortsFeedState(feed, loading = false), 0, PlayerUiState(video = feed[0], loading = true, shorts = true, videoAspect = 9f / 16f), null, subscribed = false, ShortsActions())
        }
    }

    @Test fun shortsError() = capture("shorts-error") {
        Framed(1, mini = null, darkChrome = true) {
            ShortsScreen(ShortsFeedState(loading = false, error = "Can't reach YouTube. Check your connection and try again."), 0, PlayerUiState(), null, subscribed = false, ShortsActions())
        }
    }

    @Test fun history() = capture("history") {
        Framed(-1, mini = null) {
            HistoryScreen(SampleVideos.mapIndexed { i, video -> WatchedVideo(video, 0L, video.durationSeconds * 1000 * (i + 1) / 7) }, {})
        }
    }

    @Test fun playlist() = capture("playlist") {
        Framed(-1, mini = null) {
            PlaylistScreen("Woodworking", ListState(SampleVideos, loading = false), editable = true, {}, "This playlist is empty.")
        }
    }

    @Test fun channels() = capture("channels") {
        Framed(-1, mini = null) { ChannelsScreen(SampleChannels, {}, {}) }
    }

    @Test
    fun settings() = capture("settings") { SettingsScreen(Settings(), null, AccountUiState(), null) }

    @Test
    fun settingsLight() = capture("settings-light", ThemeMode.Light) {
        SettingsScreen(Settings(), GoogleProfile("Sample Viewer", "https://example.invalid/avatar/me"), AccountUiState(message = "Imported 42 channels."), null)
    }

    @Test fun signIn() = capture("sign-in") {
        SignInScreen(SignInStage.Finishing, "accounts.google.com", 100, onClose = {}, onRetry = {}) {}
    }

    @Test fun signInFailed() = capture("sign-in-failed") {
        SignInScreen(SignInStage.Failed("Google didn't finish signing you in. Try again."), "accounts.google.com", 100, onClose = {}, onRetry = {}) {}
    }

    @Test fun watch() = capture("watch") {
        WatchScreen(Playing, null, WatchExtras(inWatchLater = true), WatchActions(), fullscreen = false)
    }

    @Test fun watchLight() = capture("watch-light", ThemeMode.Light) {
        WatchScreen(Playing.copy(audioOnly = true), null, WatchExtras(subscribed = true), WatchActions(), fullscreen = false)
    }

    @Test fun watchLoading() = capture("watch-loading") {
        WatchScreen(PlayerUiState(video = SampleVideos[2], loading = true, expanded = true), null, WatchExtras(), WatchActions(), fullscreen = false)
    }

    @Test fun watchError() = capture("watch-error") {
        WatchScreen(
            PlayerUiState(video = SampleVideos[2], error = "This video is age-restricted and can't be played without signing in to YouTube.", expanded = true),
            null, WatchExtras(), WatchActions(), fullscreen = false,
        )
    }

    @Test
    @Config(qualifiers = "w412dp-h1700dp-420dpi")
    fun watchComments() = capture("watch-comments") {
        WatchScreen(Playing, null, WatchExtras(comments = CommentsState(open = true, comments = SampleComments)), WatchActions(), fullscreen = false)
    }

    @Test
    @Config(qualifiers = "w915dp-h412dp-land-420dpi")
    fun watchFullscreen() = capture("watch-fullscreen") {
        WatchScreen(Playing, null, WatchExtras(), WatchActions(), fullscreen = true)
    }

    @Test fun videoMenu() = capture("sheet-video-menu", wholeScreen = true) {
        Framed(0, mini = null) { Home() }
        VideoMenuSheet(SampleVideos[1], SamplePlaylists, setOf(2L), inHistory = false, startInPlaylists = false, {}, {}, {}, {}, {}, {})
    }

    @Test fun saveToPlaylist() = capture("sheet-save", ThemeMode.Light, wholeScreen = true) {
        Framed(0, mini = null) { Home() }
        VideoMenuSheet(SampleVideos[1], SamplePlaylists, setOf(2L), inHistory = false, startInPlaylists = true, {}, {}, {}, {}, {}, {})
    }

    @Test fun playbackOptions() = capture("sheet-playback", wholeScreen = true) {
        WatchScreen(Playing, null, WatchExtras(), WatchActions(), fullscreen = false)
        PlaybackOptionsSheet(Playing, {}, {}, {}, {})
    }

    @Test fun playbackQuality() = capture("sheet-quality", ThemeMode.Light, wholeScreen = true) {
        WatchScreen(Playing, null, WatchExtras(), WatchActions(), fullscreen = false)
        PlaybackOptionsSheet(Playing, {}, {}, {}, {}, startPage = OptionsPage.Quality)
    }

    @Test fun settingsPlayback() = capture("settings-playback") {
        SettingsScreen(Settings(), null, AccountUiState(), null, startPage = SettingsPage.Playback)
    }

    @Test fun settingsAppearance() = capture("settings-appearance", ThemeMode.Light) {
        SettingsScreen(Settings(), null, AccountUiState(), null, startPage = SettingsPage.Appearance)
    }

    @Test fun settingsSponsorBlock() = capture("settings-sponsorblock") {
        SettingsScreen(Settings(), null, AccountUiState(), null, startPage = SettingsPage.SponsorBlock)
    }
}
