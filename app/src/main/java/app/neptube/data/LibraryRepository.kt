package app.neptube.data

import app.neptube.data.db.FeedVideoEntity
import app.neptube.data.db.HistoryEntity
import app.neptube.data.db.NeptubeDatabase
import app.neptube.data.db.PlaylistEntity
import app.neptube.data.db.PlaylistSummary
import app.neptube.data.db.PlaylistVideoEntity
import app.neptube.data.db.SearchHistoryEntity
import app.neptube.data.db.SubscriptionEntity
import app.neptube.data.db.snapshot
import app.neptube.data.model.ChannelItem
import app.neptube.data.model.VideoItem
import app.neptube.data.settings.SettingsStore
import app.neptube.data.youtube.YouTubeRepository
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

data class WatchedVideo(val video: VideoItem, val watchedAt: Long, val positionMs: Long) {
    /** 0..1, or 0 when the duration is unknown. */
    val progress: Float
        get() = if (video.durationSeconds > 0) (positionMs / 1000f / video.durationSeconds).coerceIn(0f, 1f) else 0f
}

/** Everything the user owns that lives on the device: history, playlists, subscriptions, feed. */
class LibraryRepository(
    private val db: NeptubeDatabase,
    private val youtube: YouTubeRepository,
    private val settings: SettingsStore,
) {
    // History

    fun history(limit: Int = 200): Flow<List<WatchedVideo>> = db.history().recent(limit).map { rows ->
        rows.map { WatchedVideo(it.video.toVideoItem(it.videoId), it.watchedAt, it.positionMs) }
    }

    suspend fun resumePosition(videoId: String): Long = db.history().find(videoId)?.positionMs ?: 0L

    suspend fun recordWatch(video: VideoItem, positionMs: Long = 0L) {
        if (!settings.current().saveHistory) return
        val existing = db.history().find(video.id)
        db.history().upsert(
            HistoryEntity(
                videoId = video.id,
                video = video.snapshot(),
                watchedAt = System.currentTimeMillis(),
                positionMs = if (positionMs > 0) positionMs else existing?.positionMs ?: 0L,
            ),
        )
    }

    suspend fun savePosition(videoId: String, positionMs: Long) = db.history().updatePosition(videoId, positionMs)
    suspend fun removeFromHistory(videoId: String) = db.history().remove(videoId)
    suspend fun clearHistory() = db.history().clear()

    // Search history

    fun recentSearches(limit: Int = 12): Flow<List<String>> = db.searchHistory().recent(limit)

    suspend fun recordSearch(query: String) {
        if (!settings.current().saveHistory || query.isBlank()) return
        db.searchHistory().upsert(SearchHistoryEntity(query.trim(), System.currentTimeMillis()))
    }

    suspend fun removeSearch(query: String) = db.searchHistory().remove(query)
    suspend fun clearSearches() = db.searchHistory().clear()

    // Playlists

    fun playlists(): Flow<List<PlaylistSummary>> = db.playlists().summaries()
    fun playlist(id: Long): Flow<PlaylistEntity?> = db.playlists().playlist(id)
    fun playlistsContaining(videoId: String): Flow<Set<Long>> = db.playlists().playlistsContaining(videoId).map { it.toSet() }

    fun playlistVideos(id: Long): Flow<List<VideoItem>> =
        db.playlists().videos(id).map { rows -> rows.map { it.video.toVideoItem(it.videoId) } }

    suspend fun ensureWatchLater(): Long =
        db.playlists().watchLater()?.id
            ?: db.playlists().insert(PlaylistEntity(name = "Watch later", createdAt = System.currentTimeMillis(), watchLater = true))

    suspend fun createPlaylist(name: String): Long =
        db.playlists().insert(PlaylistEntity(name = name.trim().ifBlank { "Untitled playlist" }, createdAt = System.currentTimeMillis()))

    suspend fun renamePlaylist(id: Long, name: String) = db.playlists().rename(id, name.trim())
    suspend fun deletePlaylist(id: Long) = db.playlists().delete(id)

    suspend fun addToPlaylist(playlistId: Long, video: VideoItem) =
        db.playlists().addVideo(PlaylistVideoEntity(playlistId, video.id, video.snapshot(), System.currentTimeMillis()))

    suspend fun removeFromPlaylist(playlistId: Long, videoId: String) = db.playlists().removeVideo(playlistId, videoId)

    // Subscriptions and feed

    fun subscriptions(): Flow<List<ChannelItem>> = db.subscriptions().all().map { rows ->
        rows.map { ChannelItem(id = it.channelId, name = it.name, avatarUrl = it.avatarUrl) }
    }

    fun isSubscribed(channelId: String): Flow<Boolean> = db.subscriptions().isSubscribed(channelId)
    suspend fun isSubscribedNow(channelId: String): Boolean = isSubscribed(channelId).first()

    suspend fun subscribe(channel: ChannelItem) {
        db.subscriptions().upsert(SubscriptionEntity(channel.id, channel.name, channel.avatarUrl, System.currentTimeMillis()))
    }

    suspend fun unsubscribe(channelId: String) {
        db.subscriptions().remove(channelId)
        db.feed().pruneUnsubscribed()
    }

    /** Adds channels that are not followed yet. Returns how many were new. */
    suspend fun importSubscriptions(channels: List<ChannelItem>): Int {
        val now = System.currentTimeMillis()
        val rows = channels.map { SubscriptionEntity(it.id, it.name, it.avatarUrl, now, fromGoogle = true) }
        return db.subscriptions().insertMissing(rows).count { it != -1L }
    }

    fun feed(limit: Int = 300): Flow<List<VideoItem>> = db.feed().latest(limit).map { rows ->
        rows.map {
            it.video.toVideoItem(it.videoId).copy(
                uploadedText = it.uploadedText,
                uploadedAtMillis = it.uploadedAt,
                viewCount = it.viewCount,
                isLive = it.isLive,
            )
        }
    }

    /**
     * Pulls the latest uploads for every subscription, a few channels at a time.
     * Returns the number of channels that could not be refreshed.
     */
    suspend fun refreshFeed(): Int = coroutineScope {
        val channels = db.subscriptions().snapshot()
        val gate = Semaphore(FEED_PARALLELISM)
        val now = System.currentTimeMillis()

        val failures = channels.map { channel ->
            async {
                gate.withPermit {
                    runCatching {
                        val uploads = youtube.latestUploads(channel.channelId)
                        db.feed().upsert(
                            uploads.mapIndexed { index, video ->
                                FeedVideoEntity(
                                    videoId = video.id,
                                    video = video.copy(
                                        channelId = channel.channelId,
                                        channelName = video.channelName.ifBlank { channel.name },
                                    ).snapshot(),
                                    // Keep a stable order for items whose date could not be parsed.
                                    uploadedAt = video.uploadedAtMillis ?: (now - index * 60_000L),
                                    uploadedText = video.uploadedText,
                                    viewCount = video.viewCount,
                                    isLive = video.isLive,
                                )
                            },
                        )
                    }.isFailure
                }
            }
        }.awaitAll().count { it }

        db.feed().pruneUnsubscribed()
        db.feed().pruneOlderThan(now - FEED_RETENTION_MS)
        failures
    }

    private companion object {
        const val FEED_PARALLELISM = 6
        const val FEED_RETENTION_MS = 60L * 24 * 60 * 60 * 1000
    }
}
