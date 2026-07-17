package com.example.petu.feature.period.ui.settings

import androidx.lifecycle.viewModelScope
import com.example.petu.core.ui.mvi.PetuViewModel
import com.example.petu.feature.period.domain.model.CycleCalculator
import com.example.petu.feature.period.domain.repository.PeriodRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import javax.inject.Inject

data class PeriodSettingsUiState(
    val cycleLengthOverrideText: String = "",
    val periodLengthOverrideText: String = "",
    /** The raw computed average (no override applied) - shown as a hint next to each field. */
    val computedCycleLengthDays: Int? = null,
    val computedPeriodLengthDays: Int? = null,
)

@HiltViewModel
class PeriodSettingsViewModel @Inject constructor(
    private val repository: PeriodRepository,
) : PetuViewModel<PeriodSettingsUiState, Nothing>(PeriodSettingsUiState()) {

    init {
        viewModelScope.launch {
            combine(
                repository.getAllCycleEntries(),
                repository.averageCycleLengthOverrideDays,
                repository.averagePeriodLengthOverrideDays,
            ) { entries, cycleOverride, periodOverride ->
                val raw = CycleCalculator.computeStats(entries)
                setState {
                    copy(
                        cycleLengthOverrideText = cycleOverride?.toString() ?: "",
                        periodLengthOverrideText = periodOverride?.toString() ?: "",
                        computedCycleLengthDays = raw.averageCycleLengthDays,
                        computedPeriodLengthDays = raw.averagePeriodLengthDays,
                    )
                }
            }.collect {}
        }
    }

    fun onCycleLengthOverrideTextChanged(text: String) = setState { copy(cycleLengthOverrideText = text) }
    fun onPeriodLengthOverrideTextChanged(text: String) = setState { copy(periodLengthOverrideText = text) }

    fun onSaveCycleLengthOverride() {
        viewModelScope.launch {
            repository.setAverageCycleLengthOverrideDays(state.value.cycleLengthOverrideText.toIntOrNull())
        }
    }

    fun onSavePeriodLengthOverride() {
        viewModelScope.launch {
            repository.setAveragePeriodLengthOverrideDays(state.value.periodLengthOverrideText.toIntOrNull())
        }
    }

    fun onClearCycleLengthOverride() {
        setState { copy(cycleLengthOverrideText = "") }
        viewModelScope.launch { repository.setAverageCycleLengthOverrideDays(null) }
    }

    fun onClearPeriodLengthOverride() {
        setState { copy(periodLengthOverrideText = "") }
        viewModelScope.launch { repository.setAveragePeriodLengthOverrideDays(null) }
    }
}
