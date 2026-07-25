package com.example.petu.feature.finance.ui.home

import androidx.lifecycle.viewModelScope
import com.example.petu.core.ui.mvi.PetuViewModel
import com.example.petu.feature.finance.data.db.CategoryTotal
import com.example.petu.feature.finance.data.model.Account
import com.example.petu.feature.finance.data.model.Txn
import com.example.petu.feature.finance.domain.repository.FinanceRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject

enum class Period { WEEK, MONTH }

data class FinanceHomeUiState(
    val accounts: List<Account> = emptyList(),
    val netWorthMinor: Long = 0,
    val period: Period = Period.MONTH,
    val periodSpendMinor: Long = 0,
    val categoryTotals: List<CategoryTotal> = emptyList(),
    val recentTxns: List<Txn> = emptyList(),
)

@HiltViewModel
class FinanceHomeViewModel @Inject constructor(
    private val repository: FinanceRepository,
) : PetuViewModel<FinanceHomeUiState, Nothing>(FinanceHomeUiState()) {

    private val period = MutableStateFlow(Period.MONTH)

    init {
        viewModelScope.launch {
            val categoryTotalsForPeriod = period.flatMapLatest { p ->
                repository.getCategoryTotalsForRange(p.rangeStart(), Instant.now())
            }
            combine(
                repository.getActiveAccounts(),
                categoryTotalsForPeriod,
                repository.getAllTxns(),
                period,
            ) { accounts, categoryTotals, allTxns, currentPeriod ->
                FinanceHomeUiState(
                    accounts = accounts,
                    netWorthMinor = accounts.sumOf { it.balanceMinor },
                    period = currentPeriod,
                    periodSpendMinor = categoryTotals.sumOf { it.total },
                    categoryTotals = categoryTotals,
                    recentTxns = allTxns.take(5),
                )
            }.collect { newState -> setState { newState } }
        }
    }

    fun onPeriodSelected(newPeriod: Period) {
        period.value = newPeriod
    }

    fun onAccountUpsert(account: Account) {
        viewModelScope.launch { repository.upsertAccount(account) }
    }

    fun onAccountArchive(id: Long) {
        viewModelScope.launch { repository.archiveAccount(id) }
    }

    private fun Period.rangeStart(): Instant {
        val zone = ZoneId.systemDefault()
        return when (this) {
            Period.WEEK -> LocalDate.now(zone).with(DayOfWeek.MONDAY).atStartOfDay(zone).toInstant()
            Period.MONTH -> LocalDate.now(zone).withDayOfMonth(1).atStartOfDay(zone).toInstant()
        }
    }
}
