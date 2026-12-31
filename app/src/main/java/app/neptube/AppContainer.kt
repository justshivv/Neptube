package app.neptube

import android.content.Context
import app.neptube.data.LibraryRepository
import app.neptube.data.db.NeptubeDatabase
import app.neptube.data.google.GoogleAccount
import app.neptube.data.google.KeystoreSecretBox
import app.neptube.data.google.SessionVault
import app.neptube.data.model.ShortsHandoff
import app.neptube.data.settings.SettingsStore
import app.neptube.data.sponsorblock.SponsorBlockClient
import app.neptube.data.youtube.YouTubeRepository
import app.neptube.player.MediaCache
import app.neptube.player.PlayerController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

/** Hand-wired dependencies. The app is small enough that a DI framework would only add build time. */
class AppContainer(context: Context) {
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    /** Same connection pool, but no read timeout cap that would cut off long media requests. */
    val mediaHttpClient: OkHttpClient = httpClient.newBuilder().readTimeout(0, TimeUnit.SECONDS).build()

    val settings = SettingsStore(context)
    val database = NeptubeDatabase.create(context)
    val youtube = YouTubeRepository(httpClient)
    val library = LibraryRepository(database, youtube, settings)
    val sponsorBlock = SponsorBlockClient(httpClient)
    val google = GoogleAccount(httpClient, settings, SessionVault(settings, KeystoreSecretBox()))
    val mediaCache = MediaCache(context, mediaHttpClient)
    val player = PlayerController(context, youtube, library, sponsorBlock, settings, mediaCache, appScope)

    /** Set just before navigating to the Shorts pager with a fixed list. */
    @Volatile var shortsHandoff = ShortsHandoff()

    init {
        appScope.launch(Dispatchers.IO) { library.ensureWatchLater() }
    }
}
