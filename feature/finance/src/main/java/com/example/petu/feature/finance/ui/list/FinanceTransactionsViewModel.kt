package com.example.petu.feature.finance.ui.list

import androidx.lifecycle.viewModelScope
import com.example.petu.core.ui.feedback.ActionFeedback
import com.example.petu.core.ui.mvi.PetuViewModel
import com.example.petu.feature.finance.data.model.Account
import com.example.petu.feature.finance.data.model.Category
import com.example.petu.feature.finance.data.model.Txn
import com.example.petu.feature.finance.data.model.categoryLabel
import com.example.petu.feature.finance.data.model.label
import com.example.petu.feature.finance.data.model.SavedPerson
import com.example.petu.feature.finance.domain.repository.FinanceRepository
import com.example.petu.feature.finance.domain.split.SharingRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import javax.inject.Inject

data class FinanceTransactionsUiState(
    val allTxns: List<Txn> = emptyList(),
    val accounts: List<Account> = emptyList(),
    val searchQuery: String = "",
    val categoryFilter: String? = null,
    val selectedIds: Set<Long> = emptySet(),
    val people: List<SavedPerson> = emptyList(),
) {
    val visibleTxns: List<Txn>
        get() = allTxns
            .filter { categoryFilter == null || it.categoryLabel.equals(categoryFilter, ignoreCase = true) }
            .filter { searchQuery.isBlank() || it.merchant.contains(searchQuery, ignoreCase = true) }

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
) : PetuViewModel<FinanceTransactionsUiState, Nothing>(FinanceTransactionsUiState()) {

    init {
        viewModelScope.launch {
            combine(repository.getAllTxns(), repository.getActiveAccounts(), sharing.people) { txns, accounts, people ->
                Triple(txns, accounts, people)
            }.collect { (txns, accounts, people) ->
                setState { copy(allTxns = txns, accounts = accounts, people = people) }
            }
        }
    }

    fun onSearchQueryChanged(query: String) = setState { copy(searchQuery = query) }
    fun onCategoryFilterSelected(category: String?) = setState { copy(categoryFilter = category) }

    fun onSelectionStarted(txnId: Long) = setState { copy(selectedIds = selectedIds + txnId) }
    fun onSelectionToggled(txnId: Long) = setState {
        copy(selectedIds = if (txnId in selectedIds) selectedIds - txnId else selectedIds + txnId)
    }
    fun onSelectionCleared() = setState { copy(selectedIds = emptySet()) }

    fun onDeleteSelectedClicked() {
        val ids = state.value.selectedIds
        viewModelScope.launch {
            ids.forEach { repository.deleteTxn(it) }
            feedback.show("${ids.size} transaction${if (ids.size == 1) "" else "s"} deleted")
        }
        setState { copy(selectedIds = emptySet()) }
    }
}
