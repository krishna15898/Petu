package com.example.petu.ui.analysis

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.petu.core.model.NutrientDetail
import com.example.petu.core.model.Nutrients
import com.example.petu.data.local.model.NutritionTarget
import com.example.petu.domain.repository.NutritionTargetRepository
import com.example.petu.domain.repository.UserPreferencesRepository
import com.example.petu.domain.factory.AnalyzerFactory
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import javax.inject.Inject

data class TargetSettingUiState(
    val weight: String = "",
    val height: String = "",
    val age: String = "",
    val gender: String = "Male",
    val activityLevel: String = "Sedentary",
    val goal: String = "Maintain weight",
    val isLoading: Boolean = false,
    val error: String? = null
)

@Serializable
data class NutritionTargetsResponse(
    val targets: List<NutrientDetail>
)

@HiltViewModel
class TargetSettingViewModel @Inject constructor(
    private val analyzerFactory: AnalyzerFactory,
    private val targetRepository: NutritionTargetRepository,
    private val userPreferencesRepository: UserPreferencesRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(TargetSettingUiState())
    val uiState = _uiState.asStateFlow()

    private val _navigationEvent = Channel<Unit>()
    val navigationEvent = _navigationEvent.receiveAsFlow()

    init {
        viewModelScope.launch {
            userPreferencesRepository.userPreferences.first().let { prefs ->
                _uiState.update {
                    it.copy(
                        weight = prefs.weight,
                        height = prefs.height,
                        age = prefs.age,
                        gender = prefs.gender,
                        activityLevel = prefs.activityLevel,
                        goal = prefs.goal
                    )
                }
            }
        }
    }

    private fun saveUserInfo() {
        viewModelScope.launch {
            val state = _uiState.value
            userPreferencesRepository.updateTargetSettingInfo(
                weight = state.weight,
                height = state.height,
                age = state.age,
                gender = state.gender,
                activityLevel = state.activityLevel,
                goal = state.goal
            )
        }
    }

    fun onWeightChange(value: String) {
        _uiState.update { it.copy(weight = value) }
        saveUserInfo()
    }

    fun onHeightChange(value: String) {
        _uiState.update { it.copy(height = value) }
        saveUserInfo()
    }

    fun onAgeChange(value: String) {
        _uiState.update { it.copy(age = value) }
        saveUserInfo()
    }

    fun onGenderChange(value: String) {
        _uiState.update { it.copy(gender = value) }
        saveUserInfo()
    }

    fun onActivityLevelChange(value: String) {
        _uiState.update { it.copy(activityLevel = value) }
        saveUserInfo()
    }

    fun onGoalChange(value: String) {
        _uiState.update { it.copy(goal = value) }
        saveUserInfo()
    }

    fun calculateTargets() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = null) }
            val preferences = userPreferencesRepository.userPreferences.first()
            val selectedModelId = preferences.selectedModelId
            val analyzer = analyzerFactory.create(selectedModelId)

            if (analyzer == null) {
                _uiState.update { it.copy(isLoading = false, error = "Invalid analysis model selected.") }
                return@launch
            }

            val state = _uiState.value
            val nutrientListString = Nutrients.allNutrients.joinToString(", ")

            val prompt = """
                You are an expert nutritionist. A user has provided the following personal details:
                - Age: ${state.age} years
                - Gender: ${state.gender}
                - Height: ${state.height} cm
                - Weight: ${state.weight} kg
                - Activity Level: ${state.activityLevel}
                - Goal: ${state.goal}

                Based on this information, calculate the recommended daily nutritional targets for the user.

                Respond ONLY with a single JSON object that can be deserialized into a `ParsedNutritionResponse`.
                The `foodName` field of your JSON response must contain a JSON string that can be deserialized into `NutritionTargetsResponse`.
                The `nutrients` field can be an empty array.
                
                Calculate targets for all of the following nutrients: $nutrientListString.
                Round the amounts to one decimal place.

                Example of the final JSON output for the "foodName" field:
                "{\"targets\":[{\"name\":\"Calories\",\"amount\":2500.0,\"unit\":\"kcal\"},{\"name\":\"Protein\",\"amount\":150.5,\"unit\":\"g\"}]}"
            """
            
            val result = analyzer.analyzeNutritionFromText("", prompt, selectedModelId)

            result.onSuccess { parsedData ->
                try {
                    val jsonString = parsedData.foodName
                    val targetsResponse = Json.decodeFromString<NutritionTargetsResponse>(jsonString)
                    Log.d("TargetSettingViewModel", "Targets: $targetsResponse")
                    val nutritionTargets = targetsResponse.targets.map {
                        NutritionTarget(name = it.name, targetAmount = it.amount)
                    }
                    targetRepository.replaceAll(nutritionTargets)
                    _uiState.update { it.copy(isLoading = false) }
                    _navigationEvent.send(Unit)
                } catch (e: Exception) {
                    _uiState.update { it.copy(isLoading = false, error = "Failed to parse AI response. Raw: ${parsedData.foodName}") }
                }
            }.onFailure { exception ->
                _uiState.update { it.copy(isLoading = false, error = exception.message) }
            }
        }
    }
}