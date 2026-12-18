package com.mrperfectlyfine.petu.feature.finance.ui.list

import com.mrperfectlyfine.petu.feature.finance.domain.categories.SpendCategoryChoices
import com.mrperfectlyfine.petu.feature.finance.domain.categories.SpendCategorySettings
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.mrperfectlyfine.petu.core.ui.feedback.ActionFeedback
import com.mrperfectlyfine.petu.core.ui.mvi.PetuViewModel
import com.mrperfectlyfine.petu.feature.finance.data.model.Account
import com.mrperfectlyfine.petu.feature.finance.data.model.Category
import com.mrperfectlyfine.petu.feature.finance.data.model.Txn
import com.mrperfectlyfine.petu.feature.finance.data.model.categoryLabel
import com.mrperfectlyfine.petu.feature.finance.data.model.label
import com.mrperfectlyfine.petu.core.sharing.data.model.SavedPerson
import com.mrperfectlyfine.petu.feature.finance.domain.repository.FinanceRepository
import com.mrperfectlyfine.petu.feature.finance.domain.split.SharingRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlinx.coroutines.CancellationException
import com.mrperfectlyfine.petu.core.backup.BackupStateGate
import com.mrperfectlyfine.petu.core.backup.BackupStateException
import com.mrperfectlyfine.petu.feature.finance.ui.FINANCE_HISTORY_MONTH_KEY
import com.mrperfectlyfine.petu.feature.finance.ui.FINANCE_HISTORY_SEARCH_KEY
import com.mrperfectlyfine.petu.feature.finance.ui.isInFinanceHistoryMonth
import com.mrperfectlyfine.petu.feature.finance.ui.restoreFinanceHistoryMonth
import java.time.YearMonth
import javax.inject.Inject

sealed interface TransactionAccountFilter {
    data object All : TransactionAccountFilter
    data object Unassigned : TransactionAccountFilter
    data class Assigned(val accountId: Long) : TransactionAccountFilter
}

private const val CATEGORY_FILTER_KEY = "transaction_category_filter"
private const val ACCOUNT_FILTER_KIND_KEY = "transaction_account_filter_kind"
private const val ACCOUNT_FILTER_ID_KEY = "transaction_account_filter_id"

private fun restoreCategoryFilter(savedState: SavedStateHandle): String? {
    // A present null is a cleared filter; the route seed must not reapply it.
    if (savedState.contains(CATEGORY_FILTER_KEY)) return savedState.get<String>(CATEGORY_FILTER_KEY)
    return savedState.get<String>("category")?.let { raw ->
        Category.entries.firstOrNull { it.name == raw }?.label ?: raw
    }.also { savedState[CATEGORY_FILTER_KEY] = it }
}

private fun restoreAccountFilter(savedState: SavedStateHandle): TransactionAccountFilter =
    when (savedState.get<String>(ACCOUNT_FILTER_KIND_KEY)) {
        null, "ALL" -> TransactionAccountFilter.All
        "UNASSIGNED" -> TransactionAccountFilter.Unassigned
        "ASSIGNED" -> TransactionAccountFilter.Assigned(checkNotNull(savedState.get<Long>(ACCOUNT_FILTER_ID_KEY)))
        else -> error("Unknown transaction account filter.")
    }

data class FinanceTransactionsUiState(
    val selectedMonth: YearMonth = YearMonth.now(),
    val allTxns: List<Txn> = emptyList(),
    val searchQuery: String = "",
    val categoryFilter: String? = null,
    val categoryChoices: SpendCategoryChoices = SpendCategoryChoices(),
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
        get() = (categoryChoices.visibleLabels(emptyList()) + allTxns.map { it.categoryLabel })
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
    categories: SpendCategorySettings,
    private val savedState: SavedStateHandle,
) : PetuViewModel<FinanceTransactionsUiState, Nothing>(
    FinanceTransactionsUiState(
        selectedMonth = restoreFinanceHistoryMonth(savedState, savedState.get<String>("month")),
        searchQuery = savedState.get<String>(FINANCE_HISTORY_SEARCH_KEY).orEmpty(),
        categoryFilter = restoreCategoryFilter(savedState),
        accountFilter = restoreAccountFilter(savedState),
    ),
) {

    init {
        viewModelScope.launch {
            categories.preferences.collect { setState { copy(categoryChoices = it) } }
        }
        viewModelScope.launch {
            combine(repository.getAllTxns(), repository.getAllAccounts(), sharing.people) { txns, accounts, people ->
                Triple(txns, accounts, people)
            }.collect { (txns, accounts, people) ->
                setState { copy(allTxns = txns, accounts = accounts, people = people) }
            }
        }
    }

    fun onSearchQueryChanged(query: String) {
        savedState[FINANCE_HISTORY_SEARCH_KEY] = query
        setState { copy(searchQuery = query) }
    }
    fun onCategoryFilterSelected(category: String?) {
        savedState[CATEGORY_FILTER_KEY] = category
        setState { copy(categoryFilter = category) }
    }
    fun onAccountFilterSelected(account: TransactionAccountFilter) {
        val kind = when (account) {
            TransactionAccountFilter.All -> {
                savedState.remove<Long>(ACCOUNT_FILTER_ID_KEY)
                "ALL"
            }
            TransactionAccountFilter.Unassigned -> {
                savedState.remove<Long>(ACCOUNT_FILTER_ID_KEY)
                "UNASSIGNED"
            }
            is TransactionAccountFilter.Assigned -> {
                savedState[ACCOUNT_FILTER_ID_KEY] = account.accountId
                "ASSIGNED"
            }
        }
        savedState[ACCOUNT_FILTER_KIND_KEY] = kind
        setState { copy(accountFilter = account) }
    }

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

    fun onDeleteSelectedClicked() = deleteTransactions(state.value.selectedIds)
    fun onDeleteTransaction(id: Long) = deleteTransactions(setOf(id))

    private fun deleteTransactions(ids: Set<Long>) {
        if (ids.isEmpty()) return
        val generation = try { backupGate.captureCommandGeneration() }
        catch (error: BackupStateException) { feedback.show(error.message.orEmpty()); return }
        viewModelScope.launch {
            try {
                backupGate.withStableState(generation) { ids.forEach { repository.deleteTxn(it) } }
                feedback.show("${ids.size} transaction${if (ids.size == 1) "" else "s"} deleted")
                setState { copy(selectedIds = selectedIds - ids) }
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (error: BackupStateException) { feedback.show(error.message.orEmpty()) }
            catch (_: Exception) { feedback.show("Couldn't finish deleting transactions. Try again.") }
        }
    }
}
