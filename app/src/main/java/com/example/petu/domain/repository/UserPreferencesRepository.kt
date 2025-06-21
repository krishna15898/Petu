package com.example.petu.domain.repository

import kotlinx.coroutines.flow.Flow

// Add the new settings to the data class
data class UserPreferences(
    val selectedModelId: String,
    val isAutoBackupEnabled: Boolean,
    val shouldOverrideBackup: Boolean,
    val backupFolderUri: String? // To store the path to the selected backup folder
)

interface UserPreferencesRepository {
    val userPreferences: Flow<UserPreferences>
    suspend fun updateSelectedModel(modelId: String)
    // Add methods to update the new settings
    suspend fun updateAutoBackupEnabled(isEnabled: Boolean)
    suspend fun updateShouldOverrideBackup(shouldOverride: Boolean)
    suspend fun updateBackupFolderUri(uri: String?)
}