package com.example.petu.feature.nutrition.ui.analysis

import com.example.petu.feature.nutrition.data.dto.ParsedNutritionResponse
import android.net.Uri

data class AnalysisUiState(
    val isLoading: Boolean = false,
    val analysisResult: ParsedNutritionResponse? = null,
    val error: String? = null,
    val unsupportedImageModelName: String? = null,
    val isEditingLoggedMeal: Boolean = false,
    val imageUri: Uri? = null,
    val mealId: Long? = null,
    val imageFileName: String? = null,
    val timestamp: Long? = null,
    val fitbitLogId: Long? = null,
    val selectedDate: Long? = null
)
