package app.neptube.player

import android.app.PendingIntent
import android.content.Intent
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.drm.DrmSessionManagerProvider
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import app.neptube.MainActivity
import app.neptube.NeptubeApp
import app.neptube.data.youtube.OkHttpDownloader
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture

/**
 * Owns the ExoPlayer instance and its media session, so playback keeps going with the screen
 * off or the app in the background and shows up in the system media controls.
 */
@OptIn(UnstableApi::class)
class PlaybackService : MediaSessionService() {
    private var session: MediaSession? = null

    override fun onCreate() {
        super.onCreate()
        val http = (application as NeptubeApp).container.mediaHttpClient
        val dataSourceFactory = DefaultDataSource.Factory(
            this,
            OkHttpDataSource.Factory(http).setUserAgent(OkHttpDownloader.USER_AGENT),
        )

        val player = ExoPlayer.Builder(this)
            .setMediaSourceFactory(NeptubeMediaSourceFactory(dataSourceFactory))
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                    .build(),
                /* handleAudioFocus = */ true,
            )
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .setSeekBackIncrementMs(10_000)
            .setSeekForwardIncrementMs(10_000)
            .build()

        val openApp = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        session = MediaSession.Builder(this, player)
            .setSessionActivity(openApp)
            .setCallback(SessionCallback())
            .build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = session?.player
        if (player == null || !player.playWhenReady || player.mediaItemCount == 0) stopSelf()
    }

    override fun onDestroy() {
        session?.run {
            player.release()
            release()
        }
        session = null
        super.onDestroy()
    }

    private class SessionCallback : MediaSession.Callback {
        /**
         * Media items lose their playback URI when they cross from the controller to the session.
         * The controller sends it in the request metadata instead, and it is restored here.
         */
        override fun onAddMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: List<MediaItem>,
        ): ListenableFuture<List<MediaItem>> = Futures.immediateFuture(
            mediaItems.map { item ->
                val uri = item.requestMetadata.mediaUri ?: return@map item
                item.buildUpon()
                    .setUri(uri)
                    .setMimeType(item.requestMetadata.extras?.getString(EXTRA_MIME_TYPE))
                    .build()
            },
        )
    }

    companion object {
        const val EXTRA_MIME_TYPE = "app.neptube.mime"
        const val MERGED_SCHEME = "neptube-merged"
        const val PARAM_VIDEO = "v"
        const val PARAM_AUDIO = "a"
    }
}

/**
 * Plays ordinary URLs through Media3's default factory, and understands one extra URI form:
 * a separate video-only and audio-only file that have to be played together. YouTube serves
 * most formats that way when no adaptive manifest is available.
 */
@OptIn(UnstableApi::class)
private class NeptubeMediaSourceFactory(dataSourceFactory: DataSource.Factory) : MediaSource.Factory {
    private val default = DefaultMediaSourceFactory(dataSourceFactory)
    private val progressive = ProgressiveMediaSource.Factory(dataSourceFactory)

    override fun createMediaSource(mediaItem: MediaItem): MediaSource {
        val uri = mediaItem.localConfiguration?.uri
        if (uri?.scheme != PlaybackService.MERGED_SCHEME) return default.createMediaSource(mediaItem)

        val parts = listOfNotNull(
            uri.getQueryParameter(PlaybackService.PARAM_VIDEO),
            uri.getQueryParameter(PlaybackService.PARAM_AUDIO),
        ).map { progressive.createMediaSource(mediaItem.buildUpon().setUri(it).setMimeType(null).build()) }

        return when (parts.size) {
            0 -> default.createMediaSource(mediaItem)
            1 -> parts.single()
            else -> MergingMediaSource(/* adjustPeriodTimeOffsets = */ true, *parts.toTypedArray())
        }
    }

    override fun setDrmSessionManagerProvider(provider: DrmSessionManagerProvider): MediaSource.Factory = apply {
        default.setDrmSessionManagerProvider(provider)
        progressive.setDrmSessionManagerProvider(provider)
    }

    override fun setLoadErrorHandlingPolicy(policy: LoadErrorHandlingPolicy): MediaSource.Factory = apply {
        default.setLoadErrorHandlingPolicy(policy)
        progressive.setLoadErrorHandlingPolicy(policy)
    }

    override fun getSupportedTypes(): IntArray = default.supportedTypes
}
