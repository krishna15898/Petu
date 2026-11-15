package com.mrperfectlyfine.petu.feature.finance.ui.settings

import androidx.lifecycle.viewModelScope
import com.mrperfectlyfine.petu.core.ui.mvi.PetuViewModel
import com.mrperfectlyfine.petu.feature.finance.domain.ingestion.FinanceConsentState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import kotlinx.coroutines.CancellationException
import com.mrperfectlyfine.petu.core.backup.BackupStateGate
import com.mrperfectlyfine.petu.core.backup.BackupStateException
import com.mrperfectlyfine.petu.core.ui.feedback.ActionFeedback
import javax.inject.Inject

data class FinanceSourcesUiState(
    val consentGiven: Boolean = false,
)

@HiltViewModel
class FinanceSourcesViewModel @Inject constructor(
    private val consentState: FinanceConsentState,
    private val backupGate: BackupStateGate,
    private val feedback: ActionFeedback,
) : PetuViewModel<FinanceSourcesUiState, Nothing>(FinanceSourcesUiState()) {

    init {
        viewModelScope.launch {
            try { consentState.consentGiven.collect { given -> setState { copy(consentGiven = given) } } }
            catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) { feedback.show("Couldn’t load notification capture consent. Please reopen Spends settings.") }
        }
    }

    private fun captureGeneration(): Long? = try {
        backupGate.captureCommandGeneration()
    } catch (error: BackupStateException) {
        feedback.show(error.message.orEmpty())
        null
    }

    fun onConsentGiven(onSaved: () -> Unit) {
        val generation = captureGeneration() ?: return
        viewModelScope.launch {
            try {
                backupGate.withStableState(generation) { consentState.setConsentGiven(true) }
                onSaved()
            }
            catch (cancelled: CancellationException) { throw cancelled }
            catch (error: Exception) { feedback.show("Couldn’t save notification capture consent. Please try again.") }
        }
    }

}
