package com.example.petu.ui.analysis

import AnalysisUiState
import android.content.Context
import android.graphics.Bitmap
import androidx.core.net.toUri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.petu.core.model.NutrientDetail
import com.example.petu.core.model.Nutrients
import com.example.petu.data.local.model.LoggedMeal
import com.example.petu.data.remote.dto.ParsedNutritionResponse
import com.example.petu.domain.factory.AnalyzerFactory
import com.example.petu.domain.repository.MealLogger
import com.example.petu.domain.repository.ImagePersistor
import com.example.petu.domain.repository.UserPreferencesRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject

@HiltViewModel
class AnalysisViewModel @Inject constructor(
    private val analyzerFactory: AnalyzerFactory,
    private val userPreferencesRepository: UserPreferencesRepository,
    private val mealLogger: MealLogger,
    private val imagePersistor: ImagePersistor,
    @ApplicationContext private val context: Context
) : ViewModel() {

    private val _uiState = MutableStateFlow(AnalysisUiState())
    val uiState = _uiState.asStateFlow()

    private val _navigationEvent = Channel<Unit>()
    val navigationEvent = _navigationEvent.receiveAsFlow()

    private val _navigateBackEvent = Channel<Unit>()
    val navigateBackEvent = _navigateBackEvent.receiveAsFlow()

    fun loadMealById(mealId: Long) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }
            val meal = mealLogger.getAllMeals().first().find { it.id == mealId }

            if (meal != null) {
                val imageFile = File(context.filesDir, "images/${meal.imageFileName}")
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        analysisResult = ParsedNutritionResponse(
                            foodName = meal.foodName,
                            nutrients = meal.nutrients
                        ),
                        isViewingSavedMeal = true,
                        imageUri = imageFile.toUri(),
                        // Store the original meal's details for updating
                        mealId = meal.id,
                        imageFileName = meal.imageFileName,
                        timestamp = meal.timestamp
                    )
                }
            } else {
                _uiState.update { it.copy(isLoading = false, error = "Meal not found.") }
            }
        }
    }

    // NEW FUNCTION: To update an existing meal in the database.
    fun updateMeal(updatedResult: ParsedNutritionResponse) {
        viewModelScope.launch {
            val currentState = _uiState.value
            // Ensure we have the ID and other details of the meal we're editing
            if (currentState.mealId != null && currentState.imageFileName != null && currentState.timestamp != null) {
                val mealToUpdate = LoggedMeal(
                    id = currentState.mealId, // Use existing ID
                    foodName = updatedResult.foodName,
                    nutrients = updatedResult.nutrients,
                    imageFileName = currentState.imageFileName, // Use existing image
                    timestamp = currentState.timestamp // Use existing timestamp
                )
                // The DAO's onConflict strategy will handle the update
                mealLogger.logMeal(mealToUpdate)
            }
        }
    }

    // --- analyzeImage and saveMeal functions remain the same ---
    fun analyzeImage(imageBitmap: Bitmap, imageUri: android.net.Uri) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = null, imageUri = imageUri) }
            val preferences = userPreferencesRepository.userPreferences.first()
            val selectedModelId = preferences.selectedModelId
            val analyzer = analyzerFactory.create(selectedModelId)

            if (analyzer == null) {
                _uiState.update { it.copy(isLoading = false, error = "Invalid analysis model selected.") }
                return@launch
            }

            val nutrientListString = Nutrients.allNutrients.joinToString(", ")

            val prompt = """
                Identify the food item in this image. 
                Provide an estimation of its nutritional content for the following nutrients: $nutrientListString.
                Respond ONLY with a JSON object that has two keys: "foodName" (string) and "nutrients" (an array of objects, where each object has "name", "amount", and "unit" keys).
                If you cannot determine a value for a specific nutrient, set its "amount" to 0.
                Ensure every nutrient from the requested list is present in your response.
                Example: {"foodName": "Apple", "nutrients": [{"name": "Calories", "amount": 95, "unit": "kcal"}, {"name": "Protein", "amount": 0.5, "unit": "g"}]}
            """.trimIndent()

            val result = analyzer.analyzeNutrition(imageBitmap, prompt)

            result.onSuccess { parsedData ->
                val receivedNutrients = parsedData.nutrients.associateBy { it.name.lowercase() }
                val standardizedNutrients = Nutrients.allNutrients.map { nutrientName ->
                    receivedNutrients[nutrientName.lowercase()]
                        ?: NutrientDetail(
                            name = nutrientName,
                            amount = 0.0,
                            unit = Nutrients.defaultUnits[nutrientName] ?: "g"
                        )
                }
                val finalResponse = parsedData.copy(nutrients = standardizedNutrients)
                _uiState.update { it.copy(isLoading = false, analysisResult = finalResponse) }
            }.onFailure { exception ->
                _uiState.update { it.copy(isLoading = false, error = exception.message) }
            }
        }
    }

    fun saveMeal(response: ParsedNutritionResponse, imageBitmap: Bitmap) {
        viewModelScope.launch {
            val imageFileName = imagePersistor.saveImage(imageBitmap)

            if (imageFileName == null) {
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
            _navigationEvent.send(Unit)
        }
    }

    fun deleteMeal() {
        viewModelScope.launch {
            val mealIdToDelete = _uiState.value.mealId
            if (mealIdToDelete != null) {
                mealLogger.deleteMealById(mealIdToDelete)
                // Send an event to tell the UI to navigate back
                _navigateBackEvent.send(Unit)
            }
        }
    }
}