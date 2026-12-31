package app.neptube.data.youtube

import app.neptube.data.model.AudioKind
import org.schabi.newpipe.extractor.stream.AudioTrackType
import app.neptube.data.model.AudioOption
import app.neptube.data.model.CaptionTrack
import app.neptube.data.model.ChannelDetails
import app.neptube.data.model.ChannelItem
import app.neptube.data.model.Comment
import app.neptube.data.model.DiscoverTopic
import app.neptube.data.model.FeedEntry
import app.neptube.data.model.PageToken
import app.neptube.data.model.Paged
import app.neptube.data.model.PlaylistDetails
import app.neptube.data.model.PlaylistItem
import app.neptube.data.model.ShortsPage
import app.neptube.data.model.StreamDetails
import app.neptube.data.model.StreamOption
import app.neptube.data.model.VideoItem
import app.neptube.data.model.qualityTier
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.grack.nanojson.JsonObject
import com.grack.nanojson.JsonWriter
import okhttp3.OkHttpClient
import org.schabi.newpipe.extractor.InfoItem
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.Page
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.channel.ChannelInfo
import org.schabi.newpipe.extractor.channel.tabs.ChannelTabInfo
import org.schabi.newpipe.extractor.channel.tabs.ChannelTabs
import org.schabi.newpipe.extractor.comments.CommentsInfo
import org.schabi.newpipe.extractor.feed.FeedInfo
import org.schabi.newpipe.extractor.kiosk.KioskInfo
import org.schabi.newpipe.extractor.linkhandler.ListLinkHandler
import org.schabi.newpipe.extractor.localization.ContentCountry
import org.schabi.newpipe.extractor.localization.Localization
import org.schabi.newpipe.extractor.playlist.PlaylistInfo
import org.schabi.newpipe.extractor.search.SearchInfo
import org.schabi.newpipe.extractor.services.youtube.YoutubeParsingHelper
import org.schabi.newpipe.extractor.stream.DeliveryMethod
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import org.schabi.newpipe.extractor.stream.StreamType
import java.util.Locale

enum class SearchFilter(val label: String, internal val contentFilter: String) {
    All("All", "all"),
    Videos("Videos", "videos"),
    Channels("Channels", "channels"),
    Playlists("Playlists", "playlists"),
}

/**
 * Read-only access to YouTube through NewPipeExtractor. No API key, no account, no ads:
 * the extractor talks to the same endpoints the official clients use and returns plain data.
 */
class YouTubeRepository(
    client: OkHttpClient,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) {
    private val service get() = ServiceList.YouTube
    private val localization: Localization
    private val country: ContentCountry

    init {
        val locale = Locale.getDefault()
        localization = Localization(locale.language.ifBlank { "en" }, locale.country.ifBlank { "US" })
        country = ContentCountry(locale.country.ifBlank { "US" })
        NewPipe.init(OkHttpDownloader(client), localization, country)
    }

    suspend fun discover(topic: DiscoverTopic): Paged<VideoItem> = withContext(io) {
        val fromChart = topic.kioskId?.let { kioskId ->
            runCatching {
                val url = service.kioskList.getListLinkHandlerFactoryByType(kioskId).fromId(kioskId).url
                val info = KioskInfo.getInfo(service, url)
                Paged(info.relatedItems.videos(), kioskToken(url, info.nextPage))
            }.getOrNull()
        }
        if (fromChart != null && fromChart.items.isNotEmpty()) return@withContext fromChart

        val handler = service.searchQHFactory.fromQuery(topic.fallbackQuery, listOf(SearchFilter.Videos.contentFilter), "")
        val info = SearchInfo.getInfo(service, handler)
        Paged(info.relatedItems.videos(), searchToken(topic.fallbackQuery, SearchFilter.Videos, info.nextPage))
    }

    suspend fun search(query: String, filter: SearchFilter): Paged<FeedEntry> = withContext(io) {
        val handler = service.searchQHFactory.fromQuery(query, listOf(filter.contentFilter), "")
        val info = SearchInfo.getInfo(service, handler)
        Paged(info.relatedItems.entries(), searchToken(query, filter, info.nextPage))
    }

    suspend fun suggestions(query: String): List<String> = withContext(io) {
        if (query.isBlank()) emptyList()
        else runCatching { service.suggestionExtractor.suggestionList(query) }.getOrDefault(emptyList())
    }

    /** Loads the next page for any list this repository returned. */
    suspend fun more(token: PageToken): Paged<FeedEntry> = withContext(io) {
        val page = token.page
        when (val source = token.source as Source) {
            is Source.Search -> {
                val handler = service.searchQHFactory.fromQuery(source.query, listOf(source.filter.contentFilter), "")
                val next = SearchInfo.getMoreItems(service, handler, page)
                Paged(next.items.entries(), searchToken(source.query, source.filter, next.nextPage))
            }
            is Source.Kiosk -> {
                val next = KioskInfo.getMoreItems(service, source.url, page)
                Paged(next.items.entries(), kioskToken(source.url, next.nextPage))
            }
            is Source.ChannelTab -> {
                val next = ChannelTabInfo.getMoreItems(service, source.tab, page)
                Paged(next.items.entries(), channelToken(source.tab, next.nextPage))
            }
            is Source.Playlist -> {
                val next = PlaylistInfo.getMoreItems(service, source.url, page)
                Paged(next.items.entries(), playlistToken(source.url, next.nextPage))
            }
        }
    }

    suspend fun moreVideos(token: PageToken): Paged<VideoItem> {
        val page = more(token)
        return Paged(page.items.mapNotNull { (it as? FeedEntry.Video)?.video }, page.next)
    }

    /**
     * The Shorts feed YouTube serves to signed-out viewers. The extractor has no call for it, so
     * this asks the same endpoint the website uses, through the extractor's request plumbing.
     * Entries carry only an id and a frame; titles and channels arrive when a short is loaded.
     */
    suspend fun shortsFeed(continuation: String? = null): ShortsPage = withContext(io) {
        var page = shortsSequence(continuation)
        // The first, tokenless call answers with a single short. Follow it up for a full batch.
        if (continuation == null && page.items.size < 4 && page.continuation != null) {
            val more = shortsSequence(page.continuation)
            page = ShortsPage((page.items + more.items).distinctBy { it.id }, more.continuation)
        }
        page
    }

    private fun shortsSequence(continuation: String?): ShortsPage {
        val builder = YoutubeParsingHelper.prepareDesktopJsonBuilder(localization, country)
        if (continuation != null) builder.value("continuation", continuation)
        val body = JsonWriter.string(builder.done()).toByteArray(Charsets.UTF_8)
        return parseShortsSequence(YoutubeParsingHelper.getJsonPostResponse("reel/reel_watch_sequence", body, localization))
    }

    /** A channel's Shorts tab. Page on with [moreVideos]. */
    suspend fun channelShorts(details: ChannelDetails): Paged<VideoItem> = withContext(io) {
        val tab = details.shortsTab as? ListLinkHandler ?: return@withContext Paged(emptyList())
        val info = ChannelTabInfo.getInfo(service, tab)
        val items = info.relatedItems.mapNotNull { (it as? StreamInfoItem)?.toVideoItem() }.distinctBy { it.id }.map {
            it.copy(isShort = true, channelName = it.channelName.ifBlank { details.channel.name }, channelId = details.channel.id, channelAvatarUrl = it.channelAvatarUrl ?: details.channel.avatarUrl)
        }
        Paged(items, channelToken(tab, info.nextPage))
    }

    /** Past and current live streams of a channel. Continue with [more]. */
    suspend fun channelLive(details: ChannelDetails): Paged<FeedEntry> = channelTab(details.liveTab)

    /** The playlists a channel has made. Continue with [more]. */
    suspend fun channelPlaylists(details: ChannelDetails): Paged<FeedEntry> = channelTab(details.playlistsTab)

    private suspend fun channelTab(handle: Any?): Paged<FeedEntry> = withContext(io) {
        val tab = handle as? ListLinkHandler ?: return@withContext Paged(emptyList())
        val info = ChannelTabInfo.getInfo(service, tab)
        Paged(info.relatedItems.entries(), channelToken(tab, info.nextPage))
    }

    suspend fun stream(videoId: String): StreamDetails = withContext(io) {
        val info = StreamInfo.getInfo(service, "https://www.youtube.com/watch?v=$videoId")
        val live = info.streamType == StreamType.LIVE_STREAM || info.streamType == StreamType.AUDIO_LIVE_STREAM

        val uploadedAt = runCatching { info.uploadDate?.instant?.toEpochMilli() }.getOrNull()
        val video = VideoItem(
            id = videoId,
            title = info.name.orEmpty(),
            channelName = info.uploaderName.orEmpty(),
            channelId = channelIdFromUrl(info.uploaderUrl),
            thumbnailUrl = info.thumbnails.best() ?: "https://i.ytimg.com/vi/$videoId/hqdefault.jpg",
            channelAvatarUrl = info.uploaderAvatars.best(176),
            durationSeconds = info.duration,
            viewCount = info.viewCount,
            uploadedText = uploadLabel(info.textualUploadDate, uploadedAt),
            uploadedAtMillis = uploadedAt,
            isLive = live,
        )

        val progressive = (info.videoOnlyStreams + info.videoStreams)
            .filter { it.isUrl && it.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP }
            .map {
                StreamOption(
                    url = it.content,
                    height = when {
                        it.width > 0 && it.height > 0 -> qualityTier(it.width, it.height)
                        it.height > 0 -> it.height
                        else -> it.resolution.takeWhile(Char::isDigit).toIntOrNull() ?: 0
                    },
                    fps = it.fps,
                    mimeType = it.format?.mimeType ?: "video/mp4",
                    codec = it.codec,
                    bitrate = it.bitrate,
                    videoOnly = it.isVideoOnly,
                )
            }
        val audio = info.audioStreams
            .filter { it.isUrl && it.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP }
            .map {
                AudioOption(
                    url = it.content,
                    mimeType = it.format?.mimeType ?: "audio/mp4",
                    codec = it.codec,
                    bitrate = it.averageBitrate.takeIf { b -> b > 0 } ?: it.bitrate,
                    kind = when (it.audioTrackType) {
                        null -> AudioKind.Only
                        AudioTrackType.ORIGINAL -> AudioKind.Original
                        else -> AudioKind.Alternative
                    },
                    language = it.audioLocale?.toLanguageTag(),
                )
            }
        val captions = info.subtitles.filter { it.isUrl }.map {
            CaptionTrack(
                url = it.content,
                languageTag = it.languageTag.orEmpty(),
                label = it.displayLanguageName.orEmpty() + if (it.isAutoGenerated) " (auto)" else "",
                mimeType = it.format?.mimeType ?: "text/vtt",
            )
        }

        StreamDetails(
            video = video,
            descriptionHtml = info.description?.content.orEmpty(),
            likeCount = info.likeCount,
            subscriberCount = info.uploaderSubscriberCount,
            hlsUrl = info.hlsUrl?.takeIf { it.isNotBlank() },
            dashUrl = info.dashMpdUrl?.takeIf { it.isNotBlank() },
            videoStreams = progressive,
            audioStreams = audio,
            captions = captions,
            related = info.relatedItems.entries(),
        )
    }

    suspend fun channel(channelId: String): ChannelDetails = withContext(io) {
        val info = ChannelInfo.getInfo(service, channelUrl(channelId))
        val videosTab = info.tabs.firstOrNull { ChannelTabs.VIDEOS in it.contentFilters }
        val videos = videosTab?.let { tab ->
            runCatching {
                val tabInfo = ChannelTabInfo.getInfo(service, tab)
                Paged(tabInfo.relatedItems.videos(), channelToken(tab, tabInfo.nextPage))
            }.getOrNull()
        } ?: Paged(emptyList())

        ChannelDetails(
            channel = ChannelItem(
                id = channelIdFromUrl(info.url) ?: channelId,
                name = info.name.orEmpty(),
                avatarUrl = info.avatars.best(240),
                subscriberCount = info.subscriberCount,
                description = info.description,
                verified = info.isVerified,
            ),
            bannerUrl = info.banners.best(2120),
            videos = videos,
            videosTab = videosTab,
            shortsTab = info.tabs.firstOrNull { ChannelTabs.SHORTS in it.contentFilters },
            liveTab = info.tabs.firstOrNull { ChannelTabs.LIVESTREAMS in it.contentFilters },
            playlistsTab = info.tabs.firstOrNull { ChannelTabs.PLAYLISTS in it.contentFilters },
        )
    }

    suspend fun playlist(playlistId: String): PlaylistDetails = withContext(io) {
        val url = playlistUrl(playlistId)
        val info = PlaylistInfo.getInfo(service, url)
        PlaylistDetails(
            playlist = PlaylistItem(
                id = playlistId,
                title = info.name.orEmpty(),
                thumbnailUrl = info.thumbnails.best(),
                uploaderName = info.uploaderName,
                videoCount = info.streamCount,
            ),
            videos = Paged(info.relatedItems.videos(), playlistToken(url, info.nextPage)),
        )
    }

    suspend fun comments(videoId: String): List<Comment> = withContext(io) {
        val info = CommentsInfo.getInfo(service, "https://www.youtube.com/watch?v=$videoId")
        if (info.isCommentsDisabled) emptyList() else info.relatedItems.map { it.toComment() }
    }

    /**
     * Latest uploads for a channel. Tries the lightweight RSS feed first and falls back to the
     * channel's Videos tab, which is slower but carries durations and view counts.
     */
    suspend fun latestUploads(channelId: String): List<VideoItem> = withContext(io) {
        val fromFeed = runCatching { FeedInfo.getInfo(service, channelUrl(channelId)).relatedItems.videos() }
            .getOrDefault(emptyList())
        if (fromFeed.isNotEmpty()) return@withContext fromFeed.map { it.copy(channelId = it.channelId ?: channelId) }
        channel(channelId).videos.items.map { it.copy(channelId = it.channelId ?: channelId) }
    }

    private fun List<InfoItem>.entries(): List<FeedEntry> = mapNotNull { it.toFeedEntry() }.distinctBy { it.key }

    private fun List<InfoItem>.videos(): List<VideoItem> =
        mapNotNull { (it as? StreamInfoItem)?.toVideoItem() }.filterNot { it.isShort }.distinctBy { it.id }

    private sealed interface Source {
        data class Search(val query: String, val filter: SearchFilter) : Source
        data class Kiosk(val url: String) : Source
        data class ChannelTab(val tab: ListLinkHandler) : Source
        data class Playlist(val url: String) : Source
    }

    private fun token(page: Page?, source: Source): PageToken? =
        if (page != null && Page.isValid(page)) PageToken(page, source) else null

    private fun searchToken(query: String, filter: SearchFilter, page: Page?) = token(page, Source.Search(query, filter))
    private fun kioskToken(url: String, page: Page?) = token(page, Source.Kiosk(url))
    private fun channelToken(tab: ListLinkHandler, page: Page?) = token(page, Source.ChannelTab(tab))
    private fun playlistToken(url: String, page: Page?) = token(page, Source.Playlist(url))
}

/** Reads the ids out of a `reel_watch_sequence` answer. Tolerant of missing pieces by design. */
internal fun parseShortsSequence(json: JsonObject): ShortsPage {
    val items = json.getArray("entries").orEmpty().mapNotNull { entry ->
        val endpoint = (entry as? JsonObject)?.getObject("command")?.getObject("reelWatchEndpoint") ?: return@mapNotNull null
        val id = endpoint.getString("videoId")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
        val frame = endpoint.getObject("thumbnail")?.getArray("thumbnails")
            ?.mapNotNull { (it as? JsonObject)?.getString("url") }
            ?.lastOrNull()
        VideoItem(id = id, title = "", thumbnailUrl = frame ?: "https://i.ytimg.com/vi/$id/oar2.jpg", isShort = true)
    }
    val continuation = json.getObject("continuationEndpoint")?.getObject("continuationCommand")?.getString("token")
    return ShortsPage(items.distinctBy { it.id }, continuation?.takeIf { it.isNotBlank() })
}
