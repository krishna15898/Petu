package com.example.petu.feature.finance.ui.settings

import androidx.lifecycle.viewModelScope
import com.example.petu.core.ui.mvi.PetuViewModel
import com.example.petu.feature.finance.domain.ingestion.FinanceConsentState
import com.example.petu.feature.finance.data.model.TxnSource
import com.example.petu.feature.finance.domain.repository.FinanceRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

data class FinanceSourcesUiState(
    val consentGiven: Boolean = false,
)

@HiltViewModel
class FinanceSourcesViewModel @Inject constructor(
    private val repository: FinanceRepository,
    private val consentState: FinanceConsentState,
) : PetuViewModel<FinanceSourcesUiState, Nothing>(FinanceSourcesUiState()) {

    init {
        viewModelScope.launch {
            // App updates should never make the user re-consent. DataStore already
            // survives an in-place APK update; this also repairs older installs where
            // that preference was lost but captured finance data proves consent existed.
            val persisted = consentState.consentGiven.first()
            if (!persisted) {
                val hadAutomaticCapture =
                    repository.getAllRawMessagesSnapshot().isNotEmpty() ||
                        repository.getAllTxnsSnapshot().any { it.source == TxnSource.NOTIFICATION }
                if (hadAutomaticCapture) consentState.setConsentGiven(true)
            }
            consentState.consentGiven.collect { given -> setState { copy(consentGiven = given) } }
        }
    }

    fun onConsentGiven() {
        viewModelScope.launch { consentState.setConsentGiven(true) }
    }

    fun onNotificationAccessStateChanged(enabled: Boolean) {
        if (enabled && !state.value.consentGiven) {
            viewModelScope.launch { consentState.setConsentGiven(true) }
        }
    }

    /** Clears the raw-message audit trail only - never touches actual transactions, manual or captured. */
    fun onClearCapturedMessages() {
        viewModelScope.launch { repository.replaceAllRawMessages(emptyList()) }
    }
}
