package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.BuildConfig
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore by preferencesDataStore(name = "live_iptv_settings")

enum class AspectMode(val label: String) {
    FIT("Ajuster"),
    ZOOM("Remplir"),
    FILL("Étirer")
}

enum class ThemeMode(val label: String, val description: String) {
    DARK("Sombre", "Confort TV dans la pénombre"),
    LIGHT("Clair", "Contraste lumineux en plein jour"),
    SYSTEM("Système", "Suit le thème d'Android")
}

enum class BufferPreset(
    val label: String,
    val minBufferMs: Int,
    val maxBufferMs: Int,
    val bufferForPlaybackMs: Int,
    val bufferForPlaybackAfterRebufferMs: Int,
    val targetBufferMb: Int
) {
    LOW("Faible", 1000, 3500, 400, 800, 3),
    NORMAL("Normale", 1500, 6000, 750, 1500, 6),
    HIGH("Élevée", 3000, 12000, 1500, 3000, 12)
}

data class AppSettings(
    val aspectMode: AspectMode = AspectMode.FIT,
    val keepScreenOn: Boolean = true,
    val autoPlayNextOnError: Boolean = false,
    val overlayTimeoutSeconds: Int = 7,
    val customUserAgent: String = "LiveIPTV/${BuildConfig.VERSION_NAME} (Android)",
    val resumeLast: Boolean = true,
    val pipEnabled: Boolean = true,
    val bgAudioEnabled: Boolean = true,
    val showLogos: Boolean = true,
    val bufferPreset: BufferPreset = BufferPreset.LOW,
    val recLimitMinutes: Int = 0,
    val githubRepo: String = GitHubUpdateManager.DEFAULT_GITHUB_REPO,
    val themeMode: ThemeMode = ThemeMode.DARK,
    val profileFirstName: String = "",
    val profilePhotoUri: String = "",
    val profileIsGoogleLinked: Boolean = false
)

class SettingsStore(private val context: Context) {

    private object Keys {
        val ASPECT_MODE = stringPreferencesKey("aspect_mode")
        val KEEP_SCREEN_ON = booleanPreferencesKey("keep_screen_on")
        val AUTO_PLAY_NEXT_ON_ERROR = booleanPreferencesKey("auto_play_next_on_error")
        val OVERLAY_TIMEOUT = intPreferencesKey("overlay_timeout_seconds")
        val USER_AGENT = stringPreferencesKey("custom_user_agent")
        val RESUME_LAST = booleanPreferencesKey("resume_last")
        val PIP_ENABLED = booleanPreferencesKey("pip_enabled")
        val BG_AUDIO_ENABLED = booleanPreferencesKey("bg_audio_enabled")
        val SHOW_LOGOS = booleanPreferencesKey("show_logos")
        val BUFFER_PRESET = stringPreferencesKey("buffer_preset")
        val REC_LIMIT_MINUTES = intPreferencesKey("rec_limit_minutes")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val DEFAULT_PLAYLIST_SEEDED_V35 = booleanPreferencesKey("default_playlist_seeded_v35")
        val DEFAULT_PLAYLISTS_FILMS_SPORTS_V1 = booleanPreferencesKey("default_playlists_films_sports_v1")
        val PROFILE_FIRST_NAME = stringPreferencesKey("profile_first_name")
        val PROFILE_PHOTO_URI = stringPreferencesKey("profile_photo_uri")
        val PROFILE_IS_GOOGLE_LINKED = booleanPreferencesKey("profile_is_google_linked")
    }

    val settingsFlow: Flow<AppSettings> = context.settingsDataStore.data.map { prefs ->
        val mode = prefs[Keys.ASPECT_MODE]?.let { name ->
            AspectMode.entries.firstOrNull { it.name == name }
        } ?: AspectMode.FIT

        val buffer = prefs[Keys.BUFFER_PRESET]?.let { name ->
            BufferPreset.entries.firstOrNull { it.name == name }
        } ?: BufferPreset.LOW

        val themeMode = prefs[Keys.THEME_MODE]?.let { name ->
            ThemeMode.entries.firstOrNull { it.name == name }
        } ?: ThemeMode.DARK

        val defaultUa = "LiveIPTV/${BuildConfig.VERSION_NAME} (Android)"

        AppSettings(
            aspectMode = mode,
            keepScreenOn = prefs[Keys.KEEP_SCREEN_ON] ?: true,
            autoPlayNextOnError = prefs[Keys.AUTO_PLAY_NEXT_ON_ERROR] ?: false,
            overlayTimeoutSeconds = (prefs[Keys.OVERLAY_TIMEOUT] ?: 7).coerceIn(2, 10),
            customUserAgent = prefs[Keys.USER_AGENT]?.takeIf { it.isNotBlank() } ?: defaultUa,
            resumeLast = prefs[Keys.RESUME_LAST] ?: true,
            pipEnabled = prefs[Keys.PIP_ENABLED] ?: true,
            bgAudioEnabled = prefs[Keys.BG_AUDIO_ENABLED] ?: true,
            showLogos = prefs[Keys.SHOW_LOGOS] ?: true,
            bufferPreset = buffer,
            recLimitMinutes = prefs[Keys.REC_LIMIT_MINUTES] ?: 0,
            githubRepo = GitHubUpdateManager.DEFAULT_GITHUB_REPO,
            themeMode = themeMode,
            profileFirstName = prefs[Keys.PROFILE_FIRST_NAME].orEmpty(),
            profilePhotoUri = prefs[Keys.PROFILE_PHOTO_URI].orEmpty(),
            profileIsGoogleLinked = prefs[Keys.PROFILE_IS_GOOGLE_LINKED] ?: false
        )
    }

    suspend fun isDefaultPlaylistSeeded(): Boolean {
        return context.settingsDataStore.data.first()[Keys.DEFAULT_PLAYLIST_SEEDED_V35] == true
    }

    suspend fun markDefaultPlaylistSeeded() {
        context.settingsDataStore.edit { it[Keys.DEFAULT_PLAYLIST_SEEDED_V35] = true }
    }

    suspend fun isFilmsSportsPlaylistsSeeded(): Boolean {
        return context.settingsDataStore.data.first()[Keys.DEFAULT_PLAYLISTS_FILMS_SPORTS_V1] == true
    }

    suspend fun markFilmsSportsPlaylistsSeeded() {
        context.settingsDataStore.edit { it[Keys.DEFAULT_PLAYLISTS_FILMS_SPORTS_V1] = true }
    }

    suspend fun setAspectMode(mode: AspectMode) {
        context.settingsDataStore.edit { it[Keys.ASPECT_MODE] = mode.name }
    }

    suspend fun setKeepScreenOn(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.KEEP_SCREEN_ON] = enabled }
    }

    suspend fun setAutoPlayNextOnError(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.AUTO_PLAY_NEXT_ON_ERROR] = enabled }
    }

    suspend fun setOverlayTimeoutSeconds(seconds: Int) {
        context.settingsDataStore.edit { it[Keys.OVERLAY_TIMEOUT] = seconds.coerceIn(2, 10) }
    }

    suspend fun setCustomUserAgent(userAgent: String) {
        val cleaned = userAgent.trim().ifBlank { "LiveIPTV/${BuildConfig.VERSION_NAME} (Android)" }
        context.settingsDataStore.edit { it[Keys.USER_AGENT] = cleaned }
    }

    suspend fun setResumeLast(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.RESUME_LAST] = enabled }
    }

    suspend fun setPipEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.PIP_ENABLED] = enabled }
    }

    suspend fun setBgAudioEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.BG_AUDIO_ENABLED] = enabled }
    }

    suspend fun setShowLogos(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.SHOW_LOGOS] = enabled }
    }

    suspend fun setBufferPreset(preset: BufferPreset) {
        context.settingsDataStore.edit { it[Keys.BUFFER_PRESET] = preset.name }
    }

    suspend fun setRecLimitMinutes(minutes: Int) {
        context.settingsDataStore.edit { it[Keys.REC_LIMIT_MINUTES] = minutes.coerceAtLeast(0) }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.settingsDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setUserProfile(firstName: String, photoUri: String?, isGoogleLinked: Boolean) {
        context.settingsDataStore.edit {
            it[Keys.PROFILE_FIRST_NAME] = firstName.trim()
            it[Keys.PROFILE_PHOTO_URI] = photoUri?.trim().orEmpty()
            it[Keys.PROFILE_IS_GOOGLE_LINKED] = isGoogleLinked
        }
    }

    suspend fun clearUserProfile() {
        context.settingsDataStore.edit {
            it.remove(Keys.PROFILE_FIRST_NAME)
            it.remove(Keys.PROFILE_PHOTO_URI)
            it[Keys.PROFILE_IS_GOOGLE_LINKED] = false
        }
    }
}
