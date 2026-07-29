package com.example.petu.feature.nutrition.ui.navigation

import kotlinx.serialization.Serializable

@Serializable object NutritionSettingsRoute
@Serializable object NutritionTargetsRoute
@Serializable object TargetSettingRoute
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
