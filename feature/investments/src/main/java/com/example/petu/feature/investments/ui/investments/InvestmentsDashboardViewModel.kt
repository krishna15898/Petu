package com.example.petu.feature.investments.ui.investments

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.petu.feature.investments.domain.repository.InvestmentsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import javax.inject.Inject

data class InvestmentsDashboardSummary(val netWorthMinor: Long = 0)

@HiltViewModel
class InvestmentsDashboardViewModel @Inject constructor(
    repository: InvestmentsRepository,
) : ViewModel() {

    private val _summary = MutableStateFlow(InvestmentsDashboardSummary())
    val summary = _summary.asStateFlow()

    init {
        viewModelScope.launch {
            combine(
                repository.getActiveInstruments(),
                repository.getActiveLiabilities(),
            ) { instruments, liabilities ->
                InvestmentsDashboardSummary(
                    netWorthMinor = instruments.sumOf { it.currentValueMinor } - liabilities.sumOf { it.outstandingBalanceMinor },
                )
            }.collect { _summary.value = it }
        }
    }
}
