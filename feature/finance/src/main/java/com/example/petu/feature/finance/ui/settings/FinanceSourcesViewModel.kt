package com.example.petu.feature.finance.ui.settings

import androidx.lifecycle.viewModelScope
import com.example.petu.core.ui.mvi.PetuViewModel
import com.example.petu.feature.finance.domain.ingestion.FinanceConsentState
import com.example.petu.feature.finance.data.model.TxnSource
import com.example.petu.feature.finance.domain.repository.FinanceRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.CancellationException
import com.example.petu.core.backup.BackupStateGate
import com.example.petu.core.backup.BackupStateException
import com.example.petu.core.ui.feedback.ActionFeedback
import javax.inject.Inject

data class FinanceSourcesUiState(
    val consentGiven: Boolean = false,
)

@HiltViewModel
class FinanceSourcesViewModel @Inject constructor(
    private val repository: FinanceRepository,
    private val consentState: FinanceConsentState,
    private val backupGate: BackupStateGate,
    private val feedback: ActionFeedback,
) : PetuViewModel<FinanceSourcesUiState, Nothing>(FinanceSourcesUiState()) {

    init {
        val generation = captureGeneration()
        viewModelScope.launch {
            try {
                if (generation != null) backupGate.withStableState(generation) {
                    val persisted = consentState.consentGiven.first()
                    if (!persisted) {
                        val hadAutomaticCapture = repository.getAllRawMessagesSnapshot().isNotEmpty() ||
                            repository.getAllTxnsSnapshot().any { it.source == TxnSource.NOTIFICATION }
                        if (hadAutomaticCapture) consentState.setConsentGiven(true)
                    }
                }
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (error: BackupStateException) { feedback.show(error.message.orEmpty()) }
            consentState.consentGiven.collect { given -> setState { copy(consentGiven = given) } }
        }
    }

    private fun captureGeneration(): Long? = try {
        backupGate.captureCommandGeneration()
    } catch (error: BackupStateException) {
        feedback.show(error.message.orEmpty())
        null
    }

    fun onConsentGiven() {
        val generation = captureGeneration() ?: return
        viewModelScope.launch {
            try { backupGate.withStableState(generation) { consentState.setConsentGiven(true) } }
            catch (cancelled: CancellationException) { throw cancelled }
            catch (error: BackupStateException) { feedback.show(error.message.orEmpty()) }
        }
    }

    fun onNotificationAccessStateChanged(enabled: Boolean) {
        if (enabled && !state.value.consentGiven) onConsentGiven()
    }

    /** Clears only the audit trail; saved transactions are kept. */
    fun onClearCapturedMessages() {
        val generation = captureGeneration() ?: return
        viewModelScope.launch {
            try { backupGate.withStableState(generation) { repository.replaceAllRawMessages(emptyList()) } }
            catch (cancelled: CancellationException) { throw cancelled }
            catch (error: BackupStateException) { feedback.show(error.message.orEmpty()) }
        }
    }
}
