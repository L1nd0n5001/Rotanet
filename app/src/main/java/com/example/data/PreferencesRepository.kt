package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

enum class AppThemeMode(val label: String) {
    DARK("Escuro"),
    LIGHT("Claro"),
    SYSTEM("Sistema")
}

data class AppPreferences(
    val themeMode: AppThemeMode = AppThemeMode.DARK,
    val externalLookupsConsent: Boolean = true,
    val autoSaveSecurityOccurrences: Boolean = true,
    val includeLogsInReports: Boolean = false,
    val networkAlertsEnabled: Boolean = true,
    val notifyNewDevices: Boolean = true,
    val notifyUnauthorizedRouter: Boolean = true,
    val notifyCyberAttacks: Boolean = true,
    val trustedDeviceKeys: Set<String> = emptySet(),
    val gatewayBaselineMac: String = ""
)

private val Context.rotaNetDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "rotanet_preferences"
)

class PreferencesRepository(private val context: Context) {

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val EXTERNAL_LOOKUPS_CONSENT = booleanPreferencesKey("external_lookups_consent")
        val AUTO_SAVE_SECURITY = booleanPreferencesKey("auto_save_security_occurrences")
        val INCLUDE_LOGS_REPORTS = booleanPreferencesKey("include_logs_in_reports")
        val NETWORK_ALERTS_ENABLED = booleanPreferencesKey("network_alerts_enabled")
        val NOTIFY_NEW_DEVICES = booleanPreferencesKey("notify_new_devices")
        val NOTIFY_UNAUTHORIZED_ROUTER = booleanPreferencesKey("notify_unauthorized_router")
        val NOTIFY_CYBER_ATTACKS = booleanPreferencesKey("notify_cyber_attacks")
        val TRUSTED_DEVICE_KEYS = stringSetPreferencesKey("trusted_device_keys")
        val GATEWAY_BASELINE_MAC = stringPreferencesKey("gateway_baseline_mac")
    }

    val preferencesFlow: Flow<AppPreferences> = context.rotaNetDataStore.data
        .catch { ex ->
            if (ex is IOException) {
                emit(androidx.datastore.preferences.core.emptyPreferences())
            } else {
                throw ex
            }
        }
        .map { prefs ->
            val modeName = prefs[Keys.THEME_MODE] ?: AppThemeMode.DARK.name
            val mode = runCatching { AppThemeMode.valueOf(modeName) }.getOrDefault(AppThemeMode.DARK)
            AppPreferences(
                themeMode = mode,
                externalLookupsConsent = prefs[Keys.EXTERNAL_LOOKUPS_CONSENT] ?: true,
                autoSaveSecurityOccurrences = prefs[Keys.AUTO_SAVE_SECURITY] ?: true,
                includeLogsInReports = prefs[Keys.INCLUDE_LOGS_REPORTS] ?: false,
                networkAlertsEnabled = prefs[Keys.NETWORK_ALERTS_ENABLED] ?: true,
                notifyNewDevices = prefs[Keys.NOTIFY_NEW_DEVICES] ?: true,
                notifyUnauthorizedRouter = prefs[Keys.NOTIFY_UNAUTHORIZED_ROUTER] ?: true,
                notifyCyberAttacks = prefs[Keys.NOTIFY_CYBER_ATTACKS] ?: true,
                trustedDeviceKeys = prefs[Keys.TRUSTED_DEVICE_KEYS] ?: emptySet(),
                gatewayBaselineMac = prefs[Keys.GATEWAY_BASELINE_MAC] ?: ""
            )
        }

    suspend fun setThemeMode(mode: AppThemeMode) {
        context.rotaNetDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setExternalLookupsConsent(enabled: Boolean) {
        context.rotaNetDataStore.edit { it[Keys.EXTERNAL_LOOKUPS_CONSENT] = enabled }
    }

    suspend fun setAutoSaveSecurityOccurrences(enabled: Boolean) {
        context.rotaNetDataStore.edit { it[Keys.AUTO_SAVE_SECURITY] = enabled }
    }

    suspend fun setIncludeLogsInReports(enabled: Boolean) {
        context.rotaNetDataStore.edit { it[Keys.INCLUDE_LOGS_REPORTS] = enabled }
    }

    suspend fun setNetworkAlertsEnabled(enabled: Boolean) {
        context.rotaNetDataStore.edit { it[Keys.NETWORK_ALERTS_ENABLED] = enabled }
    }

    suspend fun setNotifyNewDevices(enabled: Boolean) {
        context.rotaNetDataStore.edit { it[Keys.NOTIFY_NEW_DEVICES] = enabled }
    }

    suspend fun setNotifyUnauthorizedRouter(enabled: Boolean) {
        context.rotaNetDataStore.edit { it[Keys.NOTIFY_UNAUTHORIZED_ROUTER] = enabled }
    }

    suspend fun setNotifyCyberAttacks(enabled: Boolean) {
        context.rotaNetDataStore.edit { it[Keys.NOTIFY_CYBER_ATTACKS] = enabled }
    }

    suspend fun setTrustedDeviceKeys(keys: Set<String>) {
        context.rotaNetDataStore.edit { it[Keys.TRUSTED_DEVICE_KEYS] = keys }
    }

    suspend fun setGatewayBaselineMac(mac: String) {
        context.rotaNetDataStore.edit { it[Keys.GATEWAY_BASELINE_MAC] = mac.uppercase() }
    }
}
