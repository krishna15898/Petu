package com.mrperfectlyfine.petu.feature.nutrition.ui.analysis

import com.mrperfectlyfine.petu.core.ai.task.InvalidModelSelectionException
import com.mrperfectlyfine.petu.core.backup.BackupStateException
import com.mrperfectlyfine.petu.core.backup.BackupStateGate
import com.mrperfectlyfine.petu.core.common.PetuDiagnostics
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mrperfectlyfine.petu.feature.nutrition.domain.ai.NutritionTasks
import com.mrperfectlyfine.petu.feature.nutrition.domain.repository.UserPreferencesRepository
import com.mrperfectlyfine.petu.feature.nutrition.ui.launchNutritionAction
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

data class GeneratedTargetGoals(val message: String, val targetsJson: String? = null)

@HiltViewModel
class TargetSettingViewModel @Inject constructor(
    private val jobs: com.mrperfectlyfine.petu.feature.nutrition.domain.async.NutritionTargetJobs,
    private val scheduler: com.mrperfectlyfine.petu.feature.nutrition.domain.async.NutritionTargetScheduler,
    private val policy: com.mrperfectlyfine.petu.core.ai.task.LocalAiExecutionPolicy,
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
        if (!_uiState.value.profileLoaded || _uiState.value.isLoading) return
        val profile = _uiState.value
        val invalid = profile.validationError()
        if (invalid != null) { _uiState.update { it.copy(error = invalid) }; return }
        _uiState.update { it.copy(isLoading = true, error = null) }
        viewModelScope.launchNutritionAction(backupStateGate, onRecoveryRequired = { message ->
            _uiState.update { it.copy(isLoading = false, error = message) }
        }) {
            try {
                val modelId = policy.readyModelId(NutritionTasks.computeTargets)
                if (modelId == null) {
                    _uiState.update { it.copy(isLoading = false, error = "Download the selected local model before calculating targets.") }
                    return@launchNutritionAction
                }
                val job = jobs.queue(com.mrperfectlyfine.petu.feature.nutrition.data.model.TargetCalculationProfile(
                    profile.weight, profile.height, profile.age, profile.gender, profile.activityLevel, profile.goal), modelId)
                scheduler.enqueue(job.jobId)
                _uiState.update { it.copy(isLoading = false) }
                _navigationEvent.send(GeneratedTargetGoals("Calculating targets in the background"))
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (blocked: BackupStateException) { throw blocked }
            catch (invalid: InvalidModelSelectionException) {
                _uiState.update { it.copy(isLoading = false, error = invalid.message) }
            }
            catch (error: Exception) {
                PetuDiagnostics.failure("nutrition.targets", "queue_failed", error)
                _uiState.update { it.copy(isLoading = false, error = "Couldn't start target calculation. Please try again.") }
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
