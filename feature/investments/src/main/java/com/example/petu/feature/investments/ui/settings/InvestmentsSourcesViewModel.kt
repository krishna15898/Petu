package com.example.petu.feature.investments.ui.settings

import androidx.lifecycle.viewModelScope
import com.example.petu.core.ui.mvi.PetuViewModel
import com.example.petu.feature.investments.domain.ingestion.InvestmentsConsentState
import com.example.petu.feature.investments.domain.repository.InvestmentsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import javax.inject.Inject

data class InvestmentsSourcesUiState(
    val consentGiven: Boolean = false,
)

@HiltViewModel
class InvestmentsSourcesViewModel @Inject constructor(
    private val repository: InvestmentsRepository,
    private val consentState: InvestmentsConsentState,
) : PetuViewModel<InvestmentsSourcesUiState, Nothing>(InvestmentsSourcesUiState()) {

    init {
        viewModelScope.launch {
            consentState.consentGiven.collect { given -> setState { copy(consentGiven = given) } }
        }
    }

    fun onConsentGiven() {
        viewModelScope.launch { consentState.setConsentGiven(true) }
    }

    /** Clears the raw-message audit trail only - never touches actual instruments/liabilities, manual or captured. */
    fun onClearCapturedMessages() {
        viewModelScope.launch { repository.replaceAllCapturedMessages(emptyList()) }
    }
}
