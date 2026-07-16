package com.example.petu.feature.nutrition.domain.repository

import kotlinx.coroutines.flow.Flow

// Add the new settings to the data class
data class UserPreferences(
    val selectedModelId: String,
    val isAutoBackupEnabled: Boolean,
    val shouldOverrideBackup: Boolean,
    val backupFolderUri: String?, // To store the path to the selected backup folder
    val weight: String = "",
    val height: String = "",
    val age: String = "",
    val gender: String = "Male",
    val activityLevel: String = "Sedentary",
    val goal: String = "Maintain weight"
)

interface UserPreferencesRepository {
    val userPreferences: Flow<UserPreferences>
    suspend fun updateSelectedModel(modelId: String)
    // Add methods to update the new settings
    suspend fun updateAutoBackupEnabled(isEnabled: Boolean)
    suspend fun updateShouldOverrideBackup(shouldOverride: Boolean)
    suspend fun updateBackupFolderUri(uri: String?)

    suspend fun updateTargetSettingInfo(
        weight: String,
        height: String,
        age: String,
        gender: String,
        activityLevel: String,
        goal: String
    )
}