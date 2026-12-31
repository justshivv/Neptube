package app.neptube.player

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.CacheWriter
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.datasource.okhttp.OkHttpDataSource
import app.neptube.data.youtube.OkHttpDownloader
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import okhttp3.OkHttpClient
import java.io.File
import java.io.IOException

/**
 * A small disk cache in front of media files. The player reads through it, and [warm] can fill
 * in the opening seconds of a video before it is played, so that it starts without a wait.
 */
@OptIn(UnstableApi::class)
class MediaCache(context: Context, http: OkHttpClient) {
    private val appContext = context.applicationContext

    /** Straight from the network, for manifests and live streams that should not be kept. */
    val upstream: DataSource.Factory =
        DefaultDataSource.Factory(appContext, OkHttpDataSource.Factory(http).setUserAgent(OkHttpDownloader.USER_AGENT))

    // One cache per folder per process: the player service and the preloader share this one.
    private val cache by lazy {
        SimpleCache(File(appContext.cacheDir, "media"), LeastRecentlyUsedCacheEvictor(MAX_BYTES), StandaloneDatabaseProvider(appContext))
    }

    private val cachedFactory by lazy {
        CacheDataSource.Factory()
            .setCache(cache)
            .setUpstreamDataSourceFactory(upstream)
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
    }

    /** Through the cache. Anything already warmed is served from disk. */
    val cached: DataSource.Factory = DataSource.Factory { cachedFactory.createDataSource() }

    /** Downloads the first [bytes] of [url] into the cache. Failing is fine: the player fetches it itself. */
    suspend fun warm(url: String, bytes: Long) {
        val writer = try {
            CacheWriter(cachedFactory.createDataSource(), DataSpec.Builder().setUri(url).setLength(bytes).build(), null, null)
        } catch (failure: RuntimeException) {
            return
        }
        try {
            runInterruptible(Dispatchers.IO) { writer.cache() }
        } catch (cancel: CancellationException) {
            writer.cancel()
            throw cancel
        } catch (failure: IOException) {
            // Nothing to do.
        }
    }

    private companion object {
        const val MAX_BYTES = 128L * 1024 * 1024
    }
}
