package com.mrperfectlyfine.petu.feature.finance.ui.finance

import androidx.lifecycle.viewModelScope
import com.mrperfectlyfine.petu.core.common.LocalDateSource
import com.mrperfectlyfine.petu.feature.finance.data.db.CategoryTotal
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import com.mrperfectlyfine.petu.core.ui.mvi.PetuViewModel
import com.mrperfectlyfine.petu.feature.finance.domain.repository.FinanceRepository
import com.mrperfectlyfine.petu.feature.finance.domain.split.SharingRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.YearMonth
import javax.inject.Inject
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

data class FinanceDashboardSummary(
    val monthSpendMinor: Long = 0,
    val pendingShares: Int = 0,
    val topCategories: List<CategoryTotal> = emptyList(),
)

@HiltViewModel
@OptIn(ExperimentalCoroutinesApi::class)
class FinanceDashboardViewModel @Inject constructor(
    repository: FinanceRepository,
    sharing: SharingRepository,
    localDateSource: LocalDateSource,
) : PetuViewModel<FinanceDashboardSummary, Nothing>(FinanceDashboardSummary()) {
    init {
        val monthTotals = localDateSource.current.map { YearMonth.from(it.date) to it.zone }
            .distinctUntilChanged()
            .flatMapLatest { (month, zone) ->
                val start = month.atDay(1).atStartOfDay(zone).toInstant()
                val end = month.plusMonths(1).atDay(1).atStartOfDay(zone).toInstant().minusMillis(1)
                repository.getCategoryTotalsForRange(start, end)
            }
        viewModelScope.launch {
            combine(monthTotals, repository.getAllTxns(), sharing.outbox) { totals, txns, outbox ->
                FinanceDashboardSummary(
                    monthSpendMinor = totals.sumOf { it.total },
                    topCategories = totals.filter { it.total > 0 }.sortedByDescending { it.total }.take(5),
                    pendingShares = com.mrperfectlyfine.petu.feature.finance.ui.home.pendingSharedExpenses(txns, outbox).size,
                )
            }.collect { setState { it } }
        }
    }
}
