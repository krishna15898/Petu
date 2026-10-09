package com.example.petu.feature.period.ui.history

import androidx.lifecycle.viewModelScope
import com.example.petu.core.ui.feedback.ActionFeedback
import com.example.petu.core.ui.mvi.PetuViewModel
import com.example.petu.feature.period.data.model.CycleEntry
import com.example.petu.feature.period.domain.model.CycleCalculator
import com.example.petu.feature.period.domain.repository.PeriodRepository
import com.example.petu.feature.period.domain.repository.DuplicateCycleStartException
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlinx.coroutines.CancellationException
import java.time.LocalDate
import javax.inject.Inject

data class PeriodHistoryUiState(
    val entries: List<CycleEntry> = emptyList(),
    val defaultPeriodLengthDays: Int = CycleCalculator.DEFAULT_PERIOD_LENGTH_DAYS,
    val isSavingCycle: Boolean = false,
    val cycleSaveError: String? = null,
)

sealed interface CycleEditorEffect {
    data object Saved : CycleEditorEffect
}

@HiltViewModel
class PeriodHistoryViewModel @Inject constructor(
    private val repository: PeriodRepository,
    private val feedback: ActionFeedback,
) : PetuViewModel<PeriodHistoryUiState, CycleEditorEffect>(PeriodHistoryUiState()) {

    init {
        viewModelScope.launch {
            combine(repository.getAllCycleEntries(), repository.getCycleStats()) { entries, stats ->
                entries to (stats.averagePeriodLengthDays ?: CycleCalculator.DEFAULT_PERIOD_LENGTH_DAYS)
            }.collect { (entries, defaultPeriodLengthDays) ->
                setState { copy(entries = entries, defaultPeriodLengthDays = defaultPeriodLengthDays) }
            }
        }
    }

    fun onDelete(id: Long) {
        viewModelScope.launch {
            repository.deleteCycleEntry(id)
            feedback.show("Cycle deleted")
        }
    }

    /** Registers a historical cycle, or saves edits to an existing one - both past and
     * ongoing (no end date yet) cycles are valid. */
    fun onSaveCycle(id: Long?, startDate: LocalDate, endDate: LocalDate?) {
        if (state.value.isSavingCycle) return
        setState { copy(isSavingCycle = true, cycleSaveError = null) }
        viewModelScope.launch {
            try {
                repository.upsertCycleEntry(CycleEntry(id = id ?: 0, startDate = startDate, endDate = endDate))
                setState { copy(isSavingCycle = false) }
                feedback.show(if (id == null) "Cycle added" else "Cycle updated")
                sendEffect(CycleEditorEffect.Saved)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: DuplicateCycleStartException) {
                setState { copy(isSavingCycle = false, cycleSaveError = "A period is already logged for this start date. Choose another date.") }
            } catch (_: Exception) {
                setState { copy(isSavingCycle = false, cycleSaveError = "Couldn't save period. Please try again.") }
            }
        }
    }

    fun onCycleEditorOpened() = setState { copy(cycleSaveError = null) }
}
