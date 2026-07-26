package com.example.petu.feature.finance.ui.list

import androidx.lifecycle.viewModelScope
import com.example.petu.core.ui.mvi.PetuViewModel
import com.example.petu.feature.finance.data.model.Account
import com.example.petu.feature.finance.data.model.Category
import com.example.petu.feature.finance.data.model.Txn
import com.example.petu.feature.finance.domain.repository.FinanceRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import javax.inject.Inject

data class FinanceTransactionsUiState(
    val allTxns: List<Txn> = emptyList(),
    val accounts: List<Account> = emptyList(),
    val searchQuery: String = "",
    val categoryFilter: Category? = null,
) {
    val visibleTxns: List<Txn>
        get() = allTxns
            .filter { categoryFilter == null || it.category == categoryFilter }
            .filter { searchQuery.isBlank() || it.merchant.contains(searchQuery, ignoreCase = true) }
}

@HiltViewModel
class FinanceTransactionsViewModel @Inject constructor(
    private val repository: FinanceRepository,
) : PetuViewModel<FinanceTransactionsUiState, Nothing>(FinanceTransactionsUiState()) {

    init {
        viewModelScope.launch {
            combine(repository.getAllTxns(), repository.getActiveAccounts()) { txns, accounts -> txns to accounts }
                .collect { (txns, accounts) -> setState { copy(allTxns = txns, accounts = accounts) } }
        }
    }

    fun onSearchQueryChanged(query: String) = setState { copy(searchQuery = query) }
    fun onCategoryFilterSelected(category: Category?) = setState { copy(categoryFilter = category) }
}
