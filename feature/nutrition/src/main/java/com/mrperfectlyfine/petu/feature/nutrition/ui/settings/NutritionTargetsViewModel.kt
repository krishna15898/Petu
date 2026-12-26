package com.mrperfectlyfine.petu.feature.nutrition.ui.settings

import com.mrperfectlyfine.petu.core.ai.task.InvalidModelSelectionException
import com.mrperfectlyfine.petu.core.backup.BackupStateException
import com.mrperfectlyfine.petu.core.backup.BackupStateGate
import com.mrperfectlyfine.petu.core.common.PetuDiagnostics
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mrperfectlyfine.petu.feature.nutrition.data.model.NutritionTarget
import com.mrperfectlyfine.petu.feature.nutrition.domain.repository.NutritionTargetRepository
import com.mrperfectlyfine.petu.feature.nutrition.ui.analysis.formatNutrientAmount
import com.mrperfectlyfine.petu.feature.nutrition.ui.analysis.parseNutrientAmount
import com.mrperfectlyfine.petu.feature.nutrition.ui.launchNutritionAction
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class NutritionTargetsViewModel @Inject constructor(
    private val repository: NutritionTargetRepository,
    private val jobs: com.mrperfectlyfine.petu.feature.nutrition.domain.async.NutritionTargetJobs,
    private val scheduler: com.mrperfectlyfine.petu.feature.nutrition.domain.async.NutritionTargetScheduler,
    private val policy: com.mrperfectlyfine.petu.core.ai.task.LocalAiExecutionPolicy,
    private val backupStateGate: BackupStateGate,
) : ViewModel() {

    val calculation = jobs.state
    fun retryCalculation() {
        viewModelScope.launchNutritionAction(backupStateGate, onRecoveryRequired = { _error.value = it }) {
            try {
                val modelId = policy.readyModelId(com.mrperfectlyfine.petu.feature.nutrition.domain.ai.NutritionTasks.computeTargets)
                if (modelId == null) {
                    _error.value = "Download the selected local model before calculating targets."
                    return@launchNutritionAction
                }
                scheduler.enqueue(jobs.retry(modelId).jobId)
                _error.value = null
            }
            catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
            catch (blocked: BackupStateException) { throw blocked }
            catch (invalid: InvalidModelSelectionException) {
                _error.value = invalid.message
            }
            catch (error: Exception) {
                PetuDiagnostics.failure("nutrition.targets", "retry_failed", error)
                _error.value = "Couldn't restart target calculation. Please try again."
            }
        }
    }

    private val _saveEvent = Channel<String>(Channel.BUFFERED)
    val saveEvent = _saveEvent.receiveAsFlow()
    private val _error = MutableStateFlow<String?>(null)
    val error = _error.asStateFlow()

    private val _targets = MutableStateFlow<Map<String, String>?>(null)
    val targets = _targets.asStateFlow()

    init {
        viewModelScope.launch {
            repository.getAllTargets().collect { targetsList ->
                _targets.value = targetsList.associate { it.name to formatNutrientAmount(it.targetAmount) }
            }
        }
    }

    fun saveAllTargets(targetsMap: Map<String, String>) {
        if (_targets.value == null) {
            _error.value = "Targets are still loading. Please wait a moment."
            return
        }
        if (targetsMap.values.any { it.isNotBlank() && parseNutrientAmount(it) == null }) {
            _error.value = "Enter a valid, non-negative number for each target."
            return
        }
        _error.value = null
        viewModelScope.launchNutritionAction(backupStateGate, onRecoveryRequired = { _error.value = it }) {
            val targetsToSave = targetsMap.mapNotNull { (name, value) ->
                val amount = parseNutrientAmount(value)
                if (amount != null) {
                    NutritionTarget(name = name, targetAmount = amount)
                } else {
                    null
                }
            }
            repository.replaceAll(targetsToSave)
            _saveEvent.send("Nutrition targets saved")
        }
    }
}
