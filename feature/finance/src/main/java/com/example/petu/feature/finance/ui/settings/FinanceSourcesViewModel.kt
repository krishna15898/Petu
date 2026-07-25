package com.example.petu.feature.finance.ui.settings

import androidx.lifecycle.viewModelScope
import com.example.petu.core.ui.mvi.PetuViewModel
import com.example.petu.feature.finance.domain.ingestion.TransactionSource
import com.example.petu.feature.finance.domain.repository.FinanceRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import javax.inject.Inject

data class FinanceSourcesUiState(
    /** True only in the "petuFull" flavor, where SmsInboxSource is actually bound - see TransactionSourceModule. */
    val smsScanAvailable: Boolean = false,
)

@HiltViewModel
class FinanceSourcesViewModel @Inject constructor(
    private val repository: FinanceRepository,
    transactionSources: Set<@JvmSuppressWildcards TransactionSource>,
) : PetuViewModel<FinanceSourcesUiState, Nothing>(FinanceSourcesUiState(smsScanAvailable = transactionSources.isNotEmpty())) {

    /** Clears the raw-message audit trail only - never touches actual transactions, manual or captured. */
    fun onClearCapturedMessages() {
        viewModelScope.launch { repository.replaceAllRawMessages(emptyList()) }
    }
}
