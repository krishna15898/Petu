package com.example.nutritrack.ui.analysis

import android.graphics.Bitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

// Dummy NutritionAnalyzer for now, we will create the real one next
interface NutritionAnalyzer {
    suspend fun analyzeNutrition(imageBitmap: Bitmap, prompt: String): Result<String>
}

@HiltViewModel
class AnalysisViewModel @Inject constructor(
    // We will inject the real analyzer here later
) : ViewModel() {

    private val _uiState = MutableStateFlow(AnalysisUiState())
    val uiState = _uiState.asStateFlow()

    fun analyzeImage(imageBitmap: Bitmap) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = null) }

            // This is where we will call the REAL analyzer
            // For now, let's simulate a delay and response
            kotlinx.coroutines.delay(2000)
            val dummyResult = Result.success("This is a dummy response from the AI.")

            dummyResult.onSuccess { resultText ->
                _uiState.update { it.copy(isLoading = false, analysisResult = resultText) }
            }.onFailure { exception ->
                _uiState.update { it.copy(isLoading = false, error = exception.message) }
            }
        }
    }
}