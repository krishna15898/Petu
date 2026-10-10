package com.example.petu.feature.nutrition.ui.capture

import com.example.petu.core.backup.BackupStateGate
import android.content.Context
import android.graphics.ImageDecoder
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.example.petu.core.ai.task.LlmRouter
import com.example.petu.core.ai.settings.AiSettings
import com.example.petu.core.ai.catalog.ModelCatalog
import com.example.petu.feature.nutrition.data.model.LoggedMeal
import com.example.petu.feature.nutrition.domain.ai.NutritionTasks
import com.example.petu.feature.nutrition.domain.async.NutritionLocalAnalysisScheduler
import com.example.petu.feature.nutrition.domain.repository.ImagePersistor
import com.example.petu.feature.nutrition.domain.repository.MealLogger
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.map
import com.example.petu.feature.nutrition.ui.launchNutritionAction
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
    val photoAnalysisSupported = aiSettings.defaultModelId.map { id ->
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
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(error = e.message ?: "Couldn't start meal analysis. Please try again.")
                }
            } finally {
                _uiState.update { it.copy(isLoading = false) }
            }
        }
    }

    fun performImageAnalysis(uri: Uri, timestamp: Long = defaultMealTimestamp()) {
        viewModelScope.launchNutritionAction(backupStateGate, onRecoveryRequired = { message ->
            _uiState.update { it.copy(isLoading = false, error = message) }
        }) {
            _uiState.update { it.copy(isLoading = true, error = null) }
            try {
                val model = router.resolve(NutritionTasks.analyzeImage)
                require(model.supportsVision) {
                    "The selected model supports text only. Choose a text-and-image model, or describe the meal by text or voice."
                }
                val bitmap = withContext(Dispatchers.IO) {
                    val source = ImageDecoder.createSource(context.contentResolver, uri)
                    ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                        val scale = minOf(1f, 1600f / maxOf(info.size.width, info.size.height).coerceAtLeast(1))
                        decoder.setTargetSize(
                            (info.size.width * scale).toInt().coerceAtLeast(1),
                            (info.size.height * scale).toInt().coerceAtLeast(1),
                        )
                    }
                }
                val imageFileName = imagePersistor.saveImage(bitmap)
                    ?: error("Couldn't save this photo for background analysis.")
                val jobId = analysisScheduler.newJobId()
                val mealId = mealLogger.logMeal(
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
                analysisScheduler.enqueue(mealId, jobId)
                _navigationEvent.send(TextInputNavigationEvent.Queued(mealId))
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(error = e.message ?: "Couldn't start photo analysis. Please try again.")
                }
            } finally {
                _uiState.update { it.copy(isLoading = false) }
            }
        }
    }

    private fun defaultMealTimestamp(): Long = mealCaptureTimestamp(
        selectedDateEpochDay = savedStateHandle["selectedDateEpochDay"],
    )
}
