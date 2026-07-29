package com.example.petu.feature.investments.ui.home

import androidx.lifecycle.viewModelScope
import com.example.petu.core.ui.mvi.PetuViewModel
import com.example.petu.feature.investments.data.model.Instrument
import com.example.petu.feature.investments.data.model.Liability
import com.example.petu.feature.investments.domain.repository.InvestmentsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import javax.inject.Inject

data class InvestmentsHomeUiState(
    val instruments: List<Instrument> = emptyList(),
    val liabilities: List<Liability> = emptyList(),
) {
    val totalAssetsMinor: Long get() = instruments.sumOf { it.currentValueMinor }
    val totalLiabilitiesMinor: Long get() = liabilities.sumOf { it.outstandingBalanceMinor }
    val netWorthMinor: Long get() = totalAssetsMinor - totalLiabilitiesMinor
}

@HiltViewModel
class InvestmentsHomeViewModel @Inject constructor(
    private val repository: InvestmentsRepository,
) : PetuViewModel<InvestmentsHomeUiState, Nothing>(InvestmentsHomeUiState()) {

    init {
        viewModelScope.launch {
            combine(
                repository.getActiveInstruments(),
                repository.getActiveLiabilities(),
            ) { instruments, liabilities ->
                InvestmentsHomeUiState(instruments = instruments, liabilities = liabilities)
            }.collect { newState -> setState { newState } }
        }
    }
}
