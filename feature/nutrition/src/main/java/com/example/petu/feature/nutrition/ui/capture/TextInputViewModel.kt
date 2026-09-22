package com.example.petu.feature.nutrition.ui.capture

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.petu.core.ai.provider.LlmPart
import com.example.petu.core.ai.provider.ProviderId
import com.example.petu.core.ai.task.LlmRouter
import com.example.petu.core.ai.task.LlmService
import com.example.petu.core.common.AppResult
import com.example.petu.core.common.toUserMessage
import com.example.petu.feature.nutrition.data.model.LoggedMeal
import com.example.petu.feature.nutrition.data.model.MealAnalysisStatus
import com.example.petu.feature.nutrition.domain.ai.NutritionPrompts
import com.example.petu.feature.nutrition.domain.ai.NutritionResultNormalizer
import com.example.petu.feature.nutrition.domain.ai.NutritionTasks
import com.example.petu.feature.nutrition.domain.analysis.NutritionAnalysisScheduler
import com.example.petu.feature.nutrition.domain.repository.MealLogger
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import javax.inject.Inject

data class TextInputUiState(
    val isLoading: Boolean = false,
    val error: String? = null,
)

sealed interface TextAnalysisEffect {
    data class Completed(val resultJson: String) : TextAnalysisEffect
    data object QueuedInBackground : TextAnalysisEffect
}

@HiltViewModel
class TextInputViewModel @Inject constructor(
    private val llmService: LlmService,
    private val llmRouter: LlmRouter,
    private val mealLogger: MealLogger,
    private val analysisScheduler: NutritionAnalysisScheduler,
) : ViewModel() {

    private val _uiState = MutableStateFlow(TextInputUiState())
    val uiState = _uiState.asStateFlow()

    private val _navigationEvent = Channel<TextAnalysisEffect>(Channel.BUFFERED)
    val navigationEvent = _navigationEvent.receiveAsFlow()

    fun performTextAnalysis(description: String) {
        val cleaned = description.trim()
        if (cleaned.isBlank()) return

        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = null) }

            try {
                val model = llmRouter.resolve(NutritionTasks.analyzeText)
                if (model.provider == ProviderId.LOCAL) {
                    val mealId = mealLogger.logMeal(
                        LoggedMeal(
                            foodName = cleaned.take(MAX_PENDING_TITLE_CHARS),
                            imageFileName = null,
                            timestamp = System.currentTimeMillis(),
                            nutrients = emptyList(),
                            analysisStatus = MealAnalysisStatus.PENDING,
                            analysisInputText = cleaned,
                        ),
                    )
                    analysisScheduler.enqueue(mealId)
                    _uiState.update { it.copy(isLoading = false) }
                    _navigationEvent.send(TextAnalysisEffect.QueuedInBackground)
                    return@launch
                }

                when (
                    val result = llmService.execute(
                        task = NutritionTasks.analyzeText,
                        system = NutritionPrompts.analyzeTextSystem(),
                        parts = listOf(LlmPart.Text(cleaned)),
                    )
                ) {
                    is AppResult.Success -> {
                        val normalized = NutritionResultNormalizer.normalize(result.value)
                        _uiState.update { it.copy(isLoading = false) }
                        _navigationEvent.send(
                            TextAnalysisEffect.Completed(Json.encodeToString(normalized)),
                        )
                    }

                    is AppResult.Failure -> {
                        _uiState.update {
                            it.copy(isLoading = false, error = result.error.toUserMessage())
                        }
                    }
                }
            } catch (error: Exception) {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        error = error.message ?: "Couldn't start meal analysis.",
                    )
                }
            }
        }
    }

    private companion object {
        const val MAX_PENDING_TITLE_CHARS = 120
    }
}
