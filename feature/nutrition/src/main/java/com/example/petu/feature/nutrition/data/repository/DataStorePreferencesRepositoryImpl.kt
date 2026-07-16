package com.example.petu.feature.nutrition.data.repository

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.example.petu.feature.nutrition.domain.repository.UserPreferences
import com.example.petu.feature.nutrition.domain.repository.UserPreferencesRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject

class DataStorePreferencesRepositoryImpl @Inject constructor(
    private val dataStore: DataStore<Preferences>
) : UserPreferencesRepository {

    // Define keys for the new preferences
    private object Keys {
        val SELECTED_MODEL_ID = stringPreferencesKey("selected_model_id")
        val AUTO_BACKUP_ENABLED = booleanPreferencesKey("auto_backup_enabled")
        val OVERRIDE_BACKUP = booleanPreferencesKey("override_backup")
        val BACKUP_FOLDER_URI = stringPreferencesKey("backup_folder_uri")
        val WEIGHT = stringPreferencesKey("weight")
        val HEIGHT = stringPreferencesKey("height")
        val AGE = stringPreferencesKey("age")
        val GENDER = stringPreferencesKey("gender")
        val ACTIVITY_LEVEL = stringPreferencesKey("activity_level")
        val GOAL = stringPreferencesKey("goal")
    }

    override val userPreferences: Flow<UserPreferences> = dataStore.data
        .map { preferences ->
            UserPreferences(
                selectedModelId = preferences[Keys.SELECTED_MODEL_ID] ?: "gemini-1.5-pro-latest",
                // Provide default values (both enabled by default)
                isAutoBackupEnabled = preferences[Keys.AUTO_BACKUP_ENABLED] ?: false,
                shouldOverrideBackup = preferences[Keys.OVERRIDE_BACKUP] ?: true,
                backupFolderUri = preferences[Keys.BACKUP_FOLDER_URI],
                weight = preferences[Keys.WEIGHT] ?: "",
                height = preferences[Keys.HEIGHT] ?: "",
                age = preferences[Keys.AGE] ?: "",
                gender = preferences[Keys.GENDER] ?: "Male",
                activityLevel = preferences[Keys.ACTIVITY_LEVEL] ?: "Sedentary",
                goal = preferences[Keys.GOAL] ?: "Maintain weight"
            )
        }

    override suspend fun updateSelectedModel(modelId: String) {
        dataStore.edit { preferences ->
            preferences[Keys.SELECTED_MODEL_ID] = modelId
        }
    }

    // Implement the new methods
    override suspend fun updateAutoBackupEnabled(isEnabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[Keys.AUTO_BACKUP_ENABLED] = isEnabled
        }
    }

    override suspend fun updateShouldOverrideBackup(shouldOverride: Boolean) {
        dataStore.edit { preferences ->
            preferences[Keys.OVERRIDE_BACKUP] = shouldOverride
        }
    }

    override suspend fun updateBackupFolderUri(uri: String?) {
        dataStore.edit { preferences ->
            if (uri != null) {
                preferences[Keys.BACKUP_FOLDER_URI] = uri
            } else {
                preferences.remove(Keys.BACKUP_FOLDER_URI)
            }
        }
    }

    override suspend fun updateTargetSettingInfo(
        weight: String,
        height: String,
        age: String,
        gender: String,
        activityLevel: String,
        goal: String
    ) {
        dataStore.edit { preferences ->
            preferences[Keys.WEIGHT] = weight
            preferences[Keys.HEIGHT] = height
            preferences[Keys.AGE] = age
            preferences[Keys.GENDER] = gender
            preferences[Keys.ACTIVITY_LEVEL] = activityLevel
            preferences[Keys.GOAL] = goal
        }
    }
}