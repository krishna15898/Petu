package com.example.petu.ui.analysis

import AnalysisUiState
import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import androidx.core.net.toUri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.petu.core.model.NutrientDetail
import com.example.petu.core.model.Nutrients
import com.example.petu.data.local.model.LoggedMeal
import com.example.petu.data.local.model.SavedMeal
import com.example.petu.data.remote.dto.ParsedNutritionResponse
import com.example.petu.domain.factory.AnalyzerFactory
import com.example.petu.domain.service.AutoBackupService
import com.example.petu.domain.service.FitbitLogService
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
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.Calendar
import javax.inject.Inject

@HiltViewModel
class AnalysisViewModel @Inject constructor(
    private val analyzerFactory: AnalyzerFactory,
    private val userPreferencesRepository: UserPreferencesRepository,
    private val mealLogger: MealLogger,
    private val imagePersistor: ImagePersistor,
    private val autoBackupService: AutoBackupService,
    private val fitbitLogService: FitbitLogService,
    @ApplicationContext private val context: Context
) : ViewModel() {

    private val _uiState = MutableStateFlow(AnalysisUiState())
    val uiState = _uiState.asStateFlow()

    private val _navigationEvent = Channel<Unit>()
    val navigationEvent = _navigationEvent.receiveAsFlow()

    private val _navigateBackEvent = Channel<Unit>()
    val navigateBackEvent = _navigateBackEvent.receiveAsFlow()

    fun setSelectedDate(year: Int, month: Int, day: Int) {
        val calendar = Calendar.getInstance()
        // If a timestamp already exists (i.e., we are editing), preserve its time.
        _uiState.value.timestamp?.let {
            calendar.timeInMillis = it
        }
        calendar.set(year, month, day)
        _uiState.update { it.copy(selectedDate = calendar.timeInMillis) }
    }

    fun loadLoggedMealById(mealId: Long) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }
            val meal = mealLogger.getAllMeals().first().find { it.id == mealId }

            if (meal != null) {
                val imageFile = meal.imageFileName?.let { File(context.filesDir, "images/$it") }
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        analysisResult = ParsedNutritionResponse(
                            foodName = meal.foodName,
                            nutrients = meal.nutrients
                        ),
                        isEditingLoggedMeal = true, // This is a logged meal being edited
                        imageUri = imageFile?.toUri(),
                        mealId = meal.id,
                        imageFileName = meal.imageFileName,
                        timestamp = meal.timestamp,
                        fitbitLogId = meal.fitbitLogId,
                    )
                }
            } else {
                _uiState.update { it.copy(isLoading = false, error = "Meal not found.") }
            }
        }
    }

    fun loadSavedMeal(savedMealJson: String) {
        viewModelScope.launch {
            try {
                _uiState.update { it.copy(isLoading = true) }
                val savedMeal = Json.decodeFromString<SavedMeal>(savedMealJson)
                val imageFile = savedMeal.imageUrl?.let { File(context.filesDir, "images/$it") }

                _uiState.update {
                    it.copy(
                        isLoading = false,
                        analysisResult = ParsedNutritionResponse(
                            foodName = savedMeal.name,
                            nutrients = savedMeal.nutrients
                        ),
                        isEditingLoggedMeal = false, // This is a preset, not an existing log
                        imageUri = imageFile?.toUri(),
                        imageFileName = savedMeal.imageUrl
                    )
                }
            } catch (e: Exception) {
                _uiState.update { it.copy(isLoading = false, error = "Failed to load saved meal: ${e.message}") }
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
                Follow these steps carefully to analyze the food image:

                1.  **Identify Items and Quantities:** First, identify every distinct food item in the image. Make sure each food item is recognizable in the image and no food items in the image are missed. 
                    For each item, estimate its quantity, count, or weight (e.g., "2 rotis", "1 bowl of dal (approx. 250g)", "1 glass of milk (approx. 200ml)").

                2.  **Calculate and Sum Nutrients:** Next, calculate the nutritional values for each identified item *based on its estimated quantity*. Then, sum up the values for all items to get a single, aggregated total for the entire meal.

                3.  **Format Response:** Finally, respond ONLY with a single JSON object.
                    - For the "foodName" key, provide a short, comma-separated summary of the primary items (e.g., "Roti, Dal, and Paneer").
                    - For the "nutrients" key, provide the final summed-up totals for the entire meal for the following nutrients: $nutrientListString.
                    - If you cannot determine a value for a specific nutrient, set its "amount" to 0. Ensure every nutrient from the requested list is present in your response.

                Example of the final JSON output:
                {"foodName": "Roti and Dal", "nutrients": [{"name": "Calories", "amount": 450, "unit": "kcal"}, {"name": "Protein", "amount": 15.5, "unit": "g"}]}
            """.trimIndent()

            Log.d("AnalysisViewModel", "requesting")
            val result = analyzer.analyzeNutrition(imageBitmap, prompt, selectedModelId)
            Log.d("AnalysisViewModel", "received response")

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

    fun editWithAi(prompt: String, currentData: ParsedNutritionResponse) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = null) }
            val preferences = userPreferencesRepository.userPreferences.first()
            val selectedModelId = preferences.selectedModelId
            val analyzer = analyzerFactory.create(selectedModelId)

            if (analyzer == null) {
                _uiState.update { it.copy(isLoading = false, error = "Invalid analysis model selected.") }
                return@launch
            }

            val nutrientListString = Nutrients.allNutrients.joinToString(", ")
            val currentDataJson = Json.encodeToString(currentData)

            val fullPrompt = """
                You are an expert nutrition assistant. A user has provided the following nutritional data for a meal:
                $currentDataJson

                The user wants to modify this data based on the following instruction: "$prompt"

                Follow these steps to generate the updated nutritional information:
                1.  **Analyze the Request:** Carefully read the user's instruction to understand the desired change. This could be adjusting a quantity (e.g., "I had two of these," "I didn't eat the rice"), substituting an item (e.g., "it was a crepe, not a pancake"), or adding a missing item.
                2.  **Calculate New Values:** Based on the instruction, recalculate the nutritional values. If the user mentions a multiplier (like "2 and a half"), multiply the relevant nutrients. If an item is removed, subtract its estimated nutritional value. If an item is substituted, replace its nutritional values.
                3.  **Update Food Name:** If necessary, update the "foodName" to reflect the changes (e.g., if "Pancake" becomes "2 Pancakes" or "Crepe").
                4.  **Format Response:** Finally, respond ONLY with a single, updated JSON object in the exact same format as the original.
                    - For the "nutrients" key, provide the final, recalculated totals for the entire meal for the following nutrients: $nutrientListString.
                    - Ensure every nutrient from the requested list is present in your response. If a value isn't applicable or is zero, set its "amount" to 0.

                Example - Original Data: {"foodName": "Pancake", "nutrients": [{"name": "Calories", "amount": 200, "unit": "kcal"}, ...]}
                Example - User Instruction: "I had two and a half of those pancakes"
                Example - Final JSON Output: {"foodName": "2.5 Pancakes", "nutrients": [{"name": "Calories", "amount": 500, "unit": "kcal"}, ...]}
            """.trimIndent()

            val result = analyzer.analyzeNutritionFromText(currentDataJson, fullPrompt, selectedModelId)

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
                _uiState.update { it.copy(isLoading = false, error = "AI Edit Failed: ${exception.message}") }
            }
        }
    }

    // Helper function to handle saving logic
    private fun processMealSave(meal: LoggedMeal) {
        viewModelScope.launch {
            // First, save the meal to the local DB. This returns the meal with its new auto-generated ID.
            val savedMealId = mealLogger.logMeal(meal)
            val savedMeal = meal.copy(id = savedMealId)

            // Now, log this meal (with its ID) to Fitbit
            fitbitLogService.logMealToFitbitIfConnected(savedMeal)
            autoBackupService.triggerAutoBackup()

            // Navigate only after all operations are complete
            _navigationEvent.send(Unit)
        }
    }

    private fun processMealUpdate(meal: LoggedMeal) {
        viewModelScope.launch {
            // First, save the meal to the local DB.
            mealLogger.updateMeal(meal)

            // Now, log this meal to Fitbit
            fitbitLogService.logMealToFitbitIfConnected(meal)
            autoBackupService.triggerAutoBackup()

            // Navigate only after all operations are complete
            _navigationEvent.send(Unit)
        }
    }

    fun updateMeal(updatedResult: ParsedNutritionResponse) {
        viewModelScope.launch {
            val currentState = _uiState.value
            if (currentState.mealId != null && currentState.timestamp != null) {
                val mealToUpdate = LoggedMeal(
                    id = currentState.mealId,
                    foodName = updatedResult.foodName,
                    nutrients = updatedResult.nutrients,
                    imageFileName = currentState.imageFileName,
                    // Use the newly selected date if available, otherwise keep the original timestamp
                    timestamp = currentState.selectedDate ?: currentState.timestamp,
                    fitbitLogId = currentState.fitbitLogId
                )
                // Use the new update process
                processMealUpdate(mealToUpdate)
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
                timestamp = _uiState.value.selectedDate ?: System.currentTimeMillis()
            )
            processMealSave(loggedMeal)
        }
    }

    // NEW OVERLOAD: For text-only entries where bitmap is null
    fun saveMeal(response: ParsedNutritionResponse) {
        viewModelScope.launch {
            val loggedMeal = LoggedMeal(
                foodName = response.foodName,
                nutrients = response.nutrients,
                imageFileName = _uiState.value.imageFileName, // Preserve image if it came from a saved meal
                timestamp = _uiState.value.selectedDate ?: System.currentTimeMillis()
            )
            processMealSave(loggedMeal)
        }
    }

    fun deleteMeal() {
        viewModelScope.launch {
            val mealIdToDelete = _uiState.value.mealId
            if (mealIdToDelete != null) {
                // Find the full meal object to get its fitbitLogId
                val mealToDelete = mealLogger.getAllMeals().first().find { it.id == mealIdToDelete }
                if (mealToDelete != null) {
                    fitbitLogService.deleteLogFromFitbitIfConnected(mealToDelete)
                }

                mealLogger.deleteMealById(mealIdToDelete)
                autoBackupService.triggerAutoBackup()
                _navigateBackEvent.send(Unit)
            }
        }
    }

    fun saveMealAsPreset(mealName: String, response: ParsedNutritionResponse) {
        viewModelScope.launch {
            val savedMeal = SavedMeal(
                name = mealName,
                imageUrl = _uiState.value.imageFileName,
                nutrients = response.nutrients,
                calories = response.nutrients.find { it.name.equals("calories", true) }?.amount ?: 0.0,
                protein = response.nutrients.find { it.name.equals("protein", true) }?.amount ?: 0.0,
                carbs = response.nutrients.find { it.name.equals("carbohydrates", true) }?.amount ?: 0.0,
                fat = response.nutrients.find { it.name.equals("fat", true) }?.amount ?: 0.0
            )
            mealLogger.insertSavedMeal(savedMeal)
        }
    }
}
