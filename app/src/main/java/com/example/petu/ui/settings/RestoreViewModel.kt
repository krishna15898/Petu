package com.example.petu.ui.settings

import androidx.lifecycle.viewModelScope
import com.example.petu.core.backup.BackupContributorRegistry
import com.example.petu.core.backup.BackupEngine
import com.example.petu.core.backup.BackupStability
import com.example.petu.core.backup.BackupStateGate
import com.example.petu.core.common.AppResult
import com.example.petu.core.ui.feedback.ActionFeedback
import com.example.petu.core.ui.mvi.PetuViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

data class RestoreUiState(
    val stability: BackupStability,
    val recovering: Boolean = false,
    val error: String? = null,
)

sealed interface RestoreEffect { data object DataReplaced : RestoreEffect }

/** Shell-level recovery remains available even when a feature cannot read its data. */
@HiltViewModel
class RestoreViewModel @Inject constructor(
    private val gate: BackupStateGate,
    private val engine: BackupEngine,
    private val contributors: BackupContributorRegistry,
    private val feedback: ActionFeedback,
) : PetuViewModel<RestoreUiState, RestoreEffect>(RestoreUiState(gate.state.value)) {
    init {
        viewModelScope.launch {
            gate.state.collect { stability -> setState { copy(stability = stability) } }
        }
    }

    fun onDataReplaced(message: String) {
        feedback.show(message)
        sendEffect(RestoreEffect.DataReplaced)
    }

    fun recoverPreviousData() {
        if (state.value.recovering || state.value.stability.restoring || !state.value.stability.recoveryRequired) return
        setState { copy(recovering = true, error = null) }
        viewModelScope.launch {
            try {
                when (withContext(Dispatchers.IO) { engine.recoverInterruptedRestore(contributors.all) }) {
                    is AppResult.Success -> onDataReplaced("Previous Petu data recovered.")
                    is AppResult.Failure -> setState {
                        copy(error = "Couldn't recover your previous data. Please try again. Editing and sharing remain paused.")
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                setState { copy(error = "Couldn't recover your previous data. Please try again.") }
            } finally {
                setState { copy(recovering = false) }
            }
        }
    }
}
