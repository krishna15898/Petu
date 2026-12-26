package com.mrperfectlyfine.petu.feature.nutrition.ui.capture

import com.mrperfectlyfine.petu.core.backup.BackupStateException
import com.mrperfectlyfine.petu.core.backup.BackupStateGate
import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.mrperfectlyfine.petu.core.ai.task.InvalidModelSelectionException
import com.mrperfectlyfine.petu.core.ai.task.LlmRouter
import com.mrperfectlyfine.petu.core.common.AppError
import com.mrperfectlyfine.petu.core.common.toUserMessage
import com.mrperfectlyfine.petu.core.ai.settings.AiSettings
import com.mrperfectlyfine.petu.core.ai.catalog.ModelCatalog
import com.mrperfectlyfine.petu.core.common.PetuDiagnostics
import com.mrperfectlyfine.petu.feature.nutrition.data.model.LoggedMeal
import com.mrperfectlyfine.petu.feature.nutrition.domain.ai.NutritionTasks
import com.mrperfectlyfine.petu.feature.nutrition.domain.async.NutritionLocalAnalysisScheduler
import com.mrperfectlyfine.petu.feature.nutrition.domain.repository.ImagePersistor
import com.mrperfectlyfine.petu.feature.nutrition.domain.repository.MealLogger
import com.mrperfectlyfine.petu.feature.nutrition.util.decodeMealBitmap
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.map
import com.mrperfectlyfine.petu.feature.nutrition.ui.launchNutritionAction
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class TextInputUiState(
    val isLoading: Boolean = false,
    val error: String? = null,
)

sealed interface TextInputNavigationEvent {
    data class Completed(val resultJson: String) : TextInputNavigationEvent
    data class Queued(val mealId: Long) : TextInputNavigationEvent
}

@HiltViewModel
class TextInputViewModel @Inject constructor(
    private val router: LlmRouter,
    private val aiSettings: AiSettings,
    private val mealLogger: MealLogger,
    private val imagePersistor: ImagePersistor,
    private val analysisScheduler: NutritionLocalAnalysisScheduler,
    @param:ApplicationContext private val context: Context,
    private val backupStateGate: BackupStateGate,
    private val savedStateHandle: SavedStateHandle,
) : ViewModel() {

    private val _uiState = MutableStateFlow(TextInputUiState())
    val uiState = _uiState.asStateFlow()
    val photoAnalysisSupported = aiSettings.modelIdFor(com.mrperfectlyfine.petu.core.ai.settings.AiMiniApp.NUTRITION).map { id ->
        ModelCatalog.find(id)?.supportsVision == true
    }

    private val _navigationEvent = Channel<TextInputNavigationEvent>()
    val navigationEvent = _navigationEvent.receiveAsFlow()

    fun performTextAnalysis(description: String, timestamp: Long = defaultMealTimestamp()) {
        val input = description.trim()
        if (input.isBlank()) return

        viewModelScope.launchNutritionAction(backupStateGate, onRecoveryRequired = { message ->
            _uiState.update { it.copy(isLoading = false, error = message) }
        }) {
            _uiState.update { it.copy(isLoading = true, error = null) }
            try {
                val model = router.resolve(NutritionTasks.analyzeText)
                val jobId = analysisScheduler.newJobId()
                val mealId = mealLogger.logMeal(
                    LoggedMeal(
                        foodName = input.take(120),
                        imageFileName = null,
                        timestamp = timestamp,
                        nutrients = emptyList(),
                        analysisStatus = NutritionLocalAnalysisScheduler.STATUS_PENDING,
                        analysisInputText = input,
                        analysisModelId = model.id,
                        analysisJobId = jobId,
                    ),
                )
                analysisScheduler.enqueue(mealId, jobId)
                _navigationEvent.send(TextInputNavigationEvent.Queued(mealId))
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (blocked: BackupStateException) {
                throw blocked
            } catch (_: InvalidModelSelectionException) {
                _uiState.update { it.copy(error = AppError.Llm.InvalidModelSelection.toUserMessage()) }
            } catch (error: Exception) {
                PetuDiagnostics.failure("nutrition.analysis", "queue_text_failed", error)
                _uiState.update { it.copy(error = "Couldn't start meal analysis. Please try again.") }
            } finally {
                _uiState.update { it.copy(isLoading = false) }
            }
        }
    }

    fun performImageAnalysis(uri: Uri, timestamp: Long = defaultMealTimestamp()) {
        queueImageAnalysis(uri, timestamp)
    }

    internal fun performCapturedPhotoAnalysis(photo: File): Job =
        queueImageAnalysis(Uri.fromFile(photo), defaultMealTimestamp(), capturedPhoto = photo).also { job ->
            // Completion also runs when admission rejects the command or the view closes.
            job.invokeOnCompletion { deleteTemporaryCapture(photo) }
        }

    private fun queueImageAnalysis(uri: Uri, timestamp: Long, capturedPhoto: File? = null): Job =
        viewModelScope.launchNutritionAction(backupStateGate, onRecoveryRequired = { message ->
            _uiState.update { it.copy(isLoading = false, error = message) }
        }) {
            _uiState.update { it.copy(isLoading = true, error = null) }
            try {
                val model = router.resolve(NutritionTasks.analyzeImage)
                if (!model.supportsVision) {
                    _uiState.update {
                        it.copy(error = "Choose a text-and-image model, or describe the meal by text or voice.")
                    }
                    return@launchNutritionAction
                }
                val bitmap = withContext(Dispatchers.IO) {
                    try {
                        decodeMealBitmap(context, uri)
                    } finally {
                        capturedPhoto?.let(::deleteTemporaryCapture)
                    }
                }
                val jobId = analysisScheduler.newJobId()
                val mealId = backupStateGate.withStableState {
                    val imageFileName = imagePersistor.saveImage(bitmap) ?: return@withStableState null
                    try {
                        mealLogger.logMeal(
                            LoggedMeal(
                                foodName = "Analyzing meal",
                                imageFileName = imageFileName,
                                timestamp = timestamp,
                                nutrients = emptyList(),
                                analysisStatus = NutritionLocalAnalysisScheduler.STATUS_PENDING,
                                analysisModelId = model.id,
                                analysisJobId = jobId,
                            ),
                        )
                    } catch (failure: Exception) {
                        // Insertion may have committed before backup scheduling failed.
                        // Keep the photo if ownership cannot be established.
                        withContext(NonCancellable + Dispatchers.IO) {
                            try {
                                if (!mealLogger.hasLoggedPhoto(imageFileName)) {
                                    imagePersistor.getImageFile(imageFileName)?.delete()
                                }
                            } catch (cleanup: Exception) {
                                PetuDiagnostics.failure("nutrition.images", "cleanup_failed", cleanup)
                            }
                        }
                        throw failure
                    }
                }
                if (mealId == null) {
                    _uiState.update { it.copy(error = "Couldn't save this photo. Please try again.") }
                    return@launchNutritionAction
                }
                analysisScheduler.enqueue(mealId, jobId)
                _navigationEvent.send(TextInputNavigationEvent.Queued(mealId))
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (blocked: BackupStateException) {
                throw blocked
            } catch (_: InvalidModelSelectionException) {
                _uiState.update { it.copy(error = AppError.Llm.InvalidModelSelection.toUserMessage()) }
            } catch (error: Exception) {
                PetuDiagnostics.failure("nutrition.analysis", "queue_photo_failed", error)
                _uiState.update { it.copy(error = "Couldn't start photo analysis. Please choose the photo again.") }
            } finally {
                _uiState.update { it.copy(isLoading = false) }
            }
        }

    private fun deleteTemporaryCapture(photo: File) {
        if (!photo.delete() && photo.exists()) {
            PetuDiagnostics.event("nutrition.capture", "staging_cleanup_failed")
        }
    }

    private fun defaultMealTimestamp(): Long = mealCaptureTimestamp(
        selectedDateEpochDay = savedStateHandle["selectedDateEpochDay"],
    )
}
