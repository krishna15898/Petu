package com.mrperfectlyfine.petu.feature.period.ui.history

import androidx.lifecycle.viewModelScope
import com.mrperfectlyfine.petu.core.backup.BackupStateException
import com.mrperfectlyfine.petu.core.backup.BackupStateGate
import com.mrperfectlyfine.petu.core.common.LocalDateSource
import com.mrperfectlyfine.petu.feature.period.ui.PeriodCommandToken
import com.mrperfectlyfine.petu.core.ui.feedback.ActionFeedback
import com.mrperfectlyfine.petu.core.ui.mvi.PetuViewModel
import com.mrperfectlyfine.petu.feature.period.data.model.CycleEntry
import com.mrperfectlyfine.petu.feature.period.domain.model.CycleCalculator
import com.mrperfectlyfine.petu.feature.period.domain.repository.PeriodRepository
import com.mrperfectlyfine.petu.feature.period.domain.repository.DuplicateCycleStartException
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.CancellationException
import java.time.LocalDate
import javax.inject.Inject

data class PeriodHistoryUiState(
    val today: LocalDate = LocalDate.now(),
    val entries: List<CycleEntry> = emptyList(),
    val defaultPeriodLengthDays: Int = CycleCalculator.DEFAULT_PERIOD_LENGTH_DAYS,
    val isSavingCycle: Boolean = false,
    val cycleSaveError: String? = null,
    val deletingCycleIds: Set<Long> = emptySet(),
    val deleteError: String? = null,
)

sealed interface CycleEditorEffect {
    data object Saved : CycleEditorEffect
}

@HiltViewModel
@OptIn(ExperimentalCoroutinesApi::class)
class PeriodHistoryViewModel @Inject constructor(
    private val repository: PeriodRepository,
    private val feedback: ActionFeedback,
    private val localDateSource: LocalDateSource,
    private val stability: BackupStateGate? = null,
) : PetuViewModel<PeriodHistoryUiState, CycleEditorEffect>(PeriodHistoryUiState(today = localDateSource.current.value.date)) {

    init {
        viewModelScope.launch {
            localDateSource.current.flatMapLatest { day ->
                combine(repository.getAllCycleEntries(), repository.getCycleStats(day.date)) { entries, stats ->
                    PeriodHistoryUiState(
                        today = day.date,
                        entries = entries,
                        defaultPeriodLengthDays = stats.averagePeriodLengthDays ?: CycleCalculator.DEFAULT_PERIOD_LENGTH_DAYS,
                    )
                }
            }.collect { data ->
                setState { copy(today = data.today, entries = data.entries, defaultPeriodLengthDays = data.defaultPeriodLengthDays) }
            }
        }
    }

    fun onDelete(id: Long) {
        if (id in state.value.deletingCycleIds) return
        val command = try { PeriodCommandToken.capture(stability) }
            catch (e: BackupStateException) { setState { copy(deleteError = e.message) }; return }
        setState { copy(deletingCycleIds = deletingCycleIds + id, deleteError = null) }
        viewModelScope.launch {
            try {
                command.run { repository.deleteCycleEntry(id) }
                feedback.show("Cycle deleted")
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (e: BackupStateException) { setState { copy(deleteError = e.message) } }
            catch (_: Exception) { setState { copy(deleteError = "Couldn't delete cycle. Please try again.") } }
            finally { setState { copy(deletingCycleIds = deletingCycleIds - id) } }
        }
    }

    /** Registers a historical cycle, or saves edits to an existing one - both past and
     * ongoing (no end date yet) cycles are valid. */
    fun onSaveCycle(id: Long?, startDate: LocalDate, endDate: LocalDate?) {
        if (state.value.isSavingCycle) return
        val command = try { PeriodCommandToken.capture(stability) }
            catch (e: BackupStateException) { setState { copy(cycleSaveError = e.message) }; return }
        setState { copy(isSavingCycle = true, cycleSaveError = null) }
        viewModelScope.launch {
            try {
                command.run { repository.upsertCycleEntry(CycleEntry(id = id ?: 0, startDate = startDate, endDate = endDate)) }
                setState { copy(isSavingCycle = false) }
                feedback.show(if (id == null) "Cycle added" else "Cycle updated")
                sendEffect(CycleEditorEffect.Saved)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: DuplicateCycleStartException) {
                setState { copy(isSavingCycle = false, cycleSaveError = "A period is already logged for this start date. Choose another date.") }
            } catch (e: BackupStateException) {
                setState { copy(isSavingCycle = false, cycleSaveError = e.message) }
            } catch (_: Exception) {
                setState { copy(isSavingCycle = false, cycleSaveError = "Couldn't save period. Please try again.") }
            }
        }
    }

    fun onCycleEditorOpened() = setState { copy(cycleSaveError = null) }
}
