package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.chimexDataStore: DataStore<Preferences> by preferencesDataStore(name = "chimex_voice_prefs")

class PreferencesDataStore(context: Context) {
    private val dataStore = context.applicationContext.chimexDataStore

    private object Keys {
        val ONBOARDING_SEEN = booleanPreferencesKey("onboarding_seen")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val PREFERRED_LANGUAGE = stringPreferencesKey("preferred_language")
    }

    val onboardingSeen: Flow<Boolean> = dataStore.data.map { prefs ->
        prefs[Keys.ONBOARDING_SEEN] ?: false
    }

    val themeMode: Flow<ThemeMode> = dataStore.data.map { prefs ->
        ThemeMode.fromKey(prefs[Keys.THEME_MODE])
    }

    val preferredLanguage: Flow<String> = dataStore.data.map { prefs ->
        prefs[Keys.PREFERRED_LANGUAGE] ?: "en-US"
    }

    suspend fun setOnboardingSeen(seen: Boolean) {
        dataStore.edit { prefs -> prefs[Keys.ONBOARDING_SEEN] = seen }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        dataStore.edit { prefs -> prefs[Keys.THEME_MODE] = mode.key }
    }

    suspend fun setPreferredLanguage(languageTag: String) {
        dataStore.edit { prefs -> prefs[Keys.PREFERRED_LANGUAGE] = languageTag }
    }
}
