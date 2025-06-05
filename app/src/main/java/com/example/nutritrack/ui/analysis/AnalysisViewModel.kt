package com.example.nutritrack.ui.analysis

import AnalysisUiState
import android.graphics.Bitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.nutritrack.domain.repository.NutritionAnalyzer // Import the REAL interface
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class AnalysisViewModel @Inject constructor(
    private val nutritionAnalyzer: NutritionAnalyzer // Hilt will provide RemoteLlmAnalyzerImpl
) : ViewModel() {

    private val _uiState = MutableStateFlow(AnalysisUiState())
    val uiState = _uiState.asStateFlow()

    fun analyzeImage(imageBitmap: Bitmap) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = null) }

            // The prompt is crucial! We ask for JSON to make parsing easy later.
            val prompt = """
                Identify the food item in this image. 
                Provide an estimation of its nutritional content.
                Respond ONLY with a JSON object that has two keys: "foodName" (string) and "nutrients" (an array of objects, where each object has "name", "amount", and "unit" keys).
                Example: {"foodName": "Apple", "nutrients": [{"name": "Calories", "amount": 95, "unit": "kcal"}]}
            """.trimIndent()

            // REAL API CALL
            val result = nutritionAnalyzer.analyzeNutrition(imageBitmap, prompt)

            result.onSuccess { resultText ->
                _uiState.update { it.copy(isLoading = false, analysisResult = resultText) }
            }.onFailure { exception ->
                _uiState.update { it.copy(isLoading = false, error = exception.message) }
            }
        }
    }
}