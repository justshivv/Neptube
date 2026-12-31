package app.neptube.data.google

import app.neptube.data.model.ChannelItem
import app.neptube.data.model.PlaylistItem
import app.neptube.data.model.VideoItem
import app.neptube.data.settings.GoogleProfile
import app.neptube.data.settings.SettingsStore
import app.neptube.data.youtube.OkHttpDownloader
import com.grack.nanojson.JsonObject
import com.grack.nanojson.JsonParser
import com.grack.nanojson.JsonWriter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.schabi.newpipe.extractor.services.youtube.YoutubeParsingHelper
import java.io.IOException
import java.security.MessageDigest
import java.util.Locale

class GoogleAuthException(message: String) : IOException(message)

/** One page of the signed-in home feed and the handle for the next. */
data class HomePage(val videos: List<VideoItem>, val continuation: String?)

/**
 * Optional sign-in, used only to read the user's own subscriptions and playlists.
 *
 * The user signs in on Google's page inside the app. What comes out is the YouTube session a
 * browser would hold: a set of cookies for youtube.com. They are kept encrypted in
 * [SessionVault] and sent to exactly one host, www.youtube.com, on the few calls in this
 * class. Search, browsing and playback never carry them.
 */
class GoogleAccount(
    private val client: OkHttpClient,
    private val settings: SettingsStore,
    private val vault: SessionVault,
) {
    /** Stores the session captured by the sign-in page and looks up whose it is. */
    suspend fun signIn(cookies: String): GoogleProfile = withContext(Dispatchers.IO) {
        if (!isSignedInSession(cookies)) throw GoogleAuthException("Google didn't finish signing you in. Try again.")
        vault.save(cookies)
        val profile = runCatching { parseProfile(call("account/account_menu", emptyMap())) }.getOrNull()
            ?: GoogleProfile("YouTube account", null)
        settings.saveGoogleProfile(profile)
        profile
    }

    /** Forgets the session on this device. It does not sign the account out anywhere else. */
    suspend fun signOut() = vault.clear()

    suspend fun subscriptions(): List<ChannelItem> = withContext(Dispatchers.IO) {
        browseAll("FEchannels", ::parseAccountChannels)
    }

    suspend fun playlists(): List<PlaylistItem> = withContext(Dispatchers.IO) {
        val own = browseAll("FEplaylist_aggregation", ::parseAccountPlaylists)
            .filterNot { it.id == LIKED_PLAYLIST_ID || it.id == WATCH_LATER_PLAYLIST_ID }
        listOf(
            PlaylistItem(id = LIKED_PLAYLIST_ID, title = "Liked videos"),
            PlaylistItem(id = WATCH_LATER_PLAYLIST_ID, title = "Watch later on YouTube"),
        ) + own
    }

    suspend fun playlistVideos(playlistId: String): List<VideoItem> = withContext(Dispatchers.IO) {
        browseAll("VL$playlistId", ::parseAccountVideos)
    }

    /**
     * The signed-in home feed, one page at a time. This is YouTube's own recommendation list
     * for the account, read from the InnerTube `browse` endpoint the website itself uses.
     */
    suspend fun homeFeed(continuation: String? = null): HomePage = withContext(Dispatchers.IO) {
        val page = call("browse", if (continuation == null) mapOf("browseId" to "FEwhat_to_watch") else mapOf("continuation" to continuation))
        if (continuation == null && !parseSignedIn(page)) throw GoogleAuthException("Your YouTube session has ended. Sign in again in Settings.")
        HomePage(parseAccountVideos(page), parseBrowseContinuation(page))
    }

    /** Reads a list page and follows its continuations, up to a sane number of pages. */
    private suspend fun <T> browseAll(browseId: String, parse: (JsonObject) -> List<T>): List<T> {
        var page = call("browse", mapOf("browseId" to browseId))
        if (!parseSignedIn(page)) throw GoogleAuthException("Your YouTube session has ended. Sign in again in Settings.")
        val items = LinkedHashSet(parse(page))
        var pages = 1
        while (pages < MAX_PAGES) {
            val continuation = parseBrowseContinuation(page) ?: break
            page = call("browse", mapOf("continuation" to continuation))
            if (!items.addAll(parse(page))) break
            pages++
        }
        return items.toList()
    }

    private suspend fun call(endpoint: String, fields: Map<String, String>): JsonObject {
        val cookies = vault.read() ?: throw GoogleAuthException("Sign in to YouTube in Settings first.")
        val version = runCatching { YoutubeParsingHelper.getClientVersion() }.getOrDefault(FALLBACK_CLIENT_VERSION)
        val locale = Locale.getDefault()
        val body = JsonObject().apply {
            put("context", JsonObject().apply {
                put("client", JsonObject().apply {
                    put("clientName", "WEB")
                    put("clientVersion", version)
                    // Counts and durations are read out of display text, so ask for one known language.
                    put("hl", "en")
                    put("gl", locale.country.ifBlank { "US" })
                })
            })
            fields.forEach { (name, value) -> put(name, value) }
        }
        val request = Request.Builder()
            // The session is only ever sent here.
            .url("$ORIGIN/youtubei/v1/$endpoint?prettyPrint=false")
            .post(JsonWriter.string(body).toRequestBody("application/json".toMediaType()))
            .header("User-Agent", OkHttpDownloader.USER_AGENT)
            .header("Cookie", cookies)
            .header("Origin", ORIGIN)
            .header("X-Origin", ORIGIN)
            .header("X-Goog-AuthUser", "0")
            .header("X-Youtube-Client-Name", "1")
            .header("X-Youtube-Client-Version", version)
            .apply { sessionAuthorization(cookies, System.currentTimeMillis() / 1000)?.let { header("Authorization", it) } }
            .build()

        client.newCall(request).execute().use { response ->
            if (response.code == 401 || response.code == 403) {
                throw GoogleAuthException("Your YouTube session has ended. Sign in again in Settings.")
            }
            if (!response.isSuccessful) throw IOException("YouTube answered ${response.code}")
            return JsonParser.`object`().from(response.body.string())
        }
    }

    companion object {
        const val LIKED_PLAYLIST_ID = "LL"
        const val WATCH_LATER_PLAYLIST_ID = "WL"
        const val ORIGIN = "https://www.youtube.com"
        private const val MAX_PAGES = 25
        private const val FALLBACK_CLIENT_VERSION = "2.20250101.00.00"

        /** Google's sign-in page, set up to hand over to YouTube when it is done. */
        const val SIGN_IN_URL =
            "https://accounts.google.com/ServiceLogin?service=youtube&uilel=3&passive=true" +
                "&continue=https%3A%2F%2Fwww.youtube.com%2Fsignin%3Faction_handle_signin%3Dtrue%26app%3Dm%26next%3Dhttps%253A%252F%252Fm.youtube.com%252F"

        private val SESSION_COOKIES = listOf("SAPISID", "__Secure-3PAPISID", "__Secure-1PAPISID")

        internal fun cookieValue(cookies: String, name: String): String? =
            cookies.split(';').map { it.trim() }.firstOrNull { it.startsWith("$name=") }?.substringAfter('=')?.takeIf { it.isNotEmpty() }

        /** True once the cookies of a page on youtube.com belong to a signed-in session. */
        fun isSignedInSession(cookies: String?): Boolean =
            cookies != null && SESSION_COOKIES.any { cookieValue(cookies, it) != null }

        /**
         * The Authorization header YouTube's own pages send next to their cookies: a timestamp
         * and a SHA-1 over it, the session's API cookie and the origin. It proves the request
         * comes from a page that can read the cookie, and holds no secret of its own.
         */
        internal fun sessionAuthorization(cookies: String, epochSeconds: Long, origin: String = ORIGIN): String? {
            val sapisid = cookieValue(cookies, "SAPISID") ?: cookieValue(cookies, "__Secure-3PAPISID")
            val parts = listOfNotNull(
                sapisid?.let { "SAPISIDHASH" to it },
                cookieValue(cookies, "__Secure-1PAPISID")?.let { "SAPISID1PHASH" to it },
                cookieValue(cookies, "__Secure-3PAPISID")?.let { "SAPISID3PHASH" to it },
            )
            if (parts.isEmpty()) return null
            return parts.joinToString(" ") { (scheme, secret) ->
                val digest = MessageDigest.getInstance("SHA-1").digest("$epochSeconds $secret $origin".toByteArray())
                "$scheme ${epochSeconds}_${digest.joinToString("") { "%02x".format(it) }}"
            }
        }
    }
}
