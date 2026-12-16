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

enum class BufferPreset(
    val label: String,
    val minBufferMs: Int,
    val maxBufferMs: Int,
    val bufferForPlaybackMs: Int,
    val bufferForPlaybackAfterRebufferMs: Int,
    val targetBufferMb: Int
) {
    LOW("Faible", 1200, 4500, 500, 1000, 4),
    NORMAL("Normale", 2000, 8000, 1000, 2000, 10),
    HIGH("Élevée", 5000, 16000, 1800, 3500, 20)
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
    val bufferPreset: BufferPreset = BufferPreset.NORMAL,
    val multiViewCount: Int = 4,
    val recLimitMinutes: Int = 0,
    val githubRepo: String = BuildConfig.GITHUB_REPO.ifBlank { GitHubUpdateManager.DEFAULT_GITHUB_REPO }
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
        val MULTI_VIEW_COUNT = intPreferencesKey("multi_view_count")
        val REC_LIMIT_MINUTES = intPreferencesKey("rec_limit_minutes")
        val GITHUB_REPO = stringPreferencesKey("github_repo")
        val DEFAULT_PLAYLIST_SEEDED_V33 = booleanPreferencesKey("default_playlist_seeded_v34")
    }

    val settingsFlow: Flow<AppSettings> = context.settingsDataStore.data.map { prefs ->
        val mode = prefs[Keys.ASPECT_MODE]?.let { name ->
            AspectMode.entries.firstOrNull { it.name == name }
        } ?: AspectMode.FIT

        val buffer = prefs[Keys.BUFFER_PRESET]?.let { name ->
            BufferPreset.entries.firstOrNull { it.name == name }
        } ?: BufferPreset.NORMAL

        val defaultUa = "LiveIPTV/${BuildConfig.VERSION_NAME} (Android)"
        val savedRepo = prefs[Keys.GITHUB_REPO]?.trim().orEmpty()
        val resolvedRepo = savedRepo.ifBlank {
            BuildConfig.GITHUB_REPO.ifBlank { GitHubUpdateManager.DEFAULT_GITHUB_REPO }
        }.let { GitHubUpdateManager.normalizeRepoSlug(it).ifBlank { GitHubUpdateManager.DEFAULT_GITHUB_REPO } }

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
            multiViewCount = (prefs[Keys.MULTI_VIEW_COUNT] ?: 4).coerceIn(2, 4),
            recLimitMinutes = prefs[Keys.REC_LIMIT_MINUTES] ?: 0,
            githubRepo = resolvedRepo
        )
    }

    suspend fun isDefaultPlaylistSeeded(): Boolean {
        return context.settingsDataStore.data.first()[Keys.DEFAULT_PLAYLIST_SEEDED_V33] == true
    }

    suspend fun markDefaultPlaylistSeeded() {
        context.settingsDataStore.edit { it[Keys.DEFAULT_PLAYLIST_SEEDED_V33] = true }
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

    suspend fun setMultiViewCount(count: Int) {
        context.settingsDataStore.edit { it[Keys.MULTI_VIEW_COUNT] = count.coerceIn(2, 4) }
    }

    suspend fun setRecLimitMinutes(minutes: Int) {
        context.settingsDataStore.edit { it[Keys.REC_LIMIT_MINUTES] = minutes.coerceAtLeast(0) }
    }

    suspend fun setGithubRepo(repo: String) {
        val normalized = GitHubUpdateManager.normalizeRepoSlug(repo)
        context.settingsDataStore.edit { it[Keys.GITHUB_REPO] = normalized }
    }
}
