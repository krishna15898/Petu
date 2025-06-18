package com.example.petu.domain.repository

import kotlinx.coroutines.flow.Flow

// Defines the user's settings
data class UserPreferences(
    val selectedModelId: String
)

// The interface for our repository
interface UserPreferencesRepository {
    val userPreferences: Flow<UserPreferences>
    suspend fun updateSelectedModel(modelId: String)
}