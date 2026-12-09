package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore by preferencesDataStore(name = "live_iptv_settings")

enum class AspectMode(val label: String) {
    FIT("Ajuster"),
    ZOOM("Remplir"),
    FILL("Étirer")
}

data class AppSettings(
    val aspectMode: AspectMode = AspectMode.FIT,
    val keepScreenOn: Boolean = true,
    val autoPlayNextOnError: Boolean = false,
    val overlayTimeoutSeconds: Int = 4,
    val customUserAgent: String = "LiveIPTV/2.0 (Android)"
)

class SettingsStore(private val context: Context) {

    private object Keys {
        val ASPECT_MODE = stringPreferencesKey("aspect_mode")
        val KEEP_SCREEN_ON = booleanPreferencesKey("keep_screen_on")
        val AUTO_PLAY_NEXT_ON_ERROR = booleanPreferencesKey("auto_play_next_on_error")
        val OVERLAY_TIMEOUT = intPreferencesKey("overlay_timeout_seconds")
        val USER_AGENT = stringPreferencesKey("custom_user_agent")
    }

    val settingsFlow: Flow<AppSettings> = context.settingsDataStore.data.map { prefs ->
        val mode = prefs[Keys.ASPECT_MODE]?.let { name ->
            AspectMode.entries.firstOrNull { it.name == name }
        } ?: AspectMode.FIT

        AppSettings(
            aspectMode = mode,
            keepScreenOn = prefs[Keys.KEEP_SCREEN_ON] ?: true,
            autoPlayNextOnError = prefs[Keys.AUTO_PLAY_NEXT_ON_ERROR] ?: false,
            overlayTimeoutSeconds = (prefs[Keys.OVERLAY_TIMEOUT] ?: 4).coerceIn(2, 10),
            customUserAgent = prefs[Keys.USER_AGENT]?.takeIf { it.isNotBlank() }
                ?: "LiveIPTV/2.0 (Android)"
        )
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
        val cleaned = userAgent.trim().ifBlank { "LiveIPTV/2.0 (Android)" }
        context.settingsDataStore.edit { it[Keys.USER_AGENT] = cleaned }
    }
}
