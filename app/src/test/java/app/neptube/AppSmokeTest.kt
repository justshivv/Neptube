package app.neptube

import android.content.ComponentName
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.Espresso
import app.neptube.player.PlaybackService
import app.neptube.ui.DeepLink
import app.neptube.ui.NeptubeRoot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Boots the real app shell with real dependencies and walks through its navigation. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w412dp-h915dp-420dpi")
class AppSmokeTest {
    @get:Rule
    val compose = createComposeRule()

    private val container get() = ApplicationProvider.getApplicationContext<NeptubeApp>().container

    /** Robolectric cannot bind the playback service, so let connections fail cleanly. */
    @Before
    fun playbackServiceIsUnavailable() {
        val app = ApplicationProvider.getApplicationContext<NeptubeApp>()
        shadowOf(app).declareComponentUnbindable(ComponentName(app, PlaybackService::class.java))
    }

    /** Pictures come from a painter, not the network, so runs do not depend on what YouTube serves. */
    @Before
    fun fakeImages() = installFakeArtwork()

    private fun tab(label: String) =
        compose.onNode(hasText(label) and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab))

    @Test
    fun tabsSearchAndSettingsOpen() {
        compose.setContent { NeptubeRoot(container) }
        compose.onNodeWithText("Neptube").assertIsDisplayed()
        tab("Discover").assertIsSelected()

        tab("Library").performClick()
        compose.onNodeWithText("History").assertIsDisplayed()
        // The Watch later playlist is created on a background thread at first launch.
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Watch later", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }

        tab("Subscriptions").performClick()
        compose.onNodeWithText("Subscribe to a few channels").assertIsDisplayed()

        tab("Shorts").performClick()
        // The tab label and the title over the pager.
        tab("Shorts").assertIsSelected()

        tab("Discover").performClick()
        compose.onNodeWithContentDescription("Search").performClick()
        compose.onNodeWithText("Search YouTube").assertIsDisplayed()
    }

    @Test
    fun aTabTapLeavesAChannelOpenedOverHome() {
        compose.setContent { NeptubeRoot(container, link = DeepLink.Channel("UC0000000000000000000000")) }
        compose.waitForIdle()
        assertTrue(compose.onAllNodesWithText("Neptube").fetchSemanticsNodes().isEmpty())

        tab("Discover").performClick()
        compose.onNodeWithText("Neptube").assertIsDisplayed()
        tab("Discover").assertIsSelected()
    }

    @Test
    fun aTabTapLeavesAPageOpenedFromAnotherTab() {
        compose.setContent { NeptubeRoot(container) }
        tab("Library").performClick()
        compose.onNodeWithText("Channels").performClick()
        assertTrue(compose.onAllNodesWithText("Watch later").fetchSemanticsNodes().isEmpty())

        // Its own tab goes back to the top of the library.
        tab("Library").performClick()
        compose.onNodeWithText("Watch later").assertIsDisplayed()

        compose.onNodeWithText("Channels").performClick()
        tab("Discover").performClick()
        compose.onNodeWithText("Neptube").assertIsDisplayed()
        tab("Discover").assertIsSelected()
    }

    @Test
    fun settingsOpensFromHome() {
        compose.setContent { NeptubeRoot(container) }
        compose.onNodeWithContentDescription("Settings").performClick()
        compose.onNodeWithText("Appearance").assertIsDisplayed()
        compose.onNodeWithText("Sign in with Google").performClick()
        // Google's page is a WebView the test can't drive; the frame around it is ours.
        compose.onNodeWithText("Sign in to YouTube").assertIsDisplayed()
        compose.onNodeWithText("accounts.google.com").assertIsDisplayed()
    }

    @Test
    fun sharedVideoLinkOpensTheWatchPage() {
        var handled = false
        compose.setContent { NeptubeRoot(container, link = DeepLink.Video("dQw4w9WgXcQ"), onLinkHandled = { handled = true }) }
        compose.waitForIdle()
        assertTrue(handled)
        val state = container.player.state.value
        assertEquals("dQw4w9WgXcQ", state.video?.id)
        assertTrue(state.expanded)
        // The watch page is up: its Up next section only exists there.
        assertTrue(compose.onAllNodesWithText("Up next").fetchSemanticsNodes().isNotEmpty())
    }

    @Test
    fun backClosesTheWatchPageIntoTheMiniPlayer() {
        compose.setContent { NeptubeRoot(container, link = DeepLink.Video("dQw4w9WgXcQ")) }
        compose.waitForIdle()
        assertTrue(container.player.state.value.expanded)

        Espresso.pressBack()
        compose.waitForIdle()
        assertTrue(!container.player.state.value.expanded)
        // Still on Home underneath, with nothing left of the watch page.
        compose.onNodeWithText("Neptube").assertIsDisplayed()
        assertTrue(compose.onAllNodesWithText("Up next").fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun backStepsOutOfASettingsPageThenOutOfSettings() {
        compose.setContent { NeptubeRoot(container) }
        compose.onNodeWithContentDescription("Settings").performClick()
        compose.onNodeWithText("Playback").performClick()
        compose.onNodeWithText("Highest quality").assertIsDisplayed()

        Espresso.pressBack()
        compose.waitForIdle()
        compose.onNodeWithText("Appearance").assertIsDisplayed()
        assertTrue(compose.onAllNodesWithText("Highest quality").fetchSemanticsNodes().isEmpty())

        Espresso.pressBack()
        compose.waitForIdle()
        compose.onNodeWithText("Neptube").assertIsDisplayed()
    }

    @Test
    fun sharedShortsLinkOpensTheShortsPlayer() {
        compose.setContent { NeptubeRoot(container, link = DeepLink.Short("abcdefghijk")) }
        compose.waitForIdle()
        val state = container.player.state.value
        assertEquals("abcdefghijk", state.video?.id)
        assertTrue(state.shorts)
        assertTrue(!state.expanded)
        compose.onNodeWithContentDescription("Back").assertExists()
    }
}
