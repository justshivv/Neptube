package app.neptube.data.youtube

import app.neptube.data.model.ChannelItem
import app.neptube.data.model.Comment
import app.neptube.data.model.FeedEntry
import app.neptube.data.model.PlaylistItem
import app.neptube.data.model.VideoItem
import org.schabi.newpipe.extractor.Image
import org.schabi.newpipe.extractor.InfoItem
import org.schabi.newpipe.extractor.channel.ChannelInfoItem
import org.schabi.newpipe.extractor.comments.CommentsInfoItem
import org.schabi.newpipe.extractor.playlist.PlaylistInfoItem
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import org.schabi.newpipe.extractor.stream.StreamType

private val VIDEO_ID = Regex("""(?:v=|/shorts/|/live/|/embed/|youtu\.be/)([A-Za-z0-9_-]{11})""")
private val PLAYLIST_ID = Regex("""[?&]list=([A-Za-z0-9_-]+)""")

fun videoIdFromUrl(url: String): String? = VIDEO_ID.find(url)?.groupValues?.get(1)

fun playlistIdFromUrl(url: String): String? = PLAYLIST_ID.find(url)?.groupValues?.get(1)

/** Channels are keyed by their UC… id when the URL has one, otherwise by the URL itself. */
fun channelIdFromUrl(url: String?): String? {
    if (url.isNullOrBlank()) return null
    val marker = "/channel/"
    val index = url.indexOf(marker)
    if (index < 0) return url
    return url.substring(index + marker.length).substringBefore('/').substringBefore('?')
}

fun channelUrl(id: String): String =
    if (id.startsWith("http")) id else "https://www.youtube.com/channel/$id"

fun playlistUrl(id: String): String = "https://www.youtube.com/playlist?list=$id"

/** Largest image that is not wastefully big for a phone-width thumbnail. */
fun List<Image>.best(maxWidth: Int = 1280): String? {
    if (isEmpty()) return null
    val sized = filter { it.width > 0 }
    if (sized.isEmpty()) return last().url
    return (sized.filter { it.width <= maxWidth }.maxByOrNull { it.width } ?: sized.minBy { it.width }).url
}

fun StreamInfoItem.toVideoItem(): VideoItem? {
    val id = videoIdFromUrl(url) ?: return null
    val live = streamType == StreamType.LIVE_STREAM || streamType == StreamType.AUDIO_LIVE_STREAM
    return VideoItem(
        id = id,
        title = name.orEmpty(),
        channelName = uploaderName.orEmpty(),
        channelId = channelIdFromUrl(uploaderUrl),
        thumbnailUrl = thumbnails.best() ?: "https://i.ytimg.com/vi/$id/hqdefault.jpg",
        channelAvatarUrl = uploaderAvatars.best(176),
        durationSeconds = duration,
        viewCount = viewCount,
        uploadedText = textualUploadDate,
        uploadedAtMillis = runCatching { uploadDate?.instant?.toEpochMilli() }.getOrNull(),
        isLive = live,
        isShort = isShortFormContent,
    )
}

fun ChannelInfoItem.toChannelItem(): ChannelItem? {
    val id = channelIdFromUrl(url) ?: return null
    return ChannelItem(
        id = id,
        name = name.orEmpty(),
        avatarUrl = thumbnails.best(240),
        subscriberCount = subscriberCount,
        description = description,
        verified = isVerified,
    )
}

fun PlaylistInfoItem.toPlaylistItem(): PlaylistItem? {
    val id = playlistIdFromUrl(url) ?: return null
    return PlaylistItem(
        id = id,
        title = name.orEmpty(),
        thumbnailUrl = thumbnails.best(),
        uploaderName = uploaderName,
        videoCount = streamCount,
    )
}

fun InfoItem.toFeedEntry(): FeedEntry? = when (this) {
    is StreamInfoItem -> toVideoItem()?.let(FeedEntry::Video)
    is ChannelInfoItem -> toChannelItem()?.let(FeedEntry::Channel)
    is PlaylistInfoItem -> toPlaylistItem()?.let(FeedEntry::Playlist)
    else -> null
}

fun CommentsInfoItem.toComment(): Comment = Comment(
    id = commentId ?: url.orEmpty(),
    author = uploaderName.orEmpty(),
    authorAvatarUrl = uploaderAvatars.best(120),
    text = htmlToPlainText(commentText?.content.orEmpty()),
    likeCountText = textualLikeCount?.takeIf { it.isNotBlank() },
    uploadedText = textualUploadDate,
    pinned = isPinned,
    hearted = isHeartedByUploader,
    replyCount = replyCount,
)

private val BREAK = Regex("(?i)<br\\s*/?>")
private val TAG = Regex("<[^>]+>")

fun htmlToPlainText(html: String): String =
    html.replace(BREAK, "\n")
        .replace(TAG, "")
        .replace("&amp;", "&")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace("&#39;", "'")
        .replace("&nbsp;", " ")
        .trim()

/** "3 days ago" for a moment in the past, in the same words YouTube's own lists use. */
internal fun relativeAge(thenMillis: Long, nowMillis: Long = System.currentTimeMillis()): String {
    val minutes = ((nowMillis - thenMillis) / 60_000).coerceAtLeast(0)
    fun ago(count: Long, unit: String) = if (count == 1L) "1 $unit ago" else "$count ${unit}s ago"
    val day = 60L * 24
    return when {
        minutes < 1 -> "Just now"
        minutes < 60 -> ago(minutes, "minute")
        minutes < day -> ago(minutes / 60, "hour")
        minutes < day * 7 -> ago(minutes / day, "day")
        minutes < day * 30 -> ago(minutes / (day * 7), "week")
        minutes < day * 365 -> ago(minutes / (day * 30), "month")
        else -> ago(minutes / (day * 365), "year")
    }
}

/**
 * What to show as a video's age. Lists give a readable text such as "3 days ago", but a video's
 * own page gives a machine timestamp, which is turned into the same kind of text here.
 */
internal fun uploadLabel(text: String?, atMillis: Long?, nowMillis: Long = System.currentTimeMillis()): String? {
    val machine = text == null || Regex("""^\d{4}-\d{2}-\d{2}""").containsMatchIn(text)
    return if (machine && atMillis != null) relativeAge(atMillis, nowMillis) else text
}
