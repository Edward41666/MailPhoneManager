package com.mailphonemanager.app.data.prefs

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch

private val Context.mpmDataStore by preferencesDataStore(name = "mpm_settings")

data class AppSettings(
    val loaded: Boolean = false,
    val theme: String = THEME_SYSTEM,
    val language: String = LANG_PT,
    val lockEnabled: Boolean = false,
    val biometricEnabled: Boolean = false,
    val notificationsEnabled: Boolean = true
) {
    companion object {
        const val THEME_SYSTEM = "system"
        const val THEME_LIGHT = "light"
        const val THEME_DARK = "dark"
        const val LANG_PT = "pt-BR"
        const val LANG_EN = "en"
    }
}

class SettingsStore(context: Context) {
    private val appContext = context.applicationContext
    private val dataStore = appContext.mpmDataStore

    private val _settings = MutableStateFlow(AppSettings())
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    init {
        scope.launch {
            dataStore.data.catch { emit(emptyPreferences()) }.collect { prefs ->
                _settings.value = AppSettings(
                    loaded = true,
                    theme = prefs[THEME] ?: AppSettings.THEME_SYSTEM,
                    language = prefs[LANGUAGE] ?: AppSettings.LANG_PT,
                    lockEnabled = prefs[LOCK_ENABLED] ?: false,
                    biometricEnabled = prefs[BIOMETRIC_ENABLED] ?: false,
                    notificationsEnabled = prefs[NOTIFICATIONS_ENABLED] ?: true
                )
            }
        }
    }

    suspend fun setTheme(value: String) = dataStore.edit { it[THEME] = value }
    suspend fun setLanguage(value: String) = dataStore.edit { it[LANGUAGE] = value }
    suspend fun setLockEnabled(value: Boolean) = dataStore.edit { it[LOCK_ENABLED] = value }
    suspend fun setBiometricEnabled(value: Boolean) = dataStore.edit { it[BIOMETRIC_ENABLED] = value }
    suspend fun setNotificationsEnabled(value: Boolean) = dataStore.edit { it[NOTIFICATIONS_ENABLED] = value }

    companion object {
        private val THEME = stringPreferencesKey("theme")
        private val LANGUAGE = stringPreferencesKey("language")
        private val LOCK_ENABLED = booleanPreferencesKey("lock_enabled")
        private val BIOMETRIC_ENABLED = booleanPreferencesKey("biometric_enabled")
        private val NOTIFICATIONS_ENABLED = booleanPreferencesKey("notifications_enabled")
    }
}
