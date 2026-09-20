package com.example.petu.feature.nutrition.ui.analysis

import android.content.Context
import android.graphics.Bitmap
import com.example.petu.core.common.PetuDiagnostics
import androidx.core.net.toUri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.petu.core.ai.provider.LlmPart
import com.example.petu.core.ai.task.LlmService
import com.example.petu.core.common.AppResult
import com.example.petu.core.common.toUserMessage
import com.example.petu.feature.nutrition.domain.model.NutrientDetail
import com.example.petu.feature.nutrition.domain.model.Nutrients
import com.example.petu.feature.nutrition.util.toJpegBytes
import com.example.petu.feature.nutrition.data.model.LoggedMeal
import com.example.petu.feature.nutrition.data.model.SavedMeal
import com.example.petu.feature.nutrition.data.dto.ParsedNutritionResponse
import com.example.petu.feature.nutrition.domain.ai.NutritionPrompts
import com.example.petu.feature.nutrition.domain.ai.NutritionTasks
import com.example.petu.core.backup.AutoBackupScheduler
import com.example.petu.feature.nutrition.domain.service.FitbitLogService
import com.example.petu.feature.nutrition.domain.repository.MealLogger
import com.example.petu.feature.nutrition.domain.repository.ImagePersistor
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
    private val llmService: LlmService,
    private val mealLogger: MealLogger,
    private val imagePersistor: ImagePersistor,
    private val autoBackupScheduler: AutoBackupScheduler,
    private val fitbitLogService: FitbitLogService,
    @param:ApplicationContext private val context: Context
) : ViewModel() {

    private val _uiState = MutableStateFlow(AnalysisUiState())
    val uiState = _uiState.asStateFlow()

    private val _navigationEvent = Channel<Unit>()
    val navigationEvent = _navigationEvent.receiveAsFlow()

    private val _navigateBackEvent = Channel<Unit>()
    val navigateBackEvent = _navigateBackEvent.receiveAsFlow()

    private val _feedbackEvent = Channel<String>()
    val feedbackEvent = _feedbackEvent.receiveAsFlow()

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

    fun loadSavedMealById(savedMealId: Int) {
        viewModelScope.launch {
            try {
                _uiState.update { it.copy(isLoading = true) }
                val savedMeal = mealLogger.getSavedMealById(savedMealId)
                    ?: return@launch _uiState.update { it.copy(isLoading = false, error = "Saved meal not found.") }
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

    private fun standardize(parsedData: ParsedNutritionResponse): ParsedNutritionResponse {
        val receivedNutrients = parsedData.nutrients.associateBy { it.name.lowercase() }
        val standardizedNutrients = Nutrients.allNutrients.map { nutrientName ->
            receivedNutrients[nutrientName.lowercase()]
                ?: NutrientDetail(
                    name = nutrientName,
                    amount = 0.0,
                    unit = Nutrients.defaultUnits[nutrientName] ?: "g"
                )
        }
        return parsedData.copy(nutrients = standardizedNutrients)
    }

    // --- analyzeImage and saveMeal functions remain the same ---
    fun analyzeImage(imageBitmap: Bitmap, imageUri: android.net.Uri) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = null, imageUri = imageUri) }

            PetuDiagnostics.event("nutrition.analysis", "image_request_started")
            val result = llmService.execute(
                task = NutritionTasks.analyzeImage,
                system = NutritionPrompts.analyzeImageSystem(),
                parts = listOf(LlmPart.Image(imageBitmap.toJpegBytes())),
            )
            PetuDiagnostics.event("nutrition.analysis", "image_request_finished")

            when (result) {
                is AppResult.Success -> {
                    val finalResponse = standardize(result.value)
                    _uiState.update { it.copy(isLoading = false, analysisResult = finalResponse) }
                }
                is AppResult.Failure -> {
                    _uiState.update { it.copy(isLoading = false, error = result.error.toUserMessage()) }
                }
            }
        }
    }

    fun editWithAi(prompt: String, currentData: ParsedNutritionResponse) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = null) }

            val currentDataJson = Json.encodeToString(currentData)
            val result = llmService.execute(
                task = NutritionTasks.editWithAi,
                system = NutritionPrompts.editWithAiSystem(),
                parts = listOf(LlmPart.Text(NutritionPrompts.editWithAiUser(currentDataJson, prompt))),
            )

            when (result) {
                is AppResult.Success -> {
                    val finalResponse = standardize(result.value)
                    _uiState.update { it.copy(isLoading = false, analysisResult = finalResponse) }
                }
                is AppResult.Failure -> {
                    _uiState.update { it.copy(isLoading = false, error = result.error.toUserMessage()) }
                }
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
            autoBackupScheduler.requestBackup()

            _feedbackEvent.send("Meal saved")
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
            autoBackupScheduler.requestBackup()

            _feedbackEvent.send("Meal updated")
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
                autoBackupScheduler.requestBackup()
                _feedbackEvent.send("Meal deleted")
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
            _feedbackEvent.send("Favourite meal saved")
        }
    }
}
