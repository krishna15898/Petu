package com.example.nutritrack.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.nutritrack.data.local.model.NutritionTarget
import com.example.nutritrack.domain.repository.NutritionTargetRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class NutritionTargetsViewModel @Inject constructor(
    private val repository: NutritionTargetRepository
) : ViewModel() {

    /**
     * A StateFlow that emits the currently saved targets from the database,
     * converted to a Map for easy use in the UI's text fields.
     */
    val targets: StateFlow<Map<String, String>> = repository.getAllTargets()
        .map { targetsList ->
            // Convert the list of target objects to a map of [NutrientName, AmountString]
            targetsList.associate { it.name to it.targetAmount.toString() }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyMap()
        )

    /**
     * Saves all the targets from the UI's local state to the database.
     */
    fun saveAllTargets(targetsMap: Map<String, String>) {
        viewModelScope.launch {
            val targetsToSave = targetsMap.mapNotNull { (name, value) ->
                // Ensure the value is a valid number before creating the entity
                val amount = value.toDoubleOrNull()
                if (amount != null) {
                    NutritionTarget(name = name, targetAmount = amount)
                } else {
                    null // Ignore invalid or empty fields
                }
            }
            if (targetsToSave.isNotEmpty()) {
                repository.saveTargets(targetsToSave)
            }
        }
    }
}