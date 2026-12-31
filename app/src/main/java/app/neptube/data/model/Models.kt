package app.neptube.data.model

import androidx.compose.runtime.Immutable
import kotlinx.serialization.Serializable
import org.schabi.newpipe.extractor.Page

/** A video as it appears in a list. Small enough to pass around and persist. */
@Immutable
@Serializable
data class VideoItem(
    val id: String,
    val title: String,
    val channelName: String = "",
    val channelId: String? = null,
    val thumbnailUrl: String? = null,
    val channelAvatarUrl: String? = null,
    val durationSeconds: Long = -1,
    val viewCount: Long = -1,
    val uploadedText: String? = null,
    val uploadedAtMillis: Long? = null,
    val isLive: Boolean = false,
    val isShort: Boolean = false,
) {
    val watchUrl: String get() = "https://www.youtube.com/watch?v=$id"
}

@Immutable
data class ChannelItem(
    val id: String,
    val name: String,
    val avatarUrl: String? = null,
    val subscriberCount: Long = -1,
    val description: String? = null,
    val verified: Boolean = false,
)

@Immutable
data class PlaylistItem(
    val id: String,
    val title: String,
    val thumbnailUrl: String? = null,
    val uploaderName: String? = null,
    val videoCount: Long = -1,
)

/** One row of a mixed result list (search results, related items). */
@Immutable
sealed interface FeedEntry {
    val key: String

    data class Video(val video: VideoItem) : FeedEntry {
        override val key get() = "v:${video.id}"
    }

    data class Channel(val channel: ChannelItem) : FeedEntry {
        override val key get() = "c:${channel.id}"
    }

    data class Playlist(val playlist: PlaylistItem) : FeedEntry {
        override val key get() = "p:${playlist.id}"
    }
}

/** Opaque continuation handle for the next page of a list. */
class PageToken internal constructor(internal val page: Page, internal val source: Any)

data class Paged<T>(val items: List<T>, val next: PageToken? = null)

@Immutable
data class StreamOption(
    val url: String,
    val height: Int,
    val fps: Int,
    val mimeType: String,
    val codec: String?,
    val bitrate: Int,
    val videoOnly: Boolean,
)

@Immutable
data class AudioOption(
    val url: String,
    val mimeType: String,
    val codec: String?,
    val bitrate: Int,
    /** What this track is when a video carries several: the original sound, or a dub or description. */
    val kind: AudioKind = AudioKind.Only,
    /** Language tag of the track, when YouTube says. */
    val language: String? = null,
)

enum class AudioKind {
    /** The sound the video was made with. */
    Original,

    /** The video has one track and YouTube does not label it. */
    Only,

    /** A dub, an audio description or another alternative to the original. */
    Alternative,
}

@Immutable
data class CaptionTrack(val url: String, val languageTag: String, val label: String, val mimeType: String)

/** Everything needed to play a video and render its watch page. */
@Immutable
data class StreamDetails(
    val video: VideoItem,
    val descriptionHtml: String,
    val likeCount: Long,
    val subscriberCount: Long,
    val hlsUrl: String?,
    val dashUrl: String?,
    val videoStreams: List<StreamOption>,
    val audioStreams: List<AudioOption>,
    val captions: List<CaptionTrack>,
    val related: List<FeedEntry>,
) {
    val hasPlayableSource: Boolean
        get() = !hlsUrl.isNullOrEmpty() || !dashUrl.isNullOrEmpty() || videoStreams.isNotEmpty() || audioStreams.isNotEmpty()
}

@Immutable
data class ChannelDetails(
    val channel: ChannelItem,
    val bannerUrl: String?,
    val videos: Paged<VideoItem>,
    internal val videosTab: Any?,
    internal val shortsTab: Any? = null,
    internal val liveTab: Any? = null,
    internal val playlistsTab: Any? = null,
) {
    val hasShorts: Boolean get() = shortsTab != null
    val hasLive: Boolean get() = liveTab != null
    val hasPlaylists: Boolean get() = playlistsTab != null
}

/** A list of shorts handed from the screen that listed them to the Shorts pager. */
data class ShortsHandoff(val videos: List<VideoItem> = emptyList(), val index: Int = 0)

/** One batch of the Shorts feed, with the handle for the batch after it. */
data class ShortsPage(val items: List<VideoItem>, val continuation: String?)

@Immutable
data class PlaylistDetails(
    val playlist: PlaylistItem,
    val videos: Paged<VideoItem>,
)

@Immutable
data class Comment(
    val id: String,
    val author: String,
    val authorAvatarUrl: String?,
    val text: String,
    val likeCountText: String?,
    val uploadedText: String?,
    val pinned: Boolean,
    val hearted: Boolean,
    val replyCount: Int,
)

/** A SponsorBlock segment, in milliseconds. */
@Immutable
data class SkipSegment(val startMs: Long, val endMs: Long, val category: String)

/** A topic chip on the home screen. Backed by a YouTube chart when one exists, else by a search. */
@Immutable
data class DiscoverTopic(val id: String, val label: String, val kioskId: String?, val fallbackQuery: String)

val DiscoverTopics = listOf(
    DiscoverTopic("live", "Live", "live", "live now"),
    DiscoverTopic("music", "Music", "trending_music", "new music videos"),
    DiscoverTopic("gaming", "Gaming", "trending_gaming", "gaming"),
    DiscoverTopic("podcasts", "Podcasts", "trending_podcasts_episodes", "podcast full episode"),
    DiscoverTopic("trailers", "Trailers", "trending_movies_and_shows", "official trailer"),
    DiscoverTopic("tech", "Tech", null, "technology review"),
    DiscoverTopic("science", "Science", null, "science explained"),
    DiscoverTopic("cooking", "Cooking", null, "cooking recipe"),
    DiscoverTopic("travel", "Travel", null, "travel documentary 4k"),
)

private val QualityTiers = intArrayOf(144, 240, 360, 480, 720, 1080, 1440, 2160, 4320)

/**
 * The quality a frame size is known by. It is not simply the height: a wide 1920 x 960 video
 * and an upright 1080 x 1920 short are both "1080p".
 */
fun qualityTier(width: Int, height: Int): Int {
    if (width <= 0 || height <= 0) return maxOf(width, height, 0)
    val short = minOf(width, height)
    val long = maxOf(width, height)
    val size = maxOf(short, (long * 9 + 8) / 16)
    return QualityTiers.minBy { kotlin.math.abs(it - size) }
}
