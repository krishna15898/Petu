package com.example.petu.feature.nutrition.ui.analysis

import com.example.petu.feature.nutrition.data.dto.ParsedNutritionResponse
import android.net.Uri

enum class AnalysisErrorKind { GENERIC, IMAGE_UNSUPPORTED }

data class AnalysisUiState(
    val isLoading: Boolean = false,
    val analysisResult: ParsedNutritionResponse? = null,
    val error: String? = null,
    val errorKind: AnalysisErrorKind? = null,
    val isEditingLoggedMeal: Boolean = false,
    val imageUri: Uri? = null,
    val mealId: Long? = null,
    val imageFileName: String? = null,
    val timestamp: Long? = null,
    val fitbitLogId: Long? = null,
    val selectedDate: Long? = null
)
