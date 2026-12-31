package app.neptube.data.db

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import app.neptube.data.model.VideoItem

/** The fields of a video that are worth keeping offline. */
data class VideoSnapshot(
    val title: String,
    val channelName: String,
    val channelId: String?,
    val thumbnailUrl: String?,
    val durationSeconds: Long,
) {
    fun toVideoItem(id: String) = VideoItem(
        id = id,
        title = title,
        channelName = channelName,
        channelId = channelId,
        thumbnailUrl = thumbnailUrl,
        durationSeconds = durationSeconds,
    )
}

fun VideoItem.snapshot() = VideoSnapshot(title, channelName, channelId, thumbnailUrl, durationSeconds)

@Entity(tableName = "history")
data class HistoryEntity(
    @PrimaryKey val videoId: String,
    @Embedded val video: VideoSnapshot,
    val watchedAt: Long,
    val positionMs: Long,
)

@Entity(tableName = "subscriptions")
data class SubscriptionEntity(
    @PrimaryKey val channelId: String,
    val name: String,
    val avatarUrl: String?,
    val subscribedAt: Long,
    @ColumnInfo(defaultValue = "0") val fromGoogle: Boolean = false,
)

@Entity(tableName = "playlists")
data class PlaylistEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val createdAt: Long,
    /** True for the built-in Watch later list, which cannot be renamed or deleted. */
    val watchLater: Boolean = false,
)

@Entity(
    tableName = "playlist_videos",
    primaryKeys = ["playlistId", "videoId"],
    foreignKeys = [
        ForeignKey(
            entity = PlaylistEntity::class,
            parentColumns = ["id"],
            childColumns = ["playlistId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("playlistId")],
)
data class PlaylistVideoEntity(
    val playlistId: Long,
    val videoId: String,
    @Embedded val video: VideoSnapshot,
    val addedAt: Long,
)

/** Cached uploads from subscribed channels, so the feed opens instantly and works offline. */
@Entity(tableName = "feed", indices = [Index("channelId"), Index("uploadedAt")])
data class FeedVideoEntity(
    @PrimaryKey val videoId: String,
    @Embedded val video: VideoSnapshot,
    val uploadedAt: Long,
    val uploadedText: String?,
    val viewCount: Long,
    val isLive: Boolean,
)

@Entity(tableName = "search_history")
data class SearchHistoryEntity(
    @PrimaryKey val query: String,
    val searchedAt: Long,
)

data class PlaylistSummary(
    val id: Long,
    val name: String,
    val watchLater: Boolean,
    val videoCount: Int,
    val coverUrl: String?,
)
