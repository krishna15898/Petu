package com.mrperfectlyfine.petu.feature.finance.ui.finance

import androidx.lifecycle.viewModelScope
import com.mrperfectlyfine.petu.core.ui.mvi.PetuViewModel
import com.mrperfectlyfine.petu.feature.finance.domain.repository.FinanceRepository
import com.mrperfectlyfine.petu.feature.finance.domain.split.SharingRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

data class FinanceDashboardSummary(
    val monthSpendMinor: Long = 0,
    val pendingShares: Int = 0,
)

@HiltViewModel
class FinanceDashboardViewModel @Inject constructor(
    repository: FinanceRepository,
    sharing: SharingRepository,
) : PetuViewModel<FinanceDashboardSummary, Nothing>(FinanceDashboardSummary()) {
    init {
        val zone = ZoneId.systemDefault()
        val monthStart = LocalDate.now(zone).withDayOfMonth(1).atStartOfDay(zone).toInstant()
        val monthEnd = LocalDate.now(zone).withDayOfMonth(1).plusMonths(1).atStartOfDay(zone).toInstant().minusMillis(1)
        viewModelScope.launch {
            combine(repository.getCategoryTotalsForRange(monthStart, monthEnd), repository.getAllTxns(), sharing.outbox) { totals, txns, outbox ->
                FinanceDashboardSummary(
                    monthSpendMinor = totals.sumOf { it.total },
                    pendingShares = com.mrperfectlyfine.petu.feature.finance.ui.home.pendingSharedExpenses(txns, outbox).size,
                )
            }.collect { setState { it } }
        }
    }
}
