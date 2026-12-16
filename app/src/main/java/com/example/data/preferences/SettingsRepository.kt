package com.example.data.preferences

import android.content.Context
import android.os.Build
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.util.UUID

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "kilatdrop_settings")

enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK
}

object ThemeResolver {
    fun resolveIsDarkTheme(mode: ThemeMode, systemIsDark: Boolean): Boolean {
        return when (mode) {
            ThemeMode.SYSTEM -> systemIsDark
            ThemeMode.LIGHT -> false
            ThemeMode.DARK -> true
        }
    }

    fun toggleManualMode(currentMode: ThemeMode, systemIsDark: Boolean): ThemeMode {
        val currentlyDark = resolveIsDarkTheme(currentMode, systemIsDark)
        return if (currentlyDark) ThemeMode.LIGHT else ThemeMode.DARK
    }

    fun fromStorage(modeName: String?, legacyDarkTheme: Boolean?): ThemeMode {
        if (modeName != null) {
            return runCatching { ThemeMode.valueOf(modeName) }.getOrDefault(ThemeMode.SYSTEM)
        }
        if (legacyDarkTheme != null) {
            return if (legacyDarkTheme) ThemeMode.DARK else ThemeMode.LIGHT
        }
        return ThemeMode.SYSTEM
    }
}

data class UserSettings(
    val deviceAlias: String = Build.MODEL ?: "Perangkat Android",
    val requireSasVerification: Boolean = true,
    val autoSaveToDownloads: Boolean = true,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val bandwidthLimitKbps: Int = 0,
    val autoResumeEnabled: Boolean = true,
    val onlineServerUrl: String = "",
    val autoCompressEnabled: Boolean = false,
    val telemetryDeviceId: String = "",
    val telemetryUserName: String = "",
    val telemetryShareEnabled: Boolean = true,
    val telemetryLocationEnabled: Boolean = true,
    val telemetryRelayUrl: String = ""
)

class SettingsRepository(private val context: Context) {

    private object Keys {
        val DEVICE_ALIAS = stringPreferencesKey("device_alias")
        val REQUIRE_SAS = booleanPreferencesKey("require_sas_verification")
        val AUTO_SAVE_DOWNLOADS = booleanPreferencesKey("auto_save_downloads")
        val LEGACY_DARK_THEME = booleanPreferencesKey("dark_theme")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val BANDWIDTH_LIMIT_KBPS = intPreferencesKey("bandwidth_limit_kbps")
        val AUTO_RESUME_ENABLED = booleanPreferencesKey("auto_resume_enabled")
        val ONLINE_SERVER_URL = stringPreferencesKey("online_server_url")
        val AUTO_COMPRESS_ENABLED = booleanPreferencesKey("auto_compress_enabled")
        val TELEMETRY_DEVICE_ID = stringPreferencesKey("telemetry_device_id")
        val TELEMETRY_USER_NAME = stringPreferencesKey("telemetry_user_name")
        val TELEMETRY_SHARE_ENABLED = booleanPreferencesKey("telemetry_share_enabled")
        val TELEMETRY_LOCATION_ENABLED = booleanPreferencesKey("telemetry_location_enabled")
        val TELEMETRY_RELAY_URL = stringPreferencesKey("telemetry_relay_url")
    }

    val settingsFlow: Flow<UserSettings> = context.dataStore.data.map { prefs ->
        UserSettings(
            deviceAlias = prefs[Keys.DEVICE_ALIAS] ?: (Build.MODEL ?: "Perangkat Android"),
            requireSasVerification = prefs[Keys.REQUIRE_SAS] ?: true,
            autoSaveToDownloads = prefs[Keys.AUTO_SAVE_DOWNLOADS] ?: true,
            themeMode = ThemeResolver.fromStorage(
                modeName = prefs[Keys.THEME_MODE],
                legacyDarkTheme = prefs[Keys.LEGACY_DARK_THEME]
            ),
            bandwidthLimitKbps = (prefs[Keys.BANDWIDTH_LIMIT_KBPS] ?: 0).coerceAtLeast(0),
            autoResumeEnabled = prefs[Keys.AUTO_RESUME_ENABLED] ?: true,
            onlineServerUrl = prefs[Keys.ONLINE_SERVER_URL] ?: "",
            autoCompressEnabled = prefs[Keys.AUTO_COMPRESS_ENABLED] ?: false,
            telemetryDeviceId = prefs[Keys.TELEMETRY_DEVICE_ID] ?: "",
            telemetryUserName = prefs[Keys.TELEMETRY_USER_NAME] ?: "",
            telemetryShareEnabled = prefs[Keys.TELEMETRY_SHARE_ENABLED] ?: true,
            telemetryLocationEnabled = prefs[Keys.TELEMETRY_LOCATION_ENABLED] ?: true,
            telemetryRelayUrl = prefs[Keys.TELEMETRY_RELAY_URL] ?: ""
        )
    }

    suspend fun getOrCreateTelemetryDeviceId(): String {
        val existing = context.dataStore.data.first()[Keys.TELEMETRY_DEVICE_ID]
        if (!existing.isNullOrBlank()) return existing
        val generated = "botsdrop_" + UUID.randomUUID().toString().replace("-", "").take(12)
        context.dataStore.edit { it[Keys.TELEMETRY_DEVICE_ID] = generated }
        return generated
    }

    suspend fun updateDeviceAlias(alias: String) {
        val trimmed = alias.trim().take(32)
        if (trimmed.isNotEmpty()) {
            context.dataStore.edit { it[Keys.DEVICE_ALIAS] = trimmed }
        }
    }

    suspend fun updateRequireSasVerification(enabled: Boolean) {
        context.dataStore.edit { it[Keys.REQUIRE_SAS] = enabled }
    }

    suspend fun updateAutoSaveToDownloads(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AUTO_SAVE_DOWNLOADS] = enabled }
    }

    suspend fun updateThemeMode(mode: ThemeMode) {
        context.dataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun updateBandwidthLimitKbps(kbps: Int) {
        context.dataStore.edit { it[Keys.BANDWIDTH_LIMIT_KBPS] = kbps.coerceAtLeast(0) }
    }

    suspend fun updateAutoResumeEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AUTO_RESUME_ENABLED] = enabled }
    }

    suspend fun updateOnlineServerUrl(url: String) {
        val trimmed = url.trim().take(512)
        context.dataStore.edit { it[Keys.ONLINE_SERVER_URL] = trimmed }
    }

    suspend fun updateAutoCompressEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AUTO_COMPRESS_ENABLED] = enabled }
    }

    suspend fun updateTelemetryUserName(userName: String) {
        val trimmed = userName.trim().take(40)
        context.dataStore.edit { it[Keys.TELEMETRY_USER_NAME] = trimmed }
    }

    suspend fun updateTelemetryShareEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.TELEMETRY_SHARE_ENABLED] = enabled }
    }

    suspend fun updateTelemetryLocationEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.TELEMETRY_LOCATION_ENABLED] = enabled }
    }

    suspend fun updateTelemetryRelayUrl(url: String) {
        val trimmed = url.trim().take(512)
        context.dataStore.edit { it[Keys.TELEMETRY_RELAY_URL] = trimmed }
    }
}
