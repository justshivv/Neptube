package app.neptube.player

import app.neptube.data.model.AudioKind
import app.neptube.data.model.AudioOption
import app.neptube.data.model.StreamOption
import kotlinx.coroutines.coroutineScope
import android.content.ComponentName
import android.content.Context
import android.net.Uri
import android.os.Bundle
import androidx.annotation.OptIn
import androidx.compose.runtime.Immutable
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import app.neptube.data.LibraryRepository
import app.neptube.data.model.SkipSegment
import app.neptube.data.model.StreamDetails
import app.neptube.data.model.VideoItem
import app.neptube.data.model.qualityTier
import app.neptube.data.model.FeedEntry
import app.neptube.data.settings.SettingsStore
import app.neptube.data.settings.SkipCategory
import app.neptube.data.sponsorblock.SponsorBlockClient
import app.neptube.data.youtube.YouTubeRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.guava.await
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

@Immutable
data class PlayerUiState(
    val video: VideoItem? = null,
    val details: StreamDetails? = null,
    val loading: Boolean = false,
    val error: String? = null,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val ended: Boolean = false,
    val positionMs: Long = 0,
    val durationMs: Long = 0,
    val bufferedMs: Long = 0,
    val speed: Float = 1f,
    val audioOnly: Boolean = false,
    /** Heights the current stream offers, tallest first. */
    val availableHeights: List<Int> = emptyList(),
    /** The quality on screen right now, or 0 before the first frame. */
    val playingHeight: Int = 0,
    /** Tallest height the player may pick; 0 means no limit. */
    val maxHeight: Int = 0,
    val videoAspect: Float = 16f / 9f,
    val segments: List<SkipSegment> = emptyList(),
    /** True while the full watch page is on screen, false when shrunk to the mini player. */
    val expanded: Boolean = false,
    /** Videos to continue with, in order, when playback was started from a playlist. */
    val queue: List<VideoItem> = emptyList(),
    /** True while the Shorts pager owns playback: it loops, and has no watch page or mini player. */
    val shorts: Boolean = false,
) {
    val hasMedia: Boolean get() = video != null
    val progress: Float get() = if (durationMs > 0) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
    val upNext: VideoItem?
        get() {
            val index = queue.indexOfFirst { it.id == video?.id }
            if (index >= 0 && index < queue.lastIndex) return queue[index + 1]
            return details?.related?.firstNotNullOfOrNull { (it as? FeedEntry.Video)?.video }
        }
}

sealed interface PlayerEvent {
    data class Skipped(val category: String, val toMs: Long) : PlayerEvent
}

/**
 * The one place the UI talks to for playback. Resolves a video into a stream, hands it to
 * [PlaybackService] through a media controller, and mirrors player state into [state].
 */
@OptIn(UnstableApi::class)
class PlayerController(
    private val context: Context,
    private val youtube: YouTubeRepository,
    private val library: LibraryRepository,
    private val sponsorBlock: SponsorBlockClient,
    private val settings: SettingsStore,
    private val media: MediaCache,
    private val scope: CoroutineScope,
) {
    private val _state = MutableStateFlow(PlayerUiState())
    val state: StateFlow<PlayerUiState> = _state.asStateFlow()

    private val _player = MutableStateFlow<Player?>(null)
    /** The live player, for attaching a video surface. Null until something has been played. */
    val player: StateFlow<Player?> = _player.asStateFlow()

    private val _events = MutableSharedFlow<PlayerEvent>(extraBufferCapacity = 4)
    val events: SharedFlow<PlayerEvent> = _events.asSharedFlow()

    private var controller: MediaController? = null
    private var loadJob: Job? = null
    private var tickJob: Job? = null
    private val skipped = mutableSetOf<SkipSegment>()
    private val prefetched = LinkedHashMap<String, Deferred<StreamDetails>>()

    /** True while the current video plays from plain files, where each quality is its own file. */
    private var fromFiles = false

    /** For a manifest: quality name to the tallest frame height offered under it. */
    private var trackHeights: Map<Int, Int> = emptyMap()
    private var lastSavedPositionMs = 0L

    private val listener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) = _state.update { it.copy(isPlaying = isPlaying) }

        override fun onPlaybackStateChanged(playbackState: Int) {
            _state.update {
                it.copy(
                    isBuffering = playbackState == Player.STATE_BUFFERING,
                    ended = playbackState == Player.STATE_ENDED,
                )
            }
            if (playbackState == Player.STATE_READY) syncPosition()
            if (playbackState == Player.STATE_ENDED) onEnded()
        }

        override fun onPlayerError(error: PlaybackException) {
            _state.update { it.copy(error = describe(error), isBuffering = false) }
        }

        override fun onTracksChanged(tracks: Tracks) {
            // Playing from files, there is one track; the choices are the other files instead.
            if (fromFiles) return
            // Quality name -> the tallest frame that goes by it, which is what the player limits by.
            trackHeights = tracks.groups
                .filter { it.type == C.TRACK_TYPE_VIDEO }
                .flatMap { group -> (0 until group.length).map { group.getTrackFormat(it) } }
                .filter { it.height > 0 }
                .groupBy({ qualityTier(it.width, it.height) }, { it.height })
                .mapValues { it.value.max() }
            _state.update { it.copy(availableHeights = trackHeights.keys.sortedDescending()) }
            val state = _state.value
            controller?.let { player ->
                val wanted = frameLimit(state.maxHeight)
                if (player.trackSelectionParameters.maxVideoHeight != wanted) applyTrackLimits(player, state.maxHeight, state.audioOnly)
            }
        }

        override fun onVideoSizeChanged(videoSize: VideoSize) {
            if (videoSize.width > 0 && videoSize.height > 0) {
                val aspect = videoSize.width * videoSize.pixelWidthHeightRatio / videoSize.height
                _state.update { it.copy(videoAspect = aspect.coerceIn(0.5f, 2.4f), playingHeight = qualityTier(videoSize.width, videoSize.height)) }
            }
        }
    }

    /**
     * Gets a video that is likely to be played next ready: its streams are looked up, and with
     * [warm] its opening seconds are downloaded too, so the swipe to it starts playing at once.
     */
    fun prefetch(video: VideoItem, warm: Boolean = false) {
        if (video.id in prefetched || _state.value.video?.id == video.id) return
        if (prefetched.size >= PREFETCH_LIMIT) prefetched.remove(prefetched.keys.first())?.cancel()
        prefetched[video.id] = scope.async {
            youtube.stream(video.id).also { details -> if (warm) scope.launch { warmStart(details) } }
        }
    }

    private suspend fun warmStart(details: StreamDetails) {
        val files = details.files(settings.current().maxVideoHeight) ?: return
        coroutineScope {
            files.video?.let { launch { media.warm(it.url, openingBytes(it.bitrate)) } }
            files.audio?.let { launch { media.warm(it.url, AUDIO_WARM_BYTES) } }
        }
    }

    /** About three seconds of picture, within sensible bounds when the bitrate is unknown or odd. */
    private fun openingBytes(bitrate: Int): Long =
        if (bitrate <= 0) 1_000_000L else (bitrate / 8L * 3).coerceIn(400_000L, 2_500_000L)

    /**
     * Plays [video]. With [shorts] the video loops and stays inside the Shorts pager; otherwise the
     * watch page opens and [queue] decides what follows.
     */
    fun play(video: VideoItem, queue: List<VideoItem> = _state.value.queue, shorts: Boolean = false) {
        loadJob?.cancel()
        skipped.clear()
        lastSavedPositionMs = 0
        _state.update {
            PlayerUiState(
                video = video,
                loading = true,
                expanded = !shorts,
                speed = if (shorts) 1f else it.speed,
                audioOnly = it.audioOnly,
                maxHeight = it.maxHeight,
                queue = if (shorts) emptyList() else queue,
                shorts = shorts,
                videoAspect = if (shorts) 9f / 16f else 16f / 9f,
            )
        }

        loadJob = scope.launch {
            try {
                val prefs = settings.current()
                val player = connect()
                player.stop()
                player.clearMediaItems()

                val ready = prefetched.remove(video.id)
                val details = ready?.let { runCatching { it.await() }.getOrNull() } ?: youtube.stream(video.id)
                // Lists sometimes carry less than the watch page knows; keep whichever is richer.
                val merged = details.video.copy(
                    channelAvatarUrl = details.video.channelAvatarUrl ?: video.channelAvatarUrl,
                    // A short keeps its upright frame; the stream only knows the sideways thumbnail.
                    thumbnailUrl = (if (shorts) video.thumbnailUrl else null) ?: details.video.thumbnailUrl ?: video.thumbnailUrl,
                    isShort = shorts || video.isShort,
                )
                // Shorts play from plain files: sharp from the first frame, and what was preloaded is used.
                val item = details.toMediaItem(merged, prefs.maxVideoHeight, preferFiles = shorts)
                    ?: throw IllegalStateException("YouTube returned no playable stream for this video.")

                val state = _state.value
                val maxHeight = if (state.maxHeight != 0) state.maxHeight else prefs.maxVideoHeight
                val speed = if (state.speed != 1f) state.speed else prefs.playbackSpeed
                fromFiles = details.playsFromFiles(preferFiles = shorts)
                trackHeights = emptyMap()
                _state.update {
                    it.copy(
                        video = merged,
                        details = details,
                        loading = false,
                        maxHeight = maxHeight,
                        speed = speed,
                        playingHeight = 0,
                        availableHeights = if (fromFiles) details.fileHeights() else emptyList(),
                    )
                }

                val resumeAt = if (shorts) 0L else library.resumePosition(video.id).takeIf { position ->
                    val durationMs = merged.durationSeconds * 1000
                    !merged.isLive && position > 5_000 && (durationMs <= 0 || position < durationMs - 15_000)
                } ?: 0L

                applyTrackLimits(player, maxHeight, state.audioOnly && !shorts)
                player.repeatMode = if (shorts) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
                player.setPlaybackSpeed(if (merged.isLive || shorts) 1f else speed)
                player.setMediaItem(item, resumeAt)
                player.prepare()
                player.play()
                startTicker()

                library.recordWatch(merged, resumeAt)
                if (prefs.sponsorBlockEnabled && !merged.isLive && !shorts) loadSegments(video.id, prefs.skipCategories)
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (failure: Exception) {
                _state.update { it.copy(loading = false, error = describe(failure)) }
            }
        }
    }

    fun retry() {
        val state = _state.value
        state.video?.let { play(it, state.queue, state.shorts) }
    }

    fun togglePlay() {
        val player = controller ?: return
        when {
            player.playbackState == Player.STATE_ENDED -> {
                player.seekTo(0)
                player.play()
            }
            player.isPlaying -> player.pause()
            else -> player.play()
        }
    }

    fun pause() {
        controller?.pause()
    }

    fun seekTo(positionMs: Long) {
        val player = controller ?: return
        player.seekTo(positionMs.coerceAtLeast(0))
        _state.update { it.copy(positionMs = positionMs.coerceAtLeast(0)) }
    }

    fun seekBy(deltaMs: Long) {
        val player = controller ?: return
        val duration = player.duration.takeIf { it != C.TIME_UNSET } ?: Long.MAX_VALUE
        seekTo((player.currentPosition + deltaMs).coerceIn(0, duration))
    }

    fun setSpeed(speed: Float) {
        controller?.setPlaybackSpeed(speed)
        _state.update { it.copy(speed = speed) }
    }

    fun setMaxHeight(height: Int) {
        val before = _state.value
        _state.update { it.copy(maxHeight = height) }
        val player = controller ?: return
        applyTrackLimits(player, height, before.audioOnly)

        // A file has one quality, so another quality means another file, picked up where this one is.
        val details = before.details
        val video = before.video
        if (!fromFiles || details == null || video == null) return
        if (details.files(height)?.video?.url == details.files(before.maxHeight)?.video?.url) return
        val item = details.toMediaItem(video, height, preferFiles = before.shorts) ?: return
        player.setMediaItem(item, player.currentPosition.coerceAtLeast(0))
        player.prepare()
    }

    fun setAudioOnly(on: Boolean) {
        _state.update { it.copy(audioOnly = on) }
        controller?.let { applyTrackLimits(it, _state.value.maxHeight, on) }
    }

    fun setExpanded(expanded: Boolean) = _state.update { it.copy(expanded = expanded) }

    fun playNext() {
        _state.value.upNext?.let { play(it) }
    }

    /** Stops playback and clears the player. The service shuts itself down once idle. */
    fun close() {
        loadJob?.cancel()
        tickJob?.cancel()
        persistPosition()
        controller?.run {
            stop()
            clearMediaItems()
        }
        _state.update { PlayerUiState(speed = it.speed, audioOnly = it.audioOnly, maxHeight = it.maxHeight) }
    }

    /** Called when the app leaves the foreground with background playback turned off. */
    fun onAppBackgrounded() {
        scope.launch {
            val state = _state.value
            if (state.shorts || (!settings.current().backgroundPlayback && !state.audioOnly)) pause()
            persistPosition()
        }
    }

    private suspend fun connect(): MediaController {
        controller?.let { if (it.isConnected) return it }
        val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
        val connected = MediaController.Builder(context, token).buildAsync().await()
        connected.addListener(listener)
        controller = connected
        _player.value = connected
        return connected
    }

    /** The frame height that stands for a quality limit among the tracks on offer. */
    private fun frameLimit(maxHeight: Int): Int = when {
        maxHeight <= 0 -> Int.MAX_VALUE
        else -> trackHeights.filterKeys { it <= maxHeight }.values.maxOrNull() ?: maxHeight
    }

    private fun applyTrackLimits(player: Player, maxHeight: Int, audioOnly: Boolean) {
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .setMaxVideoSize(Int.MAX_VALUE, frameLimit(maxHeight))
            .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, audioOnly)
            // In a manifest with several audio tracks, the main one is the original sound.
            .setPreferredAudioRoleFlags(C.ROLE_FLAG_MAIN)
            .build()
    }

    private fun loadSegments(videoId: String, categories: Set<String>) {
        scope.launch {
            val segments = runCatching { sponsorBlock.segments(videoId, categories) }.getOrDefault(emptyList())
            if (_state.value.video?.id == videoId) _state.update { it.copy(segments = segments) }
        }
    }

    private fun startTicker() {
        tickJob?.cancel()
        tickJob = scope.launch {
            while (isActive) {
                syncPosition()
                skipSegmentIfNeeded()
                val position = _state.value.positionMs
                if (kotlin.math.abs(position - lastSavedPositionMs) > SAVE_INTERVAL_MS) persistPosition()
                delay(TICK_MS)
            }
        }
    }

    private fun syncPosition() {
        val player = controller ?: return
        val duration = player.duration.takeIf { it != C.TIME_UNSET && it > 0 } ?: 0L
        _state.update {
            it.copy(
                positionMs = player.currentPosition.coerceAtLeast(0),
                durationMs = duration,
                bufferedMs = player.bufferedPosition.coerceAtLeast(0),
            )
        }
    }

    private fun skipSegmentIfNeeded() {
        val player = controller ?: return
        if (!player.isPlaying) return
        val position = player.currentPosition
        val segment = _state.value.segments.firstOrNull {
            it !in skipped && position >= it.startMs && position < it.endMs - SKIP_GUARD_MS
        } ?: return

        // Each segment is skipped once, so seeking back into it on purpose still works.
        skipped += segment
        val duration = player.duration.takeIf { it != C.TIME_UNSET } ?: Long.MAX_VALUE
        val target = segment.endMs.coerceAtMost(duration)
        player.seekTo(target)
        _events.tryEmit(PlayerEvent.Skipped(SkipCategory.byId(segment.category)?.label ?: segment.category, target))
    }

    private fun onEnded() {
        val video = _state.value.video ?: return
        if (_state.value.shorts) return
        scope.launch {
            library.savePosition(video.id, 0)
            if (settings.current().autoplayNext && _state.value.video?.id == video.id) playNext()
        }
    }

    private fun persistPosition() {
        val state = _state.value
        val video = state.video ?: return
        if (video.isLive || state.shorts || state.positionMs <= 0) return
        lastSavedPositionMs = state.positionMs
        scope.launch { library.savePosition(video.id, state.positionMs) }
    }

    private fun describe(error: Throwable): String = when {
        error is PlaybackException && error.errorCode in NETWORK_ERRORS ->
            "Couldn't reach YouTube. Check your connection and try again."
        error is PlaybackException && error.errorCode == PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS ->
            "YouTube refused the stream. Try again in a moment."
        error is PlaybackException -> "This video couldn't be played (${error.errorCodeName})."
        error is java.io.IOException -> "Couldn't reach YouTube. Check your connection and try again."
        else -> error.message?.takeIf { it.isNotBlank() } ?: "This video couldn't be loaded."
    }

    private companion object {
        const val TICK_MS = 400L
        const val PREFETCH_LIMIT = 4
        const val AUDIO_WARM_BYTES = 200_000L
        const val SAVE_INTERVAL_MS = 10_000L
        const val SKIP_GUARD_MS = 600L
        val NETWORK_ERRORS = setOf(
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT,
        )
    }
}

/**
 * Picks the best source the stream offers: an adaptive HLS or DASH manifest when there is one
 * (the player then switches quality by itself), otherwise a matching video and audio file.
 */
internal fun StreamDetails.toMediaItem(video: VideoItem, maxHeight: Int, preferFiles: Boolean = false): MediaItem? {
    val files = files(maxHeight)
    val (uri, mimeType) = when {
        playsFromFiles(preferFiles) && files != null -> files.uri() to null
        !hlsUrl.isNullOrEmpty() -> Uri.parse(hlsUrl) to MimeTypes.APPLICATION_M3U8
        !dashUrl.isNullOrEmpty() -> Uri.parse(dashUrl) to MimeTypes.APPLICATION_MPD
        else -> return null
    }

    val metadata = MediaMetadata.Builder()
        .setTitle(video.title)
        .setArtist(video.channelName)
        .setArtworkUri(video.thumbnailUrl?.let(Uri::parse))
        .setMediaType(MediaMetadata.MEDIA_TYPE_VIDEO)
        .build()

    val request = MediaItem.RequestMetadata.Builder()
        .setMediaUri(uri)
        .setExtras(Bundle().apply { putString(PlaybackService.EXTRA_MIME_TYPE, mimeType) })
        .build()

    return MediaItem.Builder()
        .setMediaId(video.id)
        .setUri(uri)
        .setMimeType(mimeType)
        .setMediaMetadata(metadata)
        .setRequestMetadata(request)
        .build()
}

/**
 * Whether this stream is played from plain files instead of a manifest. A manifest lists every
 * dub and the player cannot tell which one is the original, so dubbed videos use files, where
 * the choice is ours. So do Shorts ([preferFiles]) and streams that have no manifest.
 */
internal fun StreamDetails.playsFromFiles(preferFiles: Boolean): Boolean {
    val dubbed = audioStreams.any { it.kind != AudioKind.Only }
    val noManifest = hlsUrl.isNullOrEmpty() && dashUrl.isNullOrEmpty()
    return ((preferFiles || dubbed) && videoStreams.isNotEmpty()) || (noManifest && files(0) != null)
}

/** The qualities there is a file for, best first. */
internal fun StreamDetails.fileHeights(): List<Int> = videoStreams.map { it.height }.filter { it > 0 }.distinct().sortedDescending()

/** The picture file and the sound file to play together. [audio] is null when the picture carries its own sound. */
internal class StreamFiles(val video: StreamOption?, val audio: AudioOption?) {
    fun uri(): Uri = when {
        video != null && audio == null -> Uri.parse(video.url)
        else -> Uri.Builder()
            .scheme(PlaybackService.MERGED_SCHEME)
            .authority("stream")
            .apply {
                video?.let { appendQueryParameter(PlaybackService.PARAM_VIDEO, it.url) }
                audio?.let { appendQueryParameter(PlaybackService.PARAM_AUDIO, it.url) }
            }
            .build()
    }
}

/** The best plain files within [maxHeight], or null when the stream offers none. */
internal fun StreamDetails.files(maxHeight: Int): StreamFiles? {
    val limit = if (maxHeight > 0) maxHeight else Int.MAX_VALUE
    // H.264 decodes in hardware on practically every phone; prefer it when heights tie.
    val picture = videoStreams
        .filter { it.height <= limit }
        .ifEmpty { videoStreams }
        .maxWithOrNull(compareBy({ it.height }, { it.codec?.startsWith("avc") == true }, { it.bitrate }))
    // Some videos carry dubbed tracks next to the original. The original always wins; a dub
    // is only played when nothing else exists.
    val sound = audioStreams.maxWithOrNull(
        compareBy({ it.kind != AudioKind.Alternative }, { it.kind == AudioKind.Original }, { it.mimeType.contains("mp4") }, { it.bitrate }),
    )
    return when {
        picture == null && sound == null -> null
        picture != null && !picture.videoOnly -> StreamFiles(picture, null)
        else -> StreamFiles(picture, sound)
    }
}
