package com.example.petu.feature.nutrition.ui.capture

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.petu.core.ai.provider.LlmPart
import com.example.petu.core.ai.task.LlmService
import com.example.petu.core.common.AppResult
import com.example.petu.core.common.toUserMessage
import com.example.petu.feature.nutrition.domain.ai.NutritionPrompts
import com.example.petu.feature.nutrition.domain.ai.NutritionResultNormalizer
import com.example.petu.feature.nutrition.domain.ai.NutritionTasks
import com.example.petu.feature.nutrition.domain.ai.background.NutritionTextAnalysisScheduler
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
    val error: String? = null
)

sealed interface TextAnalysisEffect {
    data class Completed(val jsonResult: String) : TextAnalysisEffect
    data object Queued : TextAnalysisEffect
}

@HiltViewModel
class TextInputViewModel @Inject constructor(
    private val llmService: LlmService,
    private val backgroundScheduler: NutritionTextAnalysisScheduler,
) : ViewModel() {

    private val _uiState = MutableStateFlow(TextInputUiState())
    val uiState = _uiState.asStateFlow()

    private val _navigationEvent = Channel<TextAnalysisEffect>()
    val navigationEvent = _navigationEvent.receiveAsFlow()

    fun performTextAnalysis(description: String, timestamp: Long = System.currentTimeMillis()) {
        val cleaned = description.trim()
        if (cleaned.isBlank() || _uiState.value.isLoading) return
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = null) }

            val queued = backgroundScheduler.enqueueIfLocal(
                description = cleaned,
                timestamp = timestamp,
            )
            if (queued != null) {
                _uiState.update { it.copy(isLoading = false) }
                _navigationEvent.send(TextAnalysisEffect.Queued)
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
                    _navigationEvent.send(TextAnalysisEffect.Completed(Json.encodeToString(normalized)))
                }
                is AppResult.Failure -> {
                    _uiState.update { it.copy(isLoading = false, error = result.error.toUserMessage()) }
                }
            }
        }
    }
}
