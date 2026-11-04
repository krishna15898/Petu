package com.example.petu.feature.nutrition.ui.analysis

import com.example.petu.feature.nutrition.data.dto.ParsedNutritionResponse
import android.net.Uri

data class AnalysisUiState(
    val isLoading: Boolean = false,
    val isSavingMeal: Boolean = false,
    val isRotatingPhoto: Boolean = false,
    val analysisResult: ParsedNutritionResponse? = null,
    val aiResultRevision: String? = null,
    val error: String? = null,
    val isEditingLoggedMeal: Boolean = false,
    val imageUri: Uri? = null,
    val mealId: Long? = null,
    val imageFileName: String? = null,
    val timestamp: Long? = null,
    val googleHealthLogName: String? = null,
    val selectedDate: Long? = null
)
