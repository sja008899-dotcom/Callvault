package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.recording.AudioQuality
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "callvault_settings")

enum class AppLanguage {
    SYSTEM,
    PERSIAN,
    ENGLISH
}

data class UserSettings(
    val autoMonitorEnabled: Boolean = false,
    val autoImportEnabled: Boolean = true,
    val micFallbackEnabled: Boolean = false,
    val exportToMediaStore: Boolean = false,
    val audioQuality: AudioQuality = AudioQuality.STANDARD,
    val linkedFolderUri: String? = null,
    val linkedFolderDisplayName: String? = null,
    val autoCleanupDays: Int = 0, // 0 = disabled
    val appLockEnabled: Boolean = false,
    val consentAccepted: Boolean = false,
    val setupWizardCompleted: Boolean = false,
    val appLanguage: AppLanguage = AppLanguage.SYSTEM,
    val autoMonitorUserDisabled: Boolean = false,
    val micFallbackUserDisabled: Boolean = false
)

class SettingsRepository(private val context: Context) {

    private object Keys {
        val AUTO_MONITOR = booleanPreferencesKey("auto_monitor_enabled")
        val AUTO_IMPORT = booleanPreferencesKey("auto_import_enabled")
        val MIC_FALLBACK = booleanPreferencesKey("mic_fallback_enabled")
        val EXPORT_MEDIASTORE = booleanPreferencesKey("export_mediastore")
        val AUDIO_QUALITY = stringPreferencesKey("audio_quality")
        val LINKED_FOLDER_URI = stringPreferencesKey("linked_folder_uri")
        val LINKED_FOLDER_NAME = stringPreferencesKey("linked_folder_name")
        val AUTO_CLEANUP_DAYS = intPreferencesKey("auto_cleanup_days")
        val APP_LOCK = booleanPreferencesKey("app_lock_enabled")
        val CONSENT_ACCEPTED = booleanPreferencesKey("consent_accepted")
        val SETUP_COMPLETED = booleanPreferencesKey("setup_wizard_completed")
        val APP_LANGUAGE = stringPreferencesKey("app_language")
        val AUTO_MONITOR_USER_DISABLED = booleanPreferencesKey("auto_monitor_user_disabled")
        val MIC_FALLBACK_USER_DISABLED = booleanPreferencesKey("mic_fallback_user_disabled")
    }

    val settingsFlow: Flow<UserSettings> = context.dataStore.data.map { prefs ->
        UserSettings(
            autoMonitorEnabled = prefs[Keys.AUTO_MONITOR] ?: false,
            autoImportEnabled = prefs[Keys.AUTO_IMPORT] ?: true,
            micFallbackEnabled = prefs[Keys.MIC_FALLBACK] ?: false,
            exportToMediaStore = prefs[Keys.EXPORT_MEDIASTORE] ?: false,
            audioQuality = prefs[Keys.AUDIO_QUALITY]?.let {
                runCatching { AudioQuality.valueOf(it) }.getOrNull()
            } ?: AudioQuality.STANDARD,
            linkedFolderUri = prefs[Keys.LINKED_FOLDER_URI],
            linkedFolderDisplayName = prefs[Keys.LINKED_FOLDER_NAME],
            autoCleanupDays = prefs[Keys.AUTO_CLEANUP_DAYS] ?: 0,
            appLockEnabled = prefs[Keys.APP_LOCK] ?: false,
            consentAccepted = prefs[Keys.CONSENT_ACCEPTED] ?: false,
            setupWizardCompleted = prefs[Keys.SETUP_COMPLETED] ?: false,
            appLanguage = prefs[Keys.APP_LANGUAGE]?.let {
                runCatching { AppLanguage.valueOf(it) }.getOrNull()
            } ?: AppLanguage.SYSTEM,
            autoMonitorUserDisabled = prefs[Keys.AUTO_MONITOR_USER_DISABLED] ?: false,
            micFallbackUserDisabled = prefs[Keys.MIC_FALLBACK_USER_DISABLED] ?: false
        )
    }

    suspend fun getSnapshot(): UserSettings = settingsFlow.first()

    suspend fun setAutoMonitorEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AUTO_MONITOR] = enabled }
    }

    suspend fun setAutoMonitorUserDisabled(disabled: Boolean) {
        context.dataStore.edit { it[Keys.AUTO_MONITOR_USER_DISABLED] = disabled }
    }

    suspend fun setAutoImportEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AUTO_IMPORT] = enabled }
    }

    suspend fun setMicFallbackEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.MIC_FALLBACK] = enabled }
    }

    suspend fun setMicFallbackUserDisabled(disabled: Boolean) {
        context.dataStore.edit { it[Keys.MIC_FALLBACK_USER_DISABLED] = disabled }
    }

    suspend fun setExportToMediaStore(enabled: Boolean) {
        context.dataStore.edit { it[Keys.EXPORT_MEDIASTORE] = enabled }
    }

    suspend fun setAudioQuality(quality: AudioQuality) {
        context.dataStore.edit { it[Keys.AUDIO_QUALITY] = quality.name }
    }

    suspend fun setLinkedFolder(uri: String?, displayName: String?) {
        context.dataStore.edit { prefs ->
            if (uri == null) {
                prefs.remove(Keys.LINKED_FOLDER_URI)
                prefs.remove(Keys.LINKED_FOLDER_NAME)
            } else {
                prefs[Keys.LINKED_FOLDER_URI] = uri
                if (displayName != null) {
                    prefs[Keys.LINKED_FOLDER_NAME] = displayName
                }
            }
        }
    }

    suspend fun setAutoCleanupDays(days: Int) {
        context.dataStore.edit { it[Keys.AUTO_CLEANUP_DAYS] = days.coerceAtLeast(0) }
    }

    suspend fun setAppLockEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.APP_LOCK] = enabled }
    }

    suspend fun setConsentAccepted(accepted: Boolean) {
        context.dataStore.edit { it[Keys.CONSENT_ACCEPTED] = accepted }
    }

    suspend fun setSetupWizardCompleted(completed: Boolean) {
        context.dataStore.edit { it[Keys.SETUP_COMPLETED] = completed }
    }

    suspend fun setAppLanguage(language: AppLanguage) {
        context.dataStore.edit { it[Keys.APP_LANGUAGE] = language.name }
    }
}
