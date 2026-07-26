package com.example.petu.feature.finance.ui.finance

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.petu.feature.finance.domain.repository.FinanceRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject

data class FinanceDashboardSummary(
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
        // The *end of the current calendar month*, not Instant.now() - a frozen "now"
        // captured once here (at app-startup time, since this card loads on the
        // dashboard) would exclude any transaction ingested later in the same month,
        // since the Flow's upper bound never advances even though real time does. This
        // is exactly why the dashboard card and Spends home could show different
        // "this month's spend" figures - each ViewModel froze "now" at a different
        // moment, and anything ingested in between only showed up in the later one.
        val monthEnd = LocalDate.now(zone).withDayOfMonth(1).plusMonths(1).atStartOfDay(zone).toInstant().minusMillis(1)

        viewModelScope.launch {
            repository.getCategoryTotalsForRange(monthStart, monthEnd).collect { categoryTotals ->
                _summary.value = FinanceDashboardSummary(
                    monthSpendMinor = categoryTotals.sumOf { it.total },
                    recentCategoryTotals = categoryTotals.take(5).map { it.total },
                )
            }
        }
    }
}
