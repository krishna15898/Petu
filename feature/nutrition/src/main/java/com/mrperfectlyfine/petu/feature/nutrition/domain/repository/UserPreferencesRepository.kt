package com.mrperfectlyfine.petu.feature.nutrition.domain.repository

import kotlinx.coroutines.flow.Flow

/** Nutrition's AI-target-computation profile. Auto-backup and model-selection
 * settings used to live here too - moved to AutoBackupPreferences (:core:backup)
 * and AiSettings (:core:ai) respectively, since neither is nutrition-specific. */
data class UserPreferences(
    val weight: String = "",
    val height: String = "",
    val age: String = "",
    val gender: String = "Male",
    val activityLevel: String = "Sedentary",
    val goal: String = "Maintain weight"
)

interface UserPreferencesRepository {
    val userPreferences: Flow<UserPreferences>

    suspend fun updateTargetSettingInfo(
        weight: String,
        height: String,
        age: String,
        gender: String,
        activityLevel: String,
        goal: String
    )
}