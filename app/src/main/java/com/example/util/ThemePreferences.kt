package com.example.util

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.somitiDataStore: DataStore<Preferences> by preferencesDataStore(name = "somiti_prefs")

class ThemePreferences(private val context: Context) {
    private val darkModeKey = booleanPreferencesKey("dark_mode_enabled")
    private val notificationPromptHandledKey = booleanPreferencesKey("notification_prompt_handled")

    val isDarkMode: Flow<Boolean> = context.somitiDataStore.data.map { prefs ->
        prefs[darkModeKey] ?: false
    }

    val notificationPromptHandled: Flow<Boolean> = context.somitiDataStore.data.map { prefs ->
        prefs[notificationPromptHandledKey] ?: false
    }

    suspend fun setDarkMode(enabled: Boolean) {
        context.somitiDataStore.edit { prefs ->
            prefs[darkModeKey] = enabled
        }
    }

    suspend fun setNotificationPromptHandled(handled: Boolean) {
        context.somitiDataStore.edit { prefs ->
            prefs[notificationPromptHandledKey] = handled
        }
    }
}
