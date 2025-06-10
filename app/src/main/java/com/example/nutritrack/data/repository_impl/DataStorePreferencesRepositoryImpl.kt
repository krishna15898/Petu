package com.example.nutritrack.data.repository_impl

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.example.nutritrack.domain.repository.UserPreferences
import com.example.nutritrack.domain.repository.UserPreferencesRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject

class DataStorePreferencesRepositoryImpl @Inject constructor(
    private val dataStore: DataStore<Preferences>
) : UserPreferencesRepository {

    private object Keys {
        val SELECTED_MODEL_ID = stringPreferencesKey("selected_model_id")
    }

    override val userPreferences: Flow<UserPreferences> = dataStore.data
        .map { preferences ->
            UserPreferences(
                selectedModelId = preferences[Keys.SELECTED_MODEL_ID] ?: "gemini-1.5-pro" // Default to Gemini
            )
        }

    override suspend fun updateSelectedModel(modelId: String) {
        dataStore.edit { preferences ->
            preferences[Keys.SELECTED_MODEL_ID] = modelId
        }
    }
}