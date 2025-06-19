package com.example.petu.ui.capture

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.petu.core.di.TextAnalyzer
import com.example.petu.core.model.Nutrients
import com.example.petu.domain.repository.TextNutritionAnalyzer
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
    @TextAnalyzer private val textAnalyzer: TextNutritionAnalyzer
) : ViewModel() {

    private val _uiState = MutableStateFlow(TextInputUiState())
    val uiState = _uiState.asStateFlow()

    private val _navigationEvent = Channel<String>()
    val navigationEvent = _navigationEvent.receiveAsFlow()

    fun performTextAnalysis(description: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = null) }

            val nutrientListString = Nutrients.allNutrients.joinToString(", ")

            // --- REFINED PROMPT START ---
            // The prompt is updated to be extremely specific about the 'nutrients' field being a JSON array.
            val prompt = """
                Analyze the following food description. First, identify every distinct food item and its quantity. Then, calculate and sum the nutritional values for all items to get a single, aggregated total for the entire meal.

                Respond ONLY with a single JSON object. This is very important.
                - The "foodName" key should be a short, comma-separated summary of the primary items.
                - The "nutrients" key MUST be a JSON array of objects. Each object in the array must have three keys: "name", "amount", and "unit".
                - Provide summed-up totals for all of the following nutrients: $nutrientListString.
                - If you cannot determine a value for a specific nutrient, set its "amount" to 0.

                Example of the required final JSON output:
                {"foodName": "Roti and Paneer Sabji", "nutrients": [{"name": "Calories", "amount": 550, "unit": "kcal"}, {"name": "Protein", "amount": 20, "unit": "g"}]}
            """.trimIndent()
            // --- REFINED PROMPT END ---

            val result = textAnalyzer.analyzeNutritionFromText(description, prompt)

            result.onSuccess { parsedData ->
                _uiState.update { it.copy(isLoading = false) }
                val jsonResult = Json.encodeToString(parsedData)
                _navigationEvent.send(jsonResult)

            }.onFailure { exception ->
                _uiState.update { it.copy(isLoading = false, error = exception.message ?: "An unknown error occurred") }
            }
        }
    }
}