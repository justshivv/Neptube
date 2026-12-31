package app.neptube.data.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

enum class ThemeMode { System, Dark, Light }

/** SponsorBlock segment kinds, in the order they are listed in settings. */
enum class SkipCategory(val id: String, val label: String, val description: String, val onByDefault: Boolean) {
    Sponsor("sponsor", "Sponsor", "Paid promotions and sponsored reads", true),
    SelfPromo("selfpromo", "Self-promotion", "Merch, memberships and unpaid plugs", true),
    Interaction("interaction", "Interaction reminders", "Like, subscribe and bell reminders", true),
    Intro("intro", "Intros", "Title cards and intro animations", false),
    Outro("outro", "Outros", "End cards and credits", false),
    Preview("preview", "Previews and recaps", "Clips of what is coming or what happened", false),
    MusicOffTopic("music_offtopic", "Non-music sections", "Talking parts in music videos", false),
    Filler("filler", "Filler", "Tangents and jokes that are not the main content", false),
    ;

    companion object {
        val defaults: Set<String> = entries.filter { it.onByDefault }.map { it.id }.toSet()
        fun byId(id: String): SkipCategory? = entries.firstOrNull { it.id == id }
    }
}

data class Settings(
    val themeMode: ThemeMode = ThemeMode.System,
    val reduceTransparency: Boolean = false,
    val sponsorBlockEnabled: Boolean = true,
    val skipCategories: Set<String> = SkipCategory.defaults,
    val autoplayNext: Boolean = true,
    val backgroundPlayback: Boolean = true,
    /** Tallest video the player may pick. 0 lets it adapt freely. */
    val maxVideoHeight: Int = 1080,
    val playbackSpeed: Float = 1f,
    val saveHistory: Boolean = true,
)

data class GoogleProfile(val name: String, val avatarUrl: String?)

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

class SettingsStore(context: Context) {
    private val store = context.applicationContext.dataStore

    val settings: Flow<Settings> = store.data.map { p ->
        Settings(
            themeMode = p[Keys.theme]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() } ?: ThemeMode.System,
            reduceTransparency = p[Keys.reduceTransparency] ?: false,
            sponsorBlockEnabled = p[Keys.sponsorBlock] ?: true,
            skipCategories = p[Keys.skipCategories] ?: SkipCategory.defaults,
            autoplayNext = p[Keys.autoplay] ?: true,
            backgroundPlayback = p[Keys.background] ?: true,
            maxVideoHeight = p[Keys.maxHeight] ?: 1080,
            playbackSpeed = p[Keys.speed] ?: 1f,
            saveHistory = p[Keys.saveHistory] ?: true,
        )
    }.distinctUntilChanged()

    val googleProfile: Flow<GoogleProfile?> = store.data.map { p ->
        p[Keys.googleName]?.let { GoogleProfile(it, p[Keys.googleAvatar]) }
    }.distinctUntilChanged()

    suspend fun current(): Settings = settings.first()

    suspend fun setThemeMode(mode: ThemeMode) = store.edit { it[Keys.theme] = mode.name }
    suspend fun setReduceTransparency(on: Boolean) = store.edit { it[Keys.reduceTransparency] = on }
    suspend fun setSponsorBlockEnabled(on: Boolean) = store.edit { it[Keys.sponsorBlock] = on }
    suspend fun setAutoplayNext(on: Boolean) = store.edit { it[Keys.autoplay] = on }
    suspend fun setBackgroundPlayback(on: Boolean) = store.edit { it[Keys.background] = on }
    suspend fun setMaxVideoHeight(height: Int) = store.edit { it[Keys.maxHeight] = height }
    suspend fun setPlaybackSpeed(speed: Float) = store.edit { it[Keys.speed] = speed }
    suspend fun setSaveHistory(on: Boolean) = store.edit { it[Keys.saveHistory] = on }

    suspend fun setSkipCategory(id: String, on: Boolean) = store.edit {
        val current = it[Keys.skipCategories] ?: SkipCategory.defaults
        it[Keys.skipCategories] = if (on) current + id else current - id
    }

    /** The YouTube session as ciphertext. Only [app.neptube.data.google.SessionVault] can read it. */
    suspend fun sealedSession(): String? = store.data.first()[Keys.googleSession]

    suspend fun saveSealedSession(sealed: String) = store.edit { it[Keys.googleSession] = sealed }

    suspend fun saveGoogleProfile(profile: GoogleProfile) = store.edit {
        it[Keys.googleName] = profile.name
        if (profile.avatarUrl != null) it[Keys.googleAvatar] = profile.avatarUrl else it.remove(Keys.googleAvatar)
    }

    suspend fun clearGoogleAccount() = store.edit {
        it.remove(Keys.googleSession)
        it.remove(Keys.googleName)
        it.remove(Keys.googleAvatar)
    }

    private object Keys {
        val theme = stringPreferencesKey("theme")
        val reduceTransparency = booleanPreferencesKey("reduce_transparency")
        val sponsorBlock = booleanPreferencesKey("sponsorblock")
        val skipCategories = stringSetPreferencesKey("skip_categories")
        val autoplay = booleanPreferencesKey("autoplay_next")
        val background = booleanPreferencesKey("background_playback")
        val maxHeight = intPreferencesKey("max_video_height")
        val speed = floatPreferencesKey("playback_speed")
        val saveHistory = booleanPreferencesKey("save_history")
        val googleSession = stringPreferencesKey("google_session_sealed")
        val googleName = stringPreferencesKey("google_name")
        val googleAvatar = stringPreferencesKey("google_avatar")
    }
}
