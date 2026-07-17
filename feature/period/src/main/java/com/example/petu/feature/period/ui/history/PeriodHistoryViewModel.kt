package com.example.petu.feature.period.ui.history

import androidx.lifecycle.viewModelScope
import com.example.petu.core.ui.mvi.PetuViewModel
import com.example.petu.feature.period.data.model.CycleEntry
import com.example.petu.feature.period.domain.repository.PeriodRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject

data class PeriodHistoryUiState(val entries: List<CycleEntry> = emptyList())

@HiltViewModel
class PeriodHistoryViewModel @Inject constructor(
    private val repository: PeriodRepository,
) : PetuViewModel<PeriodHistoryUiState, Nothing>(PeriodHistoryUiState()) {

    init {
        viewModelScope.launch {
            repository.getAllCycleEntries().collect { entries -> setState { copy(entries = entries) } }
        }
    }

    fun onDelete(id: Long) {
        viewModelScope.launch { repository.deleteCycleEntry(id) }
    }

    /** Registers a historical cycle, or saves edits to an existing one - both past and
     * ongoing (no end date yet) cycles are valid. */
    fun onSaveCycle(id: Long?, startDate: LocalDate, endDate: LocalDate?) {
        viewModelScope.launch {
            repository.upsertCycleEntry(CycleEntry(id = id ?: 0, startDate = startDate, endDate = endDate))
        }
    }
}
