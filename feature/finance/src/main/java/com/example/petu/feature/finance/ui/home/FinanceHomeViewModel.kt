package com.example.petu.feature.finance.ui.home

import androidx.lifecycle.viewModelScope
import com.example.petu.core.ui.mvi.PetuViewModel
import com.example.petu.feature.finance.data.db.CategoryTotal
import com.example.petu.feature.finance.data.model.Account
import com.example.petu.feature.finance.data.model.Txn
import com.example.petu.feature.finance.domain.repository.FinanceRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject

data class FinanceHomeUiState(
    val accounts: List<Account> = emptyList(),
    val monthSpendMinor: Long = 0,
    val categoryTotals: List<CategoryTotal> = emptyList(),
    val recentTxns: List<Txn> = emptyList(),
)

@HiltViewModel
class FinanceHomeViewModel @Inject constructor(
    private val repository: FinanceRepository,
) : PetuViewModel<FinanceHomeUiState, Nothing>(FinanceHomeUiState()) {

    init {
        val zone = ZoneId.systemDefault()
        val monthStart = LocalDate.now(zone).withDayOfMonth(1).atStartOfDay(zone).toInstant()
        // The *end of the current calendar month*, not Instant.now() - a frozen "now"
        // captured once here would exclude any transaction ingested later in the same
        // month than whenever this ViewModel happened to be created, since the Flow's
        // upper bound never advances even though real time (and new transactions) do.
        val monthEnd = LocalDate.now(zone).withDayOfMonth(1).plusMonths(1).atStartOfDay(zone).toInstant().minusMillis(1)

        viewModelScope.launch {
            combine(
                repository.getActiveAccounts(),
                repository.getCategoryTotalsForRange(monthStart, monthEnd),
                repository.getAllTxns(),
            ) { accounts, categoryTotals, allTxns ->
                FinanceHomeUiState(
                    accounts = accounts,
                    monthSpendMinor = categoryTotals.sumOf { it.total },
                    categoryTotals = categoryTotals,
                    recentTxns = allTxns.take(5),
                )
            }.collect { newState -> setState { newState } }
        }
    }
}
