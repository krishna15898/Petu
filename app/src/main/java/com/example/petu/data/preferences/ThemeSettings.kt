package com.example.petu.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ThemeSettings @Inject constructor(
    private val dataStore: DataStore<Preferences>
) {

    private val themeKey = stringPreferencesKey("theme")

    val theme: Flow<Theme> = dataStore.data
        .map { preferences ->
            val themeName = preferences[themeKey] ?: Theme.SYSTEM.name
            Theme.valueOf(themeName)
        }

    suspend fun setTheme(theme: Theme) {
        dataStore.edit { settings ->
            settings[themeKey] = theme.name
        }
    }
}

enum class Theme {
    LIGHT, DARK, SYSTEM
}