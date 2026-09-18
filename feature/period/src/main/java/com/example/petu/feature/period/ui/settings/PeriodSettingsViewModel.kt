package com.example.petu.feature.period.ui.settings

import androidx.lifecycle.viewModelScope
import com.example.petu.core.ui.feedback.ActionFeedback
import com.example.petu.core.ui.mvi.PetuViewModel
import com.example.petu.feature.period.domain.model.CycleCalculator
import com.example.petu.feature.period.domain.repository.PeriodRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import javax.inject.Inject

data class PeriodSettingsUiState(
    val cycleLengthText: String = "",
    val periodLengthText: String = "",
    /** The effective value last seen from persistence (override, or the computed default when none is set) - compared against the live text to decide whether Save should be enabled. */
    val cycleLengthSavedText: String = "",
    val periodLengthSavedText: String = "",
    /** The raw computed average (no override applied) - shown as a hint next to each field. */
    val computedCycleLengthDays: Int? = null,
    val computedPeriodLengthDays: Int? = null,
) {
    val canSaveCycleLength: Boolean
        get() = cycleLengthText.toIntOrNull() != null && cycleLengthText != cycleLengthSavedText
    val canSavePeriodLength: Boolean
        get() = periodLengthText.toIntOrNull() != null && periodLengthText != periodLengthSavedText
}

@HiltViewModel
class PeriodSettingsViewModel @Inject constructor(
    private val repository: PeriodRepository,
    private val feedback: ActionFeedback,
) : PetuViewModel<PeriodSettingsUiState, Nothing>(PeriodSettingsUiState()) {

    init {
        viewModelScope.launch {
            combine(
                repository.getAllCycleEntries(),
                repository.averageCycleLengthOverrideDays,
                repository.averagePeriodLengthOverrideDays,
            ) { entries, cycleOverride, periodOverride ->
                val raw = CycleCalculator.computeStats(entries)
                // The field always shows the effective value - an explicit override when
                // one is set, otherwise the computed default - so there's always something
                // sensible to edit rather than a blank field next to a separate hint text.
                val cycleEffective = (cycleOverride ?: raw.averageCycleLengthDays)?.toString().orEmpty()
                val periodEffective = (periodOverride ?: raw.averagePeriodLengthDays)?.toString().orEmpty()
                setState {
                    copy(
                        cycleLengthText = cycleEffective,
                        cycleLengthSavedText = cycleEffective,
                        periodLengthText = periodEffective,
                        periodLengthSavedText = periodEffective,
                        computedCycleLengthDays = raw.averageCycleLengthDays,
                        computedPeriodLengthDays = raw.averagePeriodLengthDays,
                    )
                }
            }.collect {}
        }
    }

    fun onCycleLengthTextChanged(text: String) = setState { copy(cycleLengthText = text) }
    fun onPeriodLengthTextChanged(text: String) = setState { copy(periodLengthText = text) }

    fun onSaveCycleLength() {
        val value = state.value.cycleLengthText.toIntOrNull() ?: return
        viewModelScope.launch {
            repository.setAverageCycleLengthOverrideDays(value)
            feedback.show("Cycle length saved")
        }
    }

    fun onSavePeriodLength() {
        val value = state.value.periodLengthText.toIntOrNull() ?: return
        viewModelScope.launch {
            repository.setAveragePeriodLengthOverrideDays(value)
            feedback.show("Period length saved")
        }
    }
}
