package app.neptube

import android.content.ComponentName
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.Espresso
import app.neptube.player.PlaybackService
import app.neptube.ui.NeptubeRoot
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Pictures taken part-way through a move between pages, to see how the two pages overlap. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w412dp-h915dp-420dpi")
class TransitionFramesTest {
    @get:Rule
    val compose = createComposeRule()

    private val container get() = ApplicationProvider.getApplicationContext<NeptubeApp>().container

    @Before
    fun setUp() {
        val app = ApplicationProvider.getApplicationContext<NeptubeApp>()
        shadowOf(app).declareComponentUnbindable(ComponentName(app, PlaybackService::class.java))
        installFakeArtwork()
    }

    @Test
    fun pagesStayWholeWhileOneSlidesOverTheOther() {
        compose.setContent { NeptubeRoot(container) }
        compose.onNodeWithText("Library").performClick()
        compose.waitForIdle()

        compose.mainClock.autoAdvance = false
        compose.onNodeWithText("Channels").performClick()
        compose.mainClock.advanceTimeBy(90)
        compose.onRoot().captureRoboImage("build/screenshots/move-forward.png")
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()

        compose.mainClock.autoAdvance = false
        compose.onNodeWithContentDescription("Back").performClick()
        compose.mainClock.advanceTimeBy(90)
        compose.onRoot().captureRoboImage("build/screenshots/move-back.png")
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()

        compose.onNodeWithContentDescription("Settings").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Playback").performClick()
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        Espresso.pressBack()
        compose.mainClock.advanceTimeBy(90)
        compose.onRoot().captureRoboImage("build/screenshots/move-settings-back.png")
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        compose.onNodeWithText("Appearance").assertExists()
    }
}
