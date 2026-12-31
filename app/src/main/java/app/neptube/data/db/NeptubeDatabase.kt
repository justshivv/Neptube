package app.neptube.data.db

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface HistoryDao {
    @Query("SELECT * FROM history ORDER BY watchedAt DESC LIMIT :limit")
    fun recent(limit: Int): Flow<List<HistoryEntity>>

    @Query("SELECT * FROM history WHERE videoId = :videoId")
    suspend fun find(videoId: String): HistoryEntity?

    @Upsert
    suspend fun upsert(entry: HistoryEntity)

    @Query("UPDATE history SET positionMs = :positionMs WHERE videoId = :videoId")
    suspend fun updatePosition(videoId: String, positionMs: Long)

    @Query("DELETE FROM history WHERE videoId = :videoId")
    suspend fun remove(videoId: String)

    @Query("DELETE FROM history")
    suspend fun clear()
}

@Dao
interface SubscriptionDao {
    @Query("SELECT * FROM subscriptions ORDER BY name COLLATE NOCASE")
    fun all(): Flow<List<SubscriptionEntity>>

    @Query("SELECT * FROM subscriptions")
    suspend fun snapshot(): List<SubscriptionEntity>

    @Query("SELECT EXISTS(SELECT 1 FROM subscriptions WHERE channelId = :channelId)")
    fun isSubscribed(channelId: String): Flow<Boolean>

    @Upsert
    suspend fun upsert(subscription: SubscriptionEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertMissing(subscriptions: List<SubscriptionEntity>): List<Long>

    @Query("DELETE FROM subscriptions WHERE channelId = :channelId")
    suspend fun remove(channelId: String)
}

@Dao
interface PlaylistDao {
    @Query(
        """
        SELECT p.id, p.name, p.watchLater,
               (SELECT COUNT(*) FROM playlist_videos v WHERE v.playlistId = p.id) AS videoCount,
               (SELECT v.thumbnailUrl FROM playlist_videos v WHERE v.playlistId = p.id ORDER BY v.addedAt DESC LIMIT 1) AS coverUrl
        FROM playlists p ORDER BY p.watchLater DESC, p.createdAt DESC
        """,
    )
    fun summaries(): Flow<List<PlaylistSummary>>

    @Query("SELECT * FROM playlists WHERE id = :id")
    fun playlist(id: Long): Flow<PlaylistEntity?>

    @Query("SELECT * FROM playlists WHERE watchLater = 1 LIMIT 1")
    suspend fun watchLater(): PlaylistEntity?

    @Query("SELECT * FROM playlist_videos WHERE playlistId = :playlistId ORDER BY addedAt DESC")
    fun videos(playlistId: Long): Flow<List<PlaylistVideoEntity>>

    @Query("SELECT playlistId FROM playlist_videos WHERE videoId = :videoId")
    fun playlistsContaining(videoId: String): Flow<List<Long>>

    @Insert
    suspend fun insert(playlist: PlaylistEntity): Long

    @Query("UPDATE playlists SET name = :name WHERE id = :id AND watchLater = 0")
    suspend fun rename(id: Long, name: String)

    @Query("DELETE FROM playlists WHERE id = :id AND watchLater = 0")
    suspend fun delete(id: Long)

    @Upsert
    suspend fun addVideo(video: PlaylistVideoEntity)

    @Query("DELETE FROM playlist_videos WHERE playlistId = :playlistId AND videoId = :videoId")
    suspend fun removeVideo(playlistId: Long, videoId: String)
}

@Dao
interface FeedDao {
    @Query("SELECT * FROM feed ORDER BY uploadedAt DESC LIMIT :limit")
    fun latest(limit: Int): Flow<List<FeedVideoEntity>>

    @Upsert
    suspend fun upsert(videos: List<FeedVideoEntity>)

    @Query("DELETE FROM feed WHERE channelId NOT IN (SELECT channelId FROM subscriptions)")
    suspend fun pruneUnsubscribed()

    @Query("DELETE FROM feed WHERE uploadedAt < :before")
    suspend fun pruneOlderThan(before: Long)
}

@Dao
interface SearchHistoryDao {
    @Query("SELECT `query` FROM search_history ORDER BY searchedAt DESC LIMIT :limit")
    fun recent(limit: Int): Flow<List<String>>

    @Upsert
    suspend fun upsert(entry: SearchHistoryEntity)

    @Query("DELETE FROM search_history WHERE `query` = :query")
    suspend fun remove(query: String)

    @Query("DELETE FROM search_history")
    suspend fun clear()
}

@Database(
    entities = [
        HistoryEntity::class,
        SubscriptionEntity::class,
        PlaylistEntity::class,
        PlaylistVideoEntity::class,
        FeedVideoEntity::class,
        SearchHistoryEntity::class,
    ],
    version = 1,
    exportSchema = true,
)
abstract class NeptubeDatabase : RoomDatabase() {
    abstract fun history(): HistoryDao
    abstract fun subscriptions(): SubscriptionDao
    abstract fun playlists(): PlaylistDao
    abstract fun feed(): FeedDao
    abstract fun searchHistory(): SearchHistoryDao

    companion object {
        fun create(context: Context): NeptubeDatabase =
            Room.databaseBuilder(context, NeptubeDatabase::class.java, "neptube.db").build()
    }
}
