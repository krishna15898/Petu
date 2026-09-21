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

@HiltViewModel
class TextInputViewModel @Inject constructor(
    private val llmService: LlmService,
) : ViewModel() {

    private val _uiState = MutableStateFlow(TextInputUiState())
    val uiState = _uiState.asStateFlow()

    private val _navigationEvent = Channel<String>()
    val navigationEvent = _navigationEvent.receiveAsFlow()

    fun performTextAnalysis(description: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = null) }

            when (
                val result = llmService.execute(
                    task = NutritionTasks.analyzeText,
                    system = NutritionPrompts.analyzeTextSystem(),
                    parts = listOf(LlmPart.Text(description)),
                )
            ) {
                is AppResult.Success -> {
                    val normalized = NutritionResultNormalizer.normalize(result.value)
                    _uiState.update { it.copy(isLoading = false) }
                    _navigationEvent.send(Json.encodeToString(normalized))
                }
                is AppResult.Failure -> {
                    _uiState.update { it.copy(isLoading = false, error = result.error.toUserMessage()) }
                }
            }
        }
    }
}
