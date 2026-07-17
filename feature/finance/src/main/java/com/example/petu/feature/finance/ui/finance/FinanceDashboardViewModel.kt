package com.example.petu.feature.finance.ui.finance

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.petu.feature.finance.domain.repository.FinanceRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject

data class FinanceDashboardSummary(
    val netWorthMinor: Long = 0,
    val monthSpendMinor: Long = 0,
    val recentCategoryTotals: List<Long> = emptyList(),
)

@HiltViewModel
class FinanceDashboardViewModel @Inject constructor(
    repository: FinanceRepository,
) : ViewModel() {

    private val _summary = MutableStateFlow(FinanceDashboardSummary())
    val summary = _summary.asStateFlow()

    init {
        val zone = ZoneId.systemDefault()
        val monthStart = LocalDate.now(zone).withDayOfMonth(1).atStartOfDay(zone).toInstant()
        val now = Instant.now()

        viewModelScope.launch {
            combine(
                repository.getActiveAccounts(),
                repository.getCategoryTotalsForRange(monthStart, now),
            ) { accounts, categoryTotals ->
                FinanceDashboardSummary(
                    netWorthMinor = accounts.sumOf { it.balanceMinor },
                    monthSpendMinor = categoryTotals.sumOf { it.total },
                    recentCategoryTotals = categoryTotals.take(5).map { it.total },
                )
            }.collect { _summary.value = it }
        }
    }
}
