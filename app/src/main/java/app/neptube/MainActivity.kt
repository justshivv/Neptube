package app.neptube

import android.app.PictureInPictureParams
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.util.Rational
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import app.neptube.data.youtube.channelIdFromUrl
import app.neptube.data.youtube.playlistIdFromUrl
import app.neptube.data.youtube.videoIdFromUrl
import app.neptube.player.PlayerUiState
import app.neptube.ui.DeepLink
import app.neptube.ui.NeptubeRoot
import app.neptube.ui.PipHandle
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val container get() = (application as NeptubeApp).container
    private var inPip by mutableStateOf(false)
    private var link by mutableStateOf<DeepLink?>(null)

    private val pipSupported by lazy { packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE) }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) link = parseLink(intent)

        setContent {
            NeptubeRoot(
                container = container,
                pip = PipHandle(available = pipSupported, active = inPip, enter = ::enterPip),
                link = link,
                onLinkHandled = { link = null },
            )
        }

        if (pipSupported) {
            lifecycleScope.launch {
                repeatOnLifecycle(Lifecycle.State.STARTED) {
                    container.player.state.collect { state ->
                        runCatching { setPictureInPictureParams(pipParams(state)) }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        parseLink(intent)?.let { link = it }
    }

    /** Before Android 12 there is no auto-enter flag, so going home is the cue. */
    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S && wantsPip(container.player.state.value)) enterPip()
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        inPip = isInPictureInPictureMode
    }

    private fun enterPip() {
        if (!pipSupported) return
        runCatching { enterPictureInPictureMode(pipParams(container.player.state.value)) }
    }

    private fun wantsPip(state: PlayerUiState) = pipSupported && state.hasMedia && state.isPlaying && !state.audioOnly && !state.shorts

    private fun pipParams(state: PlayerUiState): PictureInPictureParams {
        // The system rejects windows much wider or taller than about 2.39:1.
        val aspect = state.videoAspect.coerceIn(0.42f, 2.39f)
        val builder = PictureInPictureParams.Builder().setAspectRatio(Rational((aspect * 1000).toInt(), 1000))
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            builder.setAutoEnterEnabled(wantsPip(state))
            builder.setSeamlessResizeEnabled(true)
        }
        return builder.build()
    }

    /** Understands tapped YouTube links and text shared from other apps. */
    private fun parseLink(intent: Intent?): DeepLink? {
        val text = when (intent?.action) {
            Intent.ACTION_VIEW -> intent.dataString
            Intent.ACTION_SEND -> intent.getStringExtra(Intent.EXTRA_TEXT)
            else -> null
        } ?: return null
        val url = Regex("""https?://\S+""").find(text)?.value ?: return null
        if (!Regex("""^https?://([\w-]+\.)?(youtube\.com|youtu\.be|youtube-nocookie\.com)/""").containsMatchIn(url)) return null

        videoIdFromUrl(url)?.let { return if ("/shorts/" in url) DeepLink.Short(it) else DeepLink.Video(it) }
        playlistIdFromUrl(url)?.let { return DeepLink.Playlist(it) }
        if (Regex("""/(channel/|c/|user/|@)""").containsMatchIn(url)) {
            channelIdFromUrl(url)?.let { return DeepLink.Channel(it) }
        }
        return null
    }
}
