package com.example.petu.feature.nutrition.ui.analysis

import com.example.petu.core.backup.BackupStateGate
import com.example.petu.core.common.PetuDiagnostics
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.petu.core.ai.provider.LlmPart
import com.example.petu.core.ai.task.LlmService
import com.example.petu.core.common.AppResult
import com.example.petu.core.common.toUserMessage
import com.example.petu.feature.nutrition.data.model.NutritionTarget
import com.example.petu.feature.nutrition.domain.ai.NutritionPrompts
import com.example.petu.feature.nutrition.domain.ai.NutritionTasks
import com.example.petu.feature.nutrition.domain.model.Nutrients
import com.example.petu.feature.nutrition.domain.repository.NutritionTargetRepository
import com.example.petu.feature.nutrition.domain.repository.UserPreferencesRepository
import com.example.petu.feature.nutrition.ui.launchNutritionAction
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import javax.inject.Inject

data class TargetSettingUiState(
    val weight: String = "",
    val height: String = "",
    val age: String = "",
    val gender: String = "Male",
    val activityLevel: String = "Sedentary",
    val goal: String = "Maintain weight",
    val profileLoaded: Boolean = false,
    val isProfileLoading: Boolean = false,
    val isLoading: Boolean = false,
    val error: String? = null
)

data class GeneratedTargetGoals(val message: String, val targetsJson: String)

@HiltViewModel
class TargetSettingViewModel @Inject constructor(
    private val llmService: LlmService,
    private val targetRepository: NutritionTargetRepository,
    private val userPreferencesRepository: UserPreferencesRepository,
    private val backupStateGate: BackupStateGate,
) : ViewModel() {

    private val _uiState = MutableStateFlow(TargetSettingUiState())
    val uiState = _uiState.asStateFlow()

    private val _navigationEvent = Channel<GeneratedTargetGoals>(Channel.BUFFERED)
    val navigationEvent = _navigationEvent.receiveAsFlow()

    init {
        loadProfile()
    }

    fun retryProfileLoad() = loadProfile()

    private fun loadProfile() {
        if (_uiState.value.profileLoaded || _uiState.value.isProfileLoading) return
        _uiState.update { it.copy(isProfileLoading = true, error = null) }
        viewModelScope.launch {
            try {
                val prefs = userPreferencesRepository.userPreferences.first()
                _uiState.update {
                    it.copy(
                        weight = prefs.weight,
                        height = prefs.height,
                        age = prefs.age,
                        gender = prefs.gender,
                        activityLevel = prefs.activityLevel,
                        goal = prefs.goal,
                        profileLoaded = true,
                        isProfileLoading = false,
                        error = null,
                    )
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                _uiState.update { it.copy(profileLoaded = false, isProfileLoading = false,
                    error = "Couldn't load your saved profile. Your saved values were kept. Choose Retry.") }
            }
        }
    }

    private fun saveUserInfo() {
        viewModelScope.launchNutritionAction(backupStateGate, onRecoveryRequired = { message ->
            _uiState.update { it.copy(isLoading = false, error = message) }
        }) {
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

    private fun changeProfile(update: (TargetSettingUiState) -> TargetSettingUiState) {
        if (!_uiState.value.profileLoaded) return
        _uiState.update(update)
        saveUserInfo()
    }

    fun onWeightChange(value: String) = changeProfile { it.copy(weight = value) }

    fun onHeightChange(value: String) = changeProfile { it.copy(height = value) }

    fun onAgeChange(value: String) = changeProfile { it.copy(age = value) }

    fun onGenderChange(value: String) = changeProfile { it.copy(gender = value) }

    fun onActivityLevelChange(value: String) = changeProfile { it.copy(activityLevel = value) }

    fun onGoalChange(value: String) = changeProfile { it.copy(goal = value) }

    fun calculateTargets() {
        if (!_uiState.value.profileLoaded) return
        val validationError = _uiState.value.validationError()
        if (validationError != null) {
            _uiState.update { it.copy(error = validationError) }
            return
        }
        viewModelScope.launchNutritionAction(backupStateGate, onRecoveryRequired = { message ->
            _uiState.update { it.copy(isLoading = false, error = message) }
        }) {
            _uiState.update { it.copy(isLoading = true, error = null) }
            val state = _uiState.value

            val prompt = NutritionPrompts.computeTargetsUser(
                weight = state.weight,
                height = state.height,
                age = state.age,
                gender = state.gender,
                activityLevel = state.activityLevel,
                goal = state.goal,
            )
            val result = llmService.execute(
                task = NutritionTasks.computeTargets,
                system = NutritionPrompts.computeTargetsSystem(),
                parts = listOf(LlmPart.Text(prompt)),
            )

            when (result) {
                is AppResult.Success -> {
                    val targetsResponse = result.value
                    val targets = targetsResponse.targets
                    if (targets.isEmpty() || targets.map { it.name }.distinct().size != targets.size ||
                        targets.any { it.name !in Nutrients.defaultUnits || !it.amount.isFinite() || it.amount < 0 }
                    ) {
                        _uiState.update {
                            it.copy(
                                isLoading = false,
                                error = "AI returned invalid nutrition targets. Your current targets were kept. Try again or edit them manually.",
                            )
                        }
                        return@launchNutritionAction
                    }
                    PetuDiagnostics.event("nutrition.targets", "generated")
                    val nutritionTargets = targetsResponse.targets.map {
                        NutritionTarget(name = it.name, targetAmount = it.amount)
                    }
                    targetRepository.saveTargets(nutritionTargets)
                    _uiState.update { it.copy(isLoading = false) }
                    _navigationEvent.send(GeneratedTargetGoals(
                        "Returned nutrition goals updated; other goals kept",
                        Json.encodeToString(nutritionTargets.associate { it.name to formatNutrientAmount(it.targetAmount) }),
                    ))
                }
                is AppResult.Failure -> {
                    _uiState.update { it.copy(isLoading = false, error = result.error.toUserMessage()) }
                }
            }
        }
    }
}

internal fun TargetSettingUiState.validationError(): String? {
    val weightValue = weight.trim().toDoubleOrNull()
    if (weightValue == null || !weightValue.isFinite() || weightValue <= 0) {
        return "Enter a weight in kilograms greater than zero."
    }
    val heightValue = height.trim().toDoubleOrNull()
    if (heightValue == null || !heightValue.isFinite() || heightValue <= 0) {
        return "Enter a height in centimetres greater than zero."
    }
    val ageValue = age.trim().toIntOrNull()
    if (ageValue == null || ageValue <= 0) {
        return "Enter a whole-number age greater than zero."
    }
    return null
}
