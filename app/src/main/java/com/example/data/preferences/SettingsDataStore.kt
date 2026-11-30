package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.rfAtlasDataStore: DataStore<Preferences> by preferencesDataStore(name = "rf_atlas_settings")

data class AppSettings(
    val activeEnvironmentId: Long? = null,
    val darkThemeEnabled: Boolean = true,
    val defaultPhoneHeightMeters: Float = 1.25f,
    val batteryAwareScanning: Boolean = true,
    val wifiScanIntervalSec: Int = 30,
    val bleScanWindowSec: Int = 8,
    val autoRecordOnWalkthrough: Boolean = true,
    val showDiagnosticNotices: Boolean = true,
    val hasCompletedTutorial: Boolean = false
)

class SettingsDataStore(private val context: Context) {
    private object Keys {
        val ACTIVE_ENV_ID = longPreferencesKey("active_env_id")
        val DARK_THEME = booleanPreferencesKey("dark_theme")
        val PHONE_HEIGHT = floatPreferencesKey("default_phone_height_m")
        val BATTERY_AWARE = booleanPreferencesKey("battery_aware_scan")
        val WIFI_INTERVAL = intPreferencesKey("wifi_interval_sec")
        val BLE_WINDOW = intPreferencesKey("ble_window_sec")
        val AUTO_RECORD = booleanPreferencesKey("auto_record_walkthrough")
        val SHOW_DIAGNOSTICS = booleanPreferencesKey("show_diagnostics")
        val TUTORIAL_COMPLETED = booleanPreferencesKey("tutorial_completed")
    }

    val settingsFlow: Flow<AppSettings> = context.rfAtlasDataStore.data.map { prefs ->
        AppSettings(
            activeEnvironmentId = prefs[Keys.ACTIVE_ENV_ID],
            darkThemeEnabled = prefs[Keys.DARK_THEME] ?: true,
            defaultPhoneHeightMeters = prefs[Keys.PHONE_HEIGHT] ?: 1.25f,
            batteryAwareScanning = prefs[Keys.BATTERY_AWARE] ?: true,
            wifiScanIntervalSec = prefs[Keys.WIFI_INTERVAL] ?: 30,
            bleScanWindowSec = prefs[Keys.BLE_WINDOW] ?: 8,
            autoRecordOnWalkthrough = prefs[Keys.AUTO_RECORD] ?: true,
            showDiagnosticNotices = prefs[Keys.SHOW_DIAGNOSTICS] ?: true,
            hasCompletedTutorial = prefs[Keys.TUTORIAL_COMPLETED] ?: false
        )
    }

    suspend fun setActiveEnvironmentId(id: Long) {
        context.rfAtlasDataStore.edit { it[Keys.ACTIVE_ENV_ID] = id }
    }

    suspend fun setDarkTheme(enabled: Boolean) {
        context.rfAtlasDataStore.edit { it[Keys.DARK_THEME] = enabled }
    }

    suspend fun setDefaultPhoneHeight(meters: Float) {
        context.rfAtlasDataStore.edit { it[Keys.PHONE_HEIGHT] = meters.coerceIn(0.1f, 3.0f) }
    }

    suspend fun setBatteryAwareScanning(enabled: Boolean) {
        context.rfAtlasDataStore.edit { it[Keys.BATTERY_AWARE] = enabled }
    }

    suspend fun setWifiIntervalSec(seconds: Int) {
        context.rfAtlasDataStore.edit { it[Keys.WIFI_INTERVAL] = seconds.coerceIn(5, 300) }
    }

    suspend fun setBleWindowSec(seconds: Int) {
        context.rfAtlasDataStore.edit { it[Keys.BLE_WINDOW] = seconds.coerceIn(2, 60) }
    }

    suspend fun setAutoRecordOnWalkthrough(enabled: Boolean) {
        context.rfAtlasDataStore.edit { it[Keys.AUTO_RECORD] = enabled }
    }

    suspend fun setTutorialCompleted(completed: Boolean) {
        context.rfAtlasDataStore.edit { it[Keys.TUTORIAL_COMPLETED] = completed }
    }
}
