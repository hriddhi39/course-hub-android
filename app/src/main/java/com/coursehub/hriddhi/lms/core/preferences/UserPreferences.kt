package com.coursehub.hriddhi.lms.core.preferences

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.dataStore by preferencesDataStore(name = "coursehub_preferences")

data class AppPreferencesState(
    val darkTheme: Boolean = true,
    val reducedMotion: Boolean = false,
    val pushMessagesEnabled: Boolean = true,
    val pushAnnouncementsEnabled: Boolean = true,
    val lastKnownFcmToken: String = ""
)

@Singleton
class UserPreferences @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private object Keys {
        val DARK_THEME = booleanPreferencesKey("dark_theme")
        val REDUCED_MOTION = booleanPreferencesKey("reduced_motion")
        val PUSH_MESSAGES = booleanPreferencesKey("push_messages")
        val PUSH_ANNOUNCEMENTS = booleanPreferencesKey("push_announcements")
        val LAST_FCM_TOKEN = stringPreferencesKey("last_fcm_token")
    }

    val state: Flow<AppPreferencesState> = context.dataStore.data.map { prefs ->
        AppPreferencesState(
            darkTheme = prefs[Keys.DARK_THEME] ?: true,
            reducedMotion = prefs[Keys.REDUCED_MOTION] ?: false,
            pushMessagesEnabled = prefs[Keys.PUSH_MESSAGES] ?: true,
            pushAnnouncementsEnabled = prefs[Keys.PUSH_ANNOUNCEMENTS] ?: true,
            lastKnownFcmToken = prefs[Keys.LAST_FCM_TOKEN] ?: ""
        )
    }

    suspend fun setDarkTheme(enabled: Boolean) {
        context.dataStore.edit { it[Keys.DARK_THEME] = enabled }
    }

    suspend fun setReducedMotion(enabled: Boolean) {
        context.dataStore.edit { it[Keys.REDUCED_MOTION] = enabled }
    }

    suspend fun setPushMessagesEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.PUSH_MESSAGES] = enabled }
    }

    suspend fun setPushAnnouncementsEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.PUSH_ANNOUNCEMENTS] = enabled }
    }

    suspend fun setLastFcmToken(token: String) {
        context.dataStore.edit { it[Keys.LAST_FCM_TOKEN] = token }
    }
}
