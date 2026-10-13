package com.example.petu.feature.nutrition.ui.analysis

import com.example.petu.core.backup.BackupStateGate
import android.graphics.Bitmap
import com.example.petu.core.common.PetuDiagnostics
import androidx.core.net.toUri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.petu.core.ai.provider.LlmPart
import com.example.petu.core.ai.task.LlmService
import com.example.petu.core.common.AppResult
import com.example.petu.core.common.toUserMessage
import com.example.petu.feature.nutrition.util.toJpegBytes
import com.example.petu.feature.nutrition.data.model.LoggedMeal
import com.example.petu.feature.nutrition.data.model.SavedMeal
import com.example.petu.feature.nutrition.data.dto.ParsedNutritionResponse
import com.example.petu.feature.nutrition.domain.ai.NutritionPrompts
import com.example.petu.feature.nutrition.domain.ai.NutritionResultNormalizer
import com.example.petu.feature.nutrition.domain.ai.NutritionTasks
import com.example.petu.feature.nutrition.domain.service.FitbitLogService
import com.example.petu.feature.nutrition.domain.repository.MealLogger
import com.example.petu.feature.nutrition.domain.repository.ImagePersistor
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import com.example.petu.feature.nutrition.ui.launchNutritionAction
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.Calendar
import javax.inject.Inject

@HiltViewModel
class AnalysisViewModel @Inject constructor(
    private val llmService: LlmService,
    private val mealLogger: MealLogger,
    private val imagePersistor: ImagePersistor,
    private val fitbitLogService: FitbitLogService,
    private val backupStateGate: BackupStateGate,
    private val savedStateHandle: SavedStateHandle,
    private val localAnalysisScheduler: com.example.petu.feature.nutrition.domain.async.NutritionLocalAnalysisScheduler,
) : ViewModel() {

    private val _uiState = MutableStateFlow(AnalysisUiState(selectedDate = savedStateHandle[SELECTED_DATE]))
    val uiState = _uiState.asStateFlow()

    private val _navigationEvent = Channel<Unit>()
    val navigationEvent = _navigationEvent.receiveAsFlow()

    private val _navigateBackEvent = Channel<Unit>()
    val navigateBackEvent = _navigateBackEvent.receiveAsFlow()
    private val _navigateToTodayEvent = Channel<Unit>()
    val navigateToTodayEvent = _navigateToTodayEvent.receiveAsFlow()

    private val _feedbackEvent = Channel<String>()
    val feedbackEvent = _feedbackEvent.receiveAsFlow()

    fun setSelectedDate(year: Int, month: Int, day: Int) {
        val calendar = Calendar.getInstance()
        // If a timestamp already exists (i.e., we are editing), preserve its time.
        _uiState.value.timestamp?.let {
            calendar.timeInMillis = it
        }
        calendar.set(year, month, day)
        savedStateHandle[SELECTED_DATE] = calendar.timeInMillis
        _uiState.update { it.copy(selectedDate = calendar.timeInMillis) }
    }

    private fun selectDateDraftScope(scope: String) {
        if (savedStateHandle.get<String>(DATE_DRAFT_SCOPE) != scope) {
            savedStateHandle[DATE_DRAFT_SCOPE] = scope
            savedStateHandle[SELECTED_DATE] = null
            _uiState.update { it.copy(selectedDate = null) }
        }
    }

    fun loadLoggedMealById(mealId: Long) {
        selectDateDraftScope("logged:$mealId")
        viewModelScope.launchNutritionAction(backupStateGate, onRecoveryRequired = { message ->
            _uiState.update { it.copy(isLoading = false, error = message) }
        }) {
            _uiState.update { it.copy(isLoading = true) }
            val meal = mealLogger.getMealById(mealId)

            if (meal == null || meal.analysisStatus != null || meal.nutrients.isEmpty()) {
                _uiState.update { it.copy(isLoading = false, analysisResult = null) }
                _navigateToTodayEvent.send(Unit)
                return@launchNutritionAction
            }

            val imageFile = meal.imageFileName?.let(imagePersistor::getImageFile)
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
        }
    }

    fun loadSavedMealById(savedMealId: Int) {
        selectDateDraftScope("saved:$savedMealId")
        viewModelScope.launchNutritionAction(backupStateGate, onRecoveryRequired = { message ->
            _uiState.update { it.copy(isLoading = false, error = message) }
        }) {
            try {
                _uiState.update { it.copy(isLoading = true) }
                val savedMeal = mealLogger.getSavedMealById(savedMealId)
                    ?: return@launchNutritionAction _uiState.update { it.copy(isLoading = false, error = "Saved meal not found.") }
                val imageFile = savedMeal.imageUrl?.let(imagePersistor::getImageFile)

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
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (e: Exception) {
                _uiState.update { it.copy(isLoading = false, error = "Failed to load saved meal: ${e.message}") }
            }
        }
    }

    // --- analyzeImage and saveMeal functions remain the same ---
    fun analyzeImage(imageBitmap: Bitmap, imageUri: android.net.Uri) {
        viewModelScope.launchNutritionAction(backupStateGate, onRecoveryRequired = { message ->
            _uiState.update { it.copy(isLoading = false, error = message) }
        }) {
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
                    val finalResponse = NutritionResultNormalizer.normalize(result.value)
                    _uiState.update { it.copy(isLoading = false, analysisResult = finalResponse, aiResultRevision = java.util.UUID.randomUUID().toString()) }
                }
                is AppResult.Failure -> {
                    _uiState.update { it.copy(isLoading = false, error = result.error.toUserMessage()) }
                }
            }
        }
    }

    fun editWithAi(prompt: String, currentData: ParsedNutritionResponse) {
        viewModelScope.launchNutritionAction(backupStateGate, onRecoveryRequired = { message ->
            _uiState.update { it.copy(isLoading = false, error = message) }
        }) {
            _uiState.update { it.copy(isLoading = true, error = null) }

            val currentDataJson = Json.encodeToString(currentData)
            val result = llmService.execute(
                task = NutritionTasks.editWithAi,
                system = NutritionPrompts.editWithAiSystem(),
                parts = listOf(LlmPart.Text(NutritionPrompts.editWithAiUser(currentDataJson, prompt))),
            )

            when (result) {
                is AppResult.Success -> {
                    val finalResponse = NutritionResultNormalizer.normalize(result.value)
                    _uiState.update { it.copy(isLoading = false, analysisResult = finalResponse, aiResultRevision = java.util.UUID.randomUUID().toString()) }
                }
                is AppResult.Failure -> {
                    _uiState.update { it.copy(isLoading = false, error = result.error.toUserMessage()) }
                }
            }
        }
    }

    private suspend fun processMealSave(meal: LoggedMeal) {
        val savedMealId = mealLogger.logMeal(meal)
        val savedMeal = meal.copy(id = savedMealId)
        fitbitLogService.logMealToFitbitIfConnected(savedMeal)
        _feedbackEvent.send("Meal saved")
        _navigationEvent.send(Unit)
    }

    private suspend fun processMealUpdate(meal: LoggedMeal) {
        mealLogger.updateMeal(meal)
        fitbitLogService.logMealToFitbitIfConnected(meal)
        _feedbackEvent.send("Meal updated")
        _navigationEvent.send(Unit)
    }

    fun updateMeal(updatedResult: ParsedNutritionResponse) {
        viewModelScope.launchNutritionAction(backupStateGate, onRecoveryRequired = { message ->
            _uiState.update { it.copy(isLoading = false, error = message) }
        }) {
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
                processMealUpdate(mealToUpdate)
            }
        }
    }

    fun saveMeal(response: ParsedNutritionResponse, imageBitmap: Bitmap) {
        viewModelScope.launchNutritionAction(backupStateGate, onRecoveryRequired = { message ->
            _uiState.update { it.copy(isLoading = false, error = message) }
        }) {
            val imageFileName = imagePersistor.saveImage(imageBitmap)
            if (imageFileName == null) {
                _uiState.update { it.copy(error = "Failed to save image.") }
                return@launchNutritionAction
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
        viewModelScope.launchNutritionAction(backupStateGate, onRecoveryRequired = { message ->
            _uiState.update { it.copy(isLoading = false, error = message) }
        }) {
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
        viewModelScope.launchNutritionAction(backupStateGate, onRecoveryRequired = { message ->
            _uiState.update { it.copy(isLoading = false, error = message) }
        }) {
            val mealIdToDelete = _uiState.value.mealId
            if (mealIdToDelete != null) {
                val mealToDelete = mealLogger.getMealById(mealIdToDelete)
                if (mealToDelete != null) {
                    if (fitbitLogService.deleteLogFromFitbitIfConnected(mealToDelete).isFailure) {
                        _uiState.update { it.copy(error = "Couldn't delete this meal from Fitbit. It has been kept on this device. Check your connection or reconnect Fitbit, then try Delete again.") }
                        return@launchNutritionAction
                    }
                }

                backupStateGate.withStableState {
                    val latest = mealLogger.getMealById(mealIdToDelete)
                    mealLogger.deleteMealById(mealIdToDelete)
                    localAnalysisScheduler.cancel(mealIdToDelete, latest?.analysisJobId)
                }
                _feedbackEvent.send("Meal deleted")
                _navigateBackEvent.send(Unit)
            }
        }
    }

    fun saveMealAsPreset(mealName: String, response: ParsedNutritionResponse) {
        viewModelScope.launchNutritionAction(backupStateGate, onRecoveryRequired = { message ->
            _uiState.update { it.copy(isLoading = false, error = message) }
        }) {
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

    private companion object {
        const val SELECTED_DATE = "nutrition_selected_date"
        const val DATE_DRAFT_SCOPE = "nutrition_date_draft_scope"
    }
}
