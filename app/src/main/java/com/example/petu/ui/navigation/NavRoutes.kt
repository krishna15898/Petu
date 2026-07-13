package com.example.petu.ui.navigation

import kotlinx.serialization.Serializable

@Serializable object HomeRoute
@Serializable object AppsRoute
@Serializable object SettingsRoute
@Serializable object ModelSelectionRoute
@Serializable object AiProviderKeysRoute
@Serializable object NutritionTargetsRoute
@Serializable object TargetSettingRoute
@Serializable object ExportImportRoute
@Serializable object CaptureRoute
@Serializable object TextInputRoute
@Serializable object SavedMealsRoute
@Serializable object DailyAnalysisRoute

@Serializable
data class AnalysisRoute(
    val mealId: Long? = null,
    val imageUri: String? = null,
    val savedMealId: Int? = null,
    val textResultJson: String? = null,
)
