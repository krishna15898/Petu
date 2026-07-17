package com.example.petu.feature.period.ui.history

import androidx.lifecycle.viewModelScope
import com.example.petu.core.ui.mvi.PetuViewModel
import com.example.petu.feature.period.data.model.CycleEntry
import com.example.petu.feature.period.domain.repository.PeriodRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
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
}
