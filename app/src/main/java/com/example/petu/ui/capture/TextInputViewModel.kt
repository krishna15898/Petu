package com.example.petu.ui.capture

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.petu.core.model.Nutrients
import com.example.petu.domain.factory.AnalyzerFactory
import com.example.petu.domain.repository.UserPreferencesRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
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
    // Inject the factory instead of a specific analyzer
    private val analyzerFactory: AnalyzerFactory,
    private val userPreferencesRepository: UserPreferencesRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(TextInputUiState())
    val uiState = _uiState.asStateFlow()

    private val _navigationEvent = Channel<String>()
    val navigationEvent = _navigationEvent.receiveAsFlow()

    fun performTextAnalysis(description: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = null) }

            val selectedModelId = userPreferencesRepository.userPreferences.first().selectedModelId
            val analyzer = analyzerFactory.create(selectedModelId)

            if (analyzer == null) {
                _uiState.update { it.copy(isLoading = false, error = "Invalid analysis model selected.") }
                return@launch
            }

            val nutrientListString = Nutrients.allNutrients.joinToString(", ")
            val prompt = """Analyze the following food description. First, identify every distinct food item and its quantity. Then, calculate and sum the nutritional values for all items to get a single, aggregated total for the entire meal.
                Respond ONLY with a single JSON object. The "nutrients" key MUST be a JSON array of objects.
                - The "foodName" key should be a short, comma-separated summary of the primary items.
                - Each object in the "nutrients" array must have three keys: "name", "amount", and "unit".
                - Provide summed-up totals for all of the following nutrients: $nutrientListString.
                - If you cannot determine a value for a specific nutrient, set its "amount" to 0.
            """.trimIndent()

            // Call the unified interface method
            val result = analyzer.analyzeNutritionFromText(description, prompt, selectedModelId)

            result.onSuccess { parsedData ->
                _uiState.update { it.copy(isLoading = false) }
                val jsonResult = Json.encodeToString(parsedData)
                _navigationEvent.send(jsonResult)

            }.onFailure { exception ->
                _uiState.update { it.copy(isLoading = false, error = exception.message) }
            }
        }
    }
}