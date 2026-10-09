package com.example.petu.feature.finance.ui.list

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.example.petu.core.ui.feedback.ActionFeedback
import com.example.petu.core.ui.mvi.PetuViewModel
import com.example.petu.feature.finance.data.model.Account
import com.example.petu.feature.finance.data.model.Category
import com.example.petu.feature.finance.data.model.Txn
import com.example.petu.feature.finance.data.model.categoryLabel
import com.example.petu.feature.finance.data.model.label
import com.example.petu.core.sharing.data.model.SavedPerson
import com.example.petu.feature.finance.domain.repository.FinanceRepository
import com.example.petu.feature.finance.domain.split.SharingRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlinx.coroutines.CancellationException
import com.example.petu.core.backup.BackupStateGate
import com.example.petu.core.backup.BackupStateException
import com.example.petu.feature.finance.ui.FINANCE_HISTORY_MONTH_KEY
import com.example.petu.feature.finance.ui.isInFinanceHistoryMonth
import com.example.petu.feature.finance.ui.restoreFinanceHistoryMonth
import java.time.YearMonth
import javax.inject.Inject

sealed interface TransactionAccountFilter {
    data object All : TransactionAccountFilter
    data object Unassigned : TransactionAccountFilter
    data class Assigned(val accountId: Long) : TransactionAccountFilter
}

data class FinanceTransactionsUiState(
    val selectedMonth: YearMonth = YearMonth.now(),
    val allTxns: List<Txn> = emptyList(),
    val searchQuery: String = "",
    val categoryFilter: String? = null,
    val accountFilter: TransactionAccountFilter = TransactionAccountFilter.All,
    val accounts: List<Account> = emptyList(),
    val selectedIds: Set<Long> = emptySet(),
    val people: List<SavedPerson> = emptyList(),
) {
    val monthTxns: List<Txn>
        get() = allTxns.filter { it.occurredAt.isInFinanceHistoryMonth(selectedMonth) }

    val visibleTxns: List<Txn>
        get() = monthTxns
            .filter { categoryFilter == null || it.categoryLabel.equals(categoryFilter, ignoreCase = true) }
            .filter { txn ->
                when (val filter = accountFilter) {
                    TransactionAccountFilter.All -> true
                    TransactionAccountFilter.Unassigned -> txn.accountId == null
                    is TransactionAccountFilter.Assigned -> txn.accountId == filter.accountId
                }
            }
            .filter {
                searchQuery.isBlank() ||
                    it.merchant.contains(searchQuery, ignoreCase = true) ||
                    it.merchantNormalized.contains(searchQuery, ignoreCase = true)
            }

    val availableCategoryLabels: List<String>
        get() = (Category.entries.map { it.label } + allTxns.map { it.categoryLabel })
            .distinctBy { it.lowercase() }
            .sortedBy { it.lowercase() }

    val isSelectionMode: Boolean get() = selectedIds.isNotEmpty()
}

@HiltViewModel
class FinanceTransactionsViewModel @Inject constructor(
    private val repository: FinanceRepository,
    private val feedback: ActionFeedback,
    private val sharing: SharingRepository,
    private val backupGate: BackupStateGate,
    private val savedState: SavedStateHandle,
) : PetuViewModel<FinanceTransactionsUiState, Nothing>(
    FinanceTransactionsUiState(
        selectedMonth = restoreFinanceHistoryMonth(savedState, savedState.get<String>("month")),
        categoryFilter = savedState.get<String>("category")?.let { raw ->
            Category.entries.firstOrNull { it.name == raw }?.label ?: raw
        },
    ),
) {

    init {
        viewModelScope.launch {
            combine(repository.getAllTxns(), repository.getAllAccounts(), sharing.people) { txns, accounts, people ->
                Triple(txns, accounts, people)
            }.collect { (txns, accounts, people) ->
                setState { copy(allTxns = txns, accounts = accounts, people = people) }
            }
        }
    }

    fun onSearchQueryChanged(query: String) = setState { copy(searchQuery = query) }
    fun onCategoryFilterSelected(category: String?) = setState { copy(categoryFilter = category) }
    fun onAccountFilterSelected(account: TransactionAccountFilter) = setState { copy(accountFilter = account) }

    fun onPreviousMonth() = selectMonth(state.value.selectedMonth.minusMonths(1))
    fun onNextMonth() = selectMonth(state.value.selectedMonth.plusMonths(1))

    private fun selectMonth(month: YearMonth) {
        savedState[FINANCE_HISTORY_MONTH_KEY] = month.toString()
        setState { copy(selectedMonth = month, selectedIds = emptySet()) }
    }

    fun onSelectionStarted(txnId: Long) = setState { copy(selectedIds = selectedIds + txnId) }
    fun onSelectionToggled(txnId: Long) = setState {
        copy(selectedIds = if (txnId in selectedIds) selectedIds - txnId else selectedIds + txnId)
    }
    fun onSelectionCleared() = setState { copy(selectedIds = emptySet()) }

    fun onDeleteSelectedClicked() {
        val ids = state.value.selectedIds
        if (ids.isEmpty()) return
        val generation = try { backupGate.captureCommandGeneration() }
        catch (error: BackupStateException) { feedback.show(error.message.orEmpty()); return }
        viewModelScope.launch {
            try {
                backupGate.withStableState(generation) { ids.forEach { repository.deleteTxn(it) } }
                feedback.show("${ids.size} transaction${if (ids.size == 1) "" else "s"} deleted")
                setState { copy(selectedIds = emptySet()) }
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (error: BackupStateException) { feedback.show(error.message.orEmpty()) }
        }
    }
}
