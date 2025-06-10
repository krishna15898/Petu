package com.example.nutritrack.ui.analysis

import AnalysisUiState
import android.graphics.Bitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject
import com.example.nutritrack.data.local.model.LoggedMeal
import com.example.nutritrack.data.remote.dto.ParsedNutritionResponse
import com.example.nutritrack.domain.factory.AnalyzerFactory
import com.example.nutritrack.domain.repository.MealLogger
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.receiveAsFlow
import com.example.nutritrack.domain.repository.ImagePersistor
import com.example.nutritrack.domain.repository.UserPreferencesRepository

@HiltViewModel
class AnalysisViewModel @Inject constructor(
    private val analyzerFactory: AnalyzerFactory,
    private val userPreferencesRepository: UserPreferencesRepository,
    private val mealLogger: MealLogger,
    private val imagePersistor: ImagePersistor
) : ViewModel() {

    private val _uiState = MutableStateFlow(AnalysisUiState())
    val uiState = _uiState.asStateFlow()

    // Add a Channel for one-time events like navigation
    private val _navigationEvent = Channel<Unit>()
    val navigationEvent = _navigationEvent.receiveAsFlow()

    fun analyzeImage(imageBitmap: Bitmap) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = null) }
            val preferences = userPreferencesRepository.userPreferences.first()
            val selectedModelId = preferences.selectedModelId
            val analyzer = analyzerFactory.create(selectedModelId)

            if (analyzer == null) {
                _uiState.update { it.copy(isLoading = false, error = "Invalid analysis model selected.") }
                return@launch
            }

            // The prompt is crucial! We ask for JSON to make parsing easy later.
            val prompt = """
                Identify the food item in this image. 
                Provide an estimation of its nutritional content.
                Respond ONLY with a JSON object that has two keys: "foodName" (string) and "nutrients" (an array of objects, where each object has "name", "amount", and "unit" keys).
                Example: {"foodName": "Apple", "nutrients": [{"name": "Calories", "amount": 95, "unit": "kcal"}]}
            """.trimIndent()

            val result = analyzer.analyzeNutrition(imageBitmap, prompt)

            result.onSuccess { parsedData ->
                _uiState.update { it.copy(isLoading = false, analysisResult = parsedData) }
            }.onFailure { exception ->
                _uiState.update { it.copy(isLoading = false, error = exception.message) }
            }
        }
    }

    fun saveMeal(response: ParsedNutritionResponse, imageBitmap: Bitmap) {
        viewModelScope.launch {
            val imageFileName = imagePersistor.saveImage(imageBitmap)

            if (imageFileName == null) {
                // Handle image save failure
                _uiState.update { it.copy(error = "Failed to save image.") }
                return@launch
            }

            val loggedMeal = LoggedMeal(
                foodName = response.foodName,
                nutrients = response.nutrients,
                imageFileName = imageFileName,
                timestamp = System.currentTimeMillis()
            )
            mealLogger.logMeal(loggedMeal)

            // Send event to navigate away
            _navigationEvent.send(Unit)
        }
    }

}