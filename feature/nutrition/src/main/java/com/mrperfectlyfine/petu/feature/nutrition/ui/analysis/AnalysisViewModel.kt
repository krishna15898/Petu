package com.mrperfectlyfine.petu.feature.nutrition.ui.analysis

import com.mrperfectlyfine.petu.core.backup.BackupStateGate
import android.graphics.Bitmap
import android.graphics.Matrix
import android.graphics.ImageDecoder
import com.mrperfectlyfine.petu.core.common.PetuDiagnostics
import androidx.core.net.toUri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mrperfectlyfine.petu.core.ai.provider.LlmPart
import com.mrperfectlyfine.petu.core.ai.task.LlmService
import com.mrperfectlyfine.petu.core.common.AppResult
import com.mrperfectlyfine.petu.core.common.toUserMessage
import com.mrperfectlyfine.petu.feature.nutrition.util.toJpegBytes
import com.mrperfectlyfine.petu.feature.nutrition.data.model.LoggedMeal
import com.mrperfectlyfine.petu.feature.nutrition.data.model.SavedMeal
import com.mrperfectlyfine.petu.feature.nutrition.data.model.inputContext
import com.mrperfectlyfine.petu.feature.nutrition.data.dto.ParsedNutritionResponse
import com.mrperfectlyfine.petu.feature.nutrition.domain.ai.NutritionResultNormalizer
import com.mrperfectlyfine.petu.feature.nutrition.domain.ai.NutritionTasks
import com.mrperfectlyfine.petu.feature.nutrition.domain.service.GoogleHealthLogService
import com.mrperfectlyfine.petu.feature.nutrition.domain.service.prepareMealForGoogleHealthSync
import com.mrperfectlyfine.petu.feature.nutrition.domain.repository.MealLogger
import com.mrperfectlyfine.petu.feature.nutrition.domain.repository.ImagePersistor
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.mrperfectlyfine.petu.feature.nutrition.ui.launchNutritionAction
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.Calendar
import javax.inject.Inject

@HiltViewModel
class AnalysisViewModel @Inject constructor(
    private val llmService: LlmService,
    private val mealLogger: MealLogger,
    private val imagePersistor: ImagePersistor,
    private val fitbitLogService: GoogleHealthLogService,
    private val backupStateGate: BackupStateGate,
    private val savedStateHandle: SavedStateHandle,
    private val mealDeletion: com.mrperfectlyfine.petu.feature.nutrition.domain.service.MealDeletionService,
    private val analysisScheduler: com.mrperfectlyfine.petu.feature.nutrition.domain.async.NutritionLocalAnalysisScheduler,
    private val router: com.mrperfectlyfine.petu.core.ai.task.LlmRouter,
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

    /** Correct a legacy photo without touching nutrients, AI, GoogleHealth or the original image file. */
    fun rotatePhoto() {
        val current = _uiState.value
        val oldName = current.imageFileName ?: return
        val file = imagePersistor.getImageFile(oldName) ?: return
        if (current.isLoading || current.isRotatingPhoto) return
        _uiState.update { it.copy(isRotatingPhoto = true) }
        viewModelScope.launchNutritionAction(backupStateGate, onRecoveryRequired = { message ->
            _uiState.update { it.copy(isRotatingPhoto = false) }
            _feedbackEvent.send(message)
        }) {
            try {
                val rotated = withContext(Dispatchers.IO) {
                    val original = ImageDecoder.decodeBitmap(ImageDecoder.createSource(file)) { decoder, _, _ ->
                        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    }
                    try {
                        Bitmap.createBitmap(original, 0, 0, original.width, original.height,
                            Matrix().apply { postRotate(90f) }, true)
                    } finally { original.recycle() }
                }
                val newName = try { imagePersistor.saveImage(rotated) } finally { rotated.recycle() }
                    ?: error("Couldn't save the rotated photo.")
                val newFile = imagePersistor.getImageFile(newName) ?: error("Couldn't read the rotated photo.")
                if (current.isEditingLoggedMeal) {
                    val mealId = current.mealId ?: error("Meal not found.")
                    if (!mealLogger.replaceMealPhoto(mealId, oldName, newName)) {
                        _feedbackEvent.send("The meal changed. Reopen it before rotating the photo.")
                        return@launchNutritionAction
                    }
                }
                _uiState.update { state ->
                    // A different entry may have loaded while the file was being written.
                    if (state.imageFileName == oldName && state.mealId == current.mealId) {
                        state.copy(imageFileName = newName, imageUri = newFile.toUri())
                    } else state
                }
            } catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
            catch (blocked: com.mrperfectlyfine.petu.core.backup.BackupStateException) { throw blocked }
            catch (error: Exception) {
                PetuDiagnostics.failure("nutrition.images", "rotate_failed", error)
                _feedbackEvent.send("Couldn't rotate this photo. Please try again.")
            } finally { _uiState.update { it.copy(isRotatingPhoto = false) } }
        }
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
                    googleHealthLogName = meal.googleHealthLogName,
                    originalContext = meal.originalContext,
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
                        imageFileName = savedMeal.imageUrl,
                        originalContext = savedMeal.inputContext(),
                    )
                }
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (blocked: com.mrperfectlyfine.petu.core.backup.BackupStateException) {
                throw blocked
            } catch (error: Exception) {
                PetuDiagnostics.failure("nutrition.meals", "load_favourite_failed", error)
                _uiState.update { it.copy(isLoading = false, error = "Couldn't open this favourite meal. Please try again.") }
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

    fun editWithAi(prompt: String, currentData: ParsedNutritionResponse, imageBitmap: Bitmap? = null) {
        if (prompt.isBlank() || _uiState.value.isLoading) return
        viewModelScope.launchNutritionAction(backupStateGate, onRecoveryRequired = { message ->
            _uiState.update { it.copy(isLoading = false, error = message) }
        }) {
            _uiState.update { it.copy(isLoading = true, error = null) }
            try {
                val model = router.resolve(NutritionTasks.editWithAi)
                val snapshot = _uiState.value
                val imageName = snapshot.imageFileName ?: if (snapshot.mealId == null && imageBitmap != null) {
                    imagePersistor.saveImage(imageBitmap) ?: throw java.io.IOException("Couldn't save the meal photo")
                } else null
                var queuedTimestamp: Long? = null
                val queued = backupStateGate.withStableState {
                    val meal = if (snapshot.mealId != null) mealLogger.getMealById(snapshot.mealId)
                        ?: return@withStableState false
                    else LoggedMeal(foodName = currentData.foodName, imageFileName = imageName,
                        timestamp = snapshot.selectedDate ?: System.currentTimeMillis(), nutrients = currentData.nutrients,
                        originalContext = snapshot.originalContext)
                    if (meal.analysisStatus != null) return@withStableState false
                    queuedTimestamp = meal.timestamp
                    val jobId = analysisScheduler.newJobId()
                    val pending = meal.copy(
                        analysisStatus = com.mrperfectlyfine.petu.feature.nutrition.domain.async.NutritionLocalAnalysisScheduler.STATUS_PENDING,
                        analysisEditInstruction = prompt.trim(), analysisInputText = Json.encodeToString(currentData),
                        analysisModelId = model.id, analysisJobId = jobId, analysisError = null,
                    )
                    val id = if (snapshot.mealId == null) mealLogger.logMeal(pending)
                        else meal.id.also { mealLogger.updateMeal(pending) }
                    try { analysisScheduler.enqueue(id, jobId) }
                    catch (_: Exception) {
                        mealLogger.getMealById(id)?.takeIf { it.analysisJobId == jobId }?.let {
                            mealLogger.updateMeal(it.copy(
                                analysisStatus = com.mrperfectlyfine.petu.feature.nutrition.domain.async.NutritionLocalAnalysisScheduler.STATUS_FAILED,
                                analysisError = "Couldn't start this edit. Please try again.",
                            ))
                        }
                    }
                    true
                }
                _uiState.update { it.copy(isLoading = false,
                    timestamp = if (queued) queuedTimestamp else it.timestamp,
                    selectedDate = if (queued) queuedTimestamp else it.selectedDate) }
                if (queued) _navigationEvent.send(Unit)
                else _feedbackEvent.send("This meal is unavailable or already processing.")
            } catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
            catch (blocked: com.mrperfectlyfine.petu.core.backup.BackupStateException) { throw blocked }
            catch (error: com.mrperfectlyfine.petu.core.ai.task.InvalidModelSelectionException) {
                _uiState.update { it.copy(isLoading = false, error = error.message) }
            } catch (_: Exception) {
                _uiState.update { it.copy(isLoading = false, error = "Couldn't queue this edit. Your meal is saved; please try again.") }
            }
        }
    }

    private suspend fun processMealSave(meal: LoggedMeal) {
        val pending = prepareMealForGoogleHealthSync(meal, mealLogger, fitbitLogService)
        val savedMealId = mealLogger.logMeal(pending)
        val savedMeal = pending.copy(id = savedMealId)
        fitbitLogService.logMealToGoogleHealthIfConnected(savedMeal, emitFailureFeedback = false)
        _feedbackEvent.send("Meal saved")
        _navigationEvent.send(Unit)
    }

    private suspend fun processMealUpdate(meal: LoggedMeal) {
        val pending = prepareMealForGoogleHealthSync(meal, mealLogger, fitbitLogService)
        mealLogger.updateMeal(pending)
        fitbitLogService.logMealToGoogleHealthIfConnected(pending, emitFailureFeedback = false)
        _feedbackEvent.send("Meal updated")
        _navigationEvent.send(Unit)
    }

    /** Reserve synchronously: a second tap must not create another local/remote meal. */
    private fun saveMealOnce(action: suspend () -> Unit) {
        if (_uiState.value.isSavingMeal) return
        _uiState.update { it.copy(isSavingMeal = true, error = null) }
        viewModelScope.launchNutritionAction(backupStateGate, onRecoveryRequired = { message ->
            _uiState.update { it.copy(isSavingMeal = false, error = message) }
        }) {
            try {
                action()
            } catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
            catch (blocked: com.mrperfectlyfine.petu.core.backup.BackupStateException) { throw blocked }
            catch (error: Exception) {
                PetuDiagnostics.failure("nutrition.meals", "save_failed", error)
                _uiState.update { it.copy(error = "Couldn't finish saving this meal. Review the daily list before trying again.") }
            } finally {
                _uiState.update { it.copy(isSavingMeal = false) }
            }
        }
    }

    fun updateMeal(updatedResult: ParsedNutritionResponse) {
        saveMealOnce {
            val currentState = _uiState.value
            if (currentState.mealId != null && currentState.timestamp != null) {
                val mealToUpdate = LoggedMeal(
                    id = currentState.mealId,
                    foodName = updatedResult.foodName,
                    nutrients = updatedResult.nutrients,
                    imageFileName = currentState.imageFileName,
                    // Use the newly selected date if available, otherwise keep the original timestamp
                    timestamp = currentState.selectedDate ?: currentState.timestamp,
                    googleHealthLogName = currentState.googleHealthLogName,
                    originalContext = currentState.originalContext,
                )
                processMealUpdate(mealToUpdate)
            }
        }
    }

    fun saveMeal(response: ParsedNutritionResponse, imageBitmap: Bitmap) {
        saveMealOnce {
            val imageFileName = imagePersistor.saveImage(imageBitmap)
            if (imageFileName == null) {
                _uiState.update { it.copy(error = "Failed to save image.") }
                return@saveMealOnce
            }
            val loggedMeal = LoggedMeal(
                foodName = response.foodName,
                nutrients = response.nutrients,
                imageFileName = imageFileName,
                timestamp = _uiState.value.selectedDate ?: System.currentTimeMillis(),
                originalContext = _uiState.value.originalContext,
            )
            processMealSave(loggedMeal)
        }
    }

    // NEW OVERLOAD: For text-only entries where bitmap is null
    fun saveMeal(response: ParsedNutritionResponse) {
        saveMealOnce {
            val loggedMeal = LoggedMeal(
                foodName = response.foodName,
                nutrients = response.nutrients,
                imageFileName = _uiState.value.imageFileName, // Preserve image if it came from a saved meal
                timestamp = _uiState.value.selectedDate ?: System.currentTimeMillis(),
                originalContext = _uiState.value.originalContext,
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
                mealDeletion.delete(mealIdToDelete)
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
                fat = response.nutrients.find { it.name.equals("fat", true) }?.amount ?: 0.0,
                originalDescription = _uiState.value.originalContext?.description,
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
