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
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject

data class FinanceHomeUiState(
    val accounts: List<Account> = emptyList(),
    val netWorthMinor: Long = 0,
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
        val now = Instant.now()

        viewModelScope.launch {
            combine(
                repository.getActiveAccounts(),
                repository.getCategoryTotalsForRange(monthStart, now),
                repository.getAllTxns(),
            ) { accounts, categoryTotals, allTxns ->
                FinanceHomeUiState(
                    accounts = accounts,
                    netWorthMinor = accounts.sumOf { it.balanceMinor },
                    monthSpendMinor = categoryTotals.sumOf { it.total },
                    categoryTotals = categoryTotals,
                    recentTxns = allTxns.take(5),
                )
            }.collect { newState -> setState { newState } }
        }
    }

    fun onAccountUpsert(account: Account) {
        viewModelScope.launch { repository.upsertAccount(account) }
    }

    fun onAccountArchive(id: Long) {
        viewModelScope.launch { repository.archiveAccount(id) }
    }
}
