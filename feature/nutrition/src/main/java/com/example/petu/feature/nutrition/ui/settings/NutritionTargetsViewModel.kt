package com.example.petu.feature.nutrition.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.petu.feature.nutrition.data.model.NutritionTarget
import com.example.petu.feature.nutrition.domain.repository.NutritionTargetRepository
import com.example.petu.core.backup.AutoBackupScheduler
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class NutritionTargetsViewModel @Inject constructor(
    private val repository: NutritionTargetRepository,
    private val autoBackupScheduler: AutoBackupScheduler
) : ViewModel() {

    private val _saveEvent = Channel<String>(Channel.BUFFERED)
    val saveEvent = _saveEvent.receiveAsFlow()

    val targets: StateFlow<Map<String, String>> = repository.getAllTargets()
        .map { targetsList ->
            targetsList.associate { it.name to it.targetAmount.toString() }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyMap()
        )

    fun saveAllTargets(targetsMap: Map<String, String>) {
        viewModelScope.launch {
            val targetsToSave = targetsMap.mapNotNull { (name, value) ->
                val amount = value.toDoubleOrNull()
                if (amount != null) {
                    NutritionTarget(name = name, targetAmount = amount)
                } else {
                    null
                }
            }
            if (targetsToSave.isNotEmpty()) {
                repository.saveTargets(targetsToSave)
                autoBackupScheduler.requestBackup()
                _saveEvent.send("Nutrition targets saved")
            }
        }
    }
}
