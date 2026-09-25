package com.example.petu.feature.nutrition.ui.capture

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.petu.core.ai.provider.LlmPart
import com.example.petu.core.ai.task.LlmService
import com.example.petu.core.ai.task.LocalAiExecutionPolicy
import com.example.petu.core.common.AppResult
import com.example.petu.core.common.toUserMessage
import com.example.petu.feature.nutrition.data.model.LoggedMeal
import com.example.petu.feature.nutrition.domain.ai.NutritionPrompts
import com.example.petu.feature.nutrition.domain.ai.NutritionResultNormalizer
import com.example.petu.feature.nutrition.domain.ai.NutritionTasks
import com.example.petu.feature.nutrition.domain.async.NutritionLocalAnalysisScheduler
import com.example.petu.feature.nutrition.domain.repository.MealLogger
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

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
    private val llmService: LlmService,
    private val localAiPolicy: LocalAiExecutionPolicy,
    private val mealLogger: MealLogger,
    private val localAnalysisScheduler: NutritionLocalAnalysisScheduler,
) : ViewModel() {

    private val _uiState = MutableStateFlow(TextInputUiState())
    val uiState = _uiState.asStateFlow()

    private val _navigationEvent = Channel<TextInputNavigationEvent>()
    val navigationEvent = _navigationEvent.receiveAsFlow()

    fun performTextAnalysis(description: String, timestamp: Long = System.currentTimeMillis()) {
        val input = description.trim()
        if (input.isBlank()) return

        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = null) }

            try {
                val localModelId = localAiPolicy.readyLocalModelId(NutritionTasks.analyzeText)
                if (localModelId != null) {
                    val jobId = localAnalysisScheduler.newJobId()
                    val mealId = mealLogger.logMeal(
                        LoggedMeal(
                            foodName = input.take(120),
                            imageFileName = null,
                            timestamp = timestamp,
                            nutrients = emptyList(),
                            analysisStatus = NutritionLocalAnalysisScheduler.STATUS_PENDING,
                            analysisInputText = input,
                            analysisModelId = localModelId,
                            analysisJobId = jobId,
                        ),
                    )
                    localAnalysisScheduler.enqueue(mealId, jobId)
                    _uiState.update { it.copy(isLoading = false) }
                    _navigationEvent.send(TextInputNavigationEvent.Queued(mealId))
                    return@launch
                }

                when (
                    val result = llmService.execute(
                        task = NutritionTasks.analyzeText,
                        system = NutritionPrompts.analyzeTextSystem(),
                        parts = listOf(LlmPart.Text(input)),
                    )
                ) {
                    is AppResult.Success -> {
                        val normalized = NutritionResultNormalizer.normalize(result.value)
                        _uiState.update { it.copy(isLoading = false) }
                        _navigationEvent.send(
                            TextInputNavigationEvent.Completed(Json.encodeToString(normalized)),
                        )
                    }
                    is AppResult.Failure -> {
                        _uiState.update {
                            it.copy(isLoading = false, error = result.error.toUserMessage())
                        }
                    }
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        error = e.message ?: "Couldn't start meal analysis. Please try again.",
                    )
                }
            }
        }
    }
}
