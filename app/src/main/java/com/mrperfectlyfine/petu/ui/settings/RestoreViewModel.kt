package com.mrperfectlyfine.petu.ui.settings

import androidx.lifecycle.viewModelScope
import com.mrperfectlyfine.petu.core.backup.BackupContributorRegistry
import com.mrperfectlyfine.petu.core.backup.BackupEngine
import com.mrperfectlyfine.petu.core.backup.BackupStability
import com.mrperfectlyfine.petu.core.backup.BackupStateGate
import com.mrperfectlyfine.petu.core.backup.BackupRecoveryRequiredException
import com.mrperfectlyfine.petu.core.common.AppError
import java.io.IOException
import java.util.zip.ZipException
import com.mrperfectlyfine.petu.core.common.AppResult
import com.mrperfectlyfine.petu.core.ui.feedback.ActionFeedback
import com.mrperfectlyfine.petu.core.ui.mvi.PetuViewModel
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
                when (val result = withContext(Dispatchers.IO) { engine.recoverInterruptedRestore(contributors.all) }) {
                    is AppResult.Success -> onDataReplaced("Previous Petu data recovered.")
                    is AppResult.Failure -> setState {
                        copy(error = recoveryError((result.error as? AppError.Unexpected)?.cause))
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                setState { copy(error = recoveryError(error)) }
            } finally {
                setState { copy(recovering = false) }
            }
        }
    }

    private fun recoveryError(error: Throwable?): String {
        val causes = generateSequence(error) { it.cause }.take(8).toList()
        if (causes.none { it is ZipException } && causes.any { it is IOException }) {
            return "Petu couldn't read its saved recovery archive. Editing and sharing stay paused. Try again when device storage is available."
        }
        if (error is BackupRecoveryRequiredException && !error.message.isNullOrBlank()) return error.message!!
        return "Couldn't recover your previous data. Editing and sharing remain paused."
    }

}
