package com.example.petu.feature.finance.ui.settings

import androidx.lifecycle.viewModelScope
import com.example.petu.core.ai.settings.AiSettings
import com.example.petu.core.ui.mvi.PetuViewModel
import com.example.petu.feature.finance.domain.ingestion.FinanceConsentState
import com.example.petu.feature.finance.domain.repository.FinanceRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import javax.inject.Inject

data class FinanceSourcesUiState(
    val consentGiven: Boolean = false,
    val onlineAiAllowed: Boolean = false,
)

@HiltViewModel
class FinanceSourcesViewModel @Inject constructor(
    private val repository: FinanceRepository,
    private val consentState: FinanceConsentState,
    private val aiSettings: AiSettings,
) : PetuViewModel<FinanceSourcesUiState, Nothing>(FinanceSourcesUiState()) {

    init {
        viewModelScope.launch {
            consentState.consentGiven.collect { given -> setState { copy(consentGiven = given) } }
        }
        viewModelScope.launch {
            aiSettings.financeOnlineLlmAllowed.collect { allowed -> setState { copy(onlineAiAllowed = allowed) } }
        }
    }

    fun onConsentGiven() {
        viewModelScope.launch { consentState.setConsentGiven(true) }
    }

    fun onOnlineAiAllowedChanged(allowed: Boolean) {
        viewModelScope.launch { aiSettings.setFinanceOnlineLlmAllowed(allowed) }
    }

    /** Clears the raw-message audit trail only - never touches actual transactions, manual or captured. */
    fun onClearCapturedMessages() {
        viewModelScope.launch { repository.replaceAllRawMessages(emptyList()) }
    }
}
