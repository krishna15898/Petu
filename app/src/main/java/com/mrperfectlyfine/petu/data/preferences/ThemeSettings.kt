package com.mrperfectlyfine.petu.data.preferences

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.mrperfectlyfine.petu.core.designsystem.theme.AccentColor
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ThemeSettings @Inject constructor(
    private val dataStore: DataStore<Preferences>
) {

    private val accentColorKey = stringPreferencesKey("accent_color")

    val accentColor: Flow<AccentColor> = dataStore.data
        .map { preferences ->
            val name = preferences[accentColorKey] ?: AccentColor.LILAC.name
            runCatching { AccentColor.valueOf(name) }.getOrDefault(AccentColor.LILAC)
        }

    suspend fun setAccentColor(accentColor: AccentColor) {
        dataStore.edit { settings ->
            settings[accentColorKey] = accentColor.name
        }
    }
}
