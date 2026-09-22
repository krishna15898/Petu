package com.example.petu.feature.nutrition.ui.capture

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.petu.core.ai.provider.LlmPart
import com.example.petu.core.ai.provider.ProviderId
import com.example.petu.core.ai.task.LlmService
import com.example.petu.core.common.AppResult
import com.example.petu.core.common.toUserMessage
import com.example.petu.feature.nutrition.data.model.LoggedMeal
import com.example.petu.feature.nutrition.data.model.MealAnalysisStatus
import com.example.petu.feature.nutrition.domain.ai.NutritionAnalysisScheduler
import com.example.petu.feature.nutrition.domain.ai.NutritionPrompts
import com.example.petu.feature.nutrition.domain.ai.NutritionResultNormalizer
import com.example.petu.feature.nutrition.domain.ai.NutritionTasks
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

sealed interface TextInputEffect {
    data class AnalysisReady(val jsonResult: String) : TextInputEffect
    data class Queued(val mealId: Long) : TextInputEffect
}

@HiltViewModel
class TextInputViewModel @Inject constructor(
    private val llmService: LlmService,
    private val mealLogger: MealLogger,
    private val analysisScheduler: NutritionAnalysisScheduler,
) : ViewModel() {

    private val _uiState = MutableStateFlow(TextInputUiState())
    val uiState = _uiState.asStateFlow()

    private val _navigationEvent = Channel<TextInputEffect>()
    val navigationEvent = _navigationEvent.receiveAsFlow()

    fun performTextAnalysis(description: String) {
        val cleaned = description.trim()
        if (cleaned.isBlank() || _uiState.value.isLoading) return

        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = null) }

            val model = runCatching { llmService.resolveModel(NutritionTasks.analyzeText) }
                .getOrElse { error ->
                    _uiState.update { it.copy(isLoading = false, error = error.message ?: "Couldn't select an AI model.") }
                    return@launch
                }

            if (model.provider == ProviderId.LOCAL) {
                val mealId = mealLogger.logMeal(
                    LoggedMeal(
                        foodName = cleaned.take(PENDING_TITLE_CHARS),
                        imageFileName = null,
                        timestamp = System.currentTimeMillis(),
                        nutrients = emptyList(),
                        analysisStatus = MealAnalysisStatus.PENDING,
                        analysisInputText = cleaned,
                        analysisModelId = model.id,
                    ),
                )
                analysisScheduler.enqueue(mealId)
                _uiState.update { it.copy(isLoading = false) }
                _navigationEvent.send(TextInputEffect.Queued(mealId))
                return@launch
            }

            when (
                val result = llmService.executeWithModel(
                    task = NutritionTasks.analyzeText,
                    modelId = model.id,
                    system = NutritionPrompts.analyzeTextSystem(),
                    parts = listOf(LlmPart.Text(cleaned)),
                )
            ) {
                is AppResult.Success -> {
                    val normalized = NutritionResultNormalizer.normalize(result.value)
                    _uiState.update { it.copy(isLoading = false) }
                    _navigationEvent.send(TextInputEffect.AnalysisReady(Json.encodeToString(normalized)))
                }
                is AppResult.Failure -> {
                    _uiState.update { it.copy(isLoading = false, error = result.error.toUserMessage()) }
                }
            }
        }
    }

    companion object {
        private const val PENDING_TITLE_CHARS = 120
    }
}
