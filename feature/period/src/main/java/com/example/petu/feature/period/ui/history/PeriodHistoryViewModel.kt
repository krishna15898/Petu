package com.example.petu.feature.period.ui.history

import androidx.lifecycle.viewModelScope
import com.example.petu.core.ui.feedback.ActionFeedback
import com.example.petu.core.ui.mvi.PetuViewModel
import com.example.petu.feature.period.data.model.CycleEntry
import com.example.petu.feature.period.domain.model.CycleCalculator
import com.example.petu.feature.period.domain.repository.PeriodRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject

data class PeriodHistoryUiState(
    val entries: List<CycleEntry> = emptyList(),
    val defaultPeriodLengthDays: Int = CycleCalculator.DEFAULT_PERIOD_LENGTH_DAYS,
)

@HiltViewModel
class PeriodHistoryViewModel @Inject constructor(
    private val repository: PeriodRepository,
    private val feedback: ActionFeedback,
) : PetuViewModel<PeriodHistoryUiState, Nothing>(PeriodHistoryUiState()) {

    init {
        viewModelScope.launch {
            combine(repository.getAllCycleEntries(), repository.getCycleStats()) { entries, stats ->
                entries to (stats.averagePeriodLengthDays ?: CycleCalculator.DEFAULT_PERIOD_LENGTH_DAYS)
            }.collect { (entries, defaultPeriodLengthDays) ->
                setState { copy(entries = entries, defaultPeriodLengthDays = defaultPeriodLengthDays) }
            }
        }
    }

    fun onDelete(id: Long) {
        viewModelScope.launch {
            repository.deleteCycleEntry(id)
            feedback.show("Cycle deleted")
        }
    }

    /** Registers a historical cycle, or saves edits to an existing one - both past and
     * ongoing (no end date yet) cycles are valid. */
    fun onSaveCycle(id: Long?, startDate: LocalDate, endDate: LocalDate?) {
        viewModelScope.launch {
            repository.upsertCycleEntry(CycleEntry(id = id ?: 0, startDate = startDate, endDate = endDate))
            feedback.show(if (id == null) "Cycle added" else "Cycle updated")
        }
    }
}
