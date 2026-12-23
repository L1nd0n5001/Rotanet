package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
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
    val includeLogsInReports: Boolean = false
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
                includeLogsInReports = prefs[Keys.INCLUDE_LOGS_REPORTS] ?: false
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
}
