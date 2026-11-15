package com.mrperfectlyfine.petu.feature.period.ui.settings

import androidx.lifecycle.viewModelScope
import com.mrperfectlyfine.petu.core.backup.BackupStateException
import com.mrperfectlyfine.petu.core.backup.BackupStateGate
import com.mrperfectlyfine.petu.core.common.LocalDateSource
import com.mrperfectlyfine.petu.feature.period.ui.PeriodCommandToken
import com.mrperfectlyfine.petu.core.ui.feedback.ActionFeedback
import com.mrperfectlyfine.petu.core.ui.mvi.PetuViewModel
import com.mrperfectlyfine.petu.feature.period.domain.model.CycleCalculator
import com.mrperfectlyfine.petu.feature.period.domain.repository.PeriodRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlinx.coroutines.CancellationException
import javax.inject.Inject

data class PeriodLengthSaved(val isCycle: Boolean)

data class PeriodSettingsUiState(
    val isLoaded: Boolean = false,
    val cycleLengthText: String = "",
    val periodLengthText: String = "",
    /** The effective value last seen from persistence (override, or the computed default when none is set) - compared against the live text to decide whether Save should be enabled. */
    val cycleLengthSavedText: String = "",
    val periodLengthSavedText: String = "",
    /** The raw computed average (no override applied) - shown as a hint next to each field. */
    val computedCycleLengthDays: Int? = null,
    val computedPeriodLengthDays: Int? = null,
    val isSavingCycleLength: Boolean = false,
    val isSavingPeriodLength: Boolean = false,
    val cycleLengthSaveError: String? = null,
    val periodLengthSaveError: String? = null,
) {
    val canSaveCycleLength: Boolean
        get() = !isSavingCycleLength && cycleLengthText.toIntOrNull()?.let { it > 0 } == true && cycleLengthText != cycleLengthSavedText
    val canSavePeriodLength: Boolean
        get() = !isSavingPeriodLength && periodLengthText.toIntOrNull()?.let { it > 0 } == true && periodLengthText != periodLengthSavedText
    val cycleLengthError: String?
        get() = lengthInputError(cycleLengthText) ?: cycleLengthSaveError
    val periodLengthError: String?
        get() = lengthInputError(periodLengthText) ?: periodLengthSaveError
}

private fun lengthInputError(text: String): String? =
    if (text.isNotEmpty() && text.toIntOrNull()?.let { it > 0 } != true) "Enter a positive number of days." else null

@HiltViewModel
class PeriodSettingsViewModel @Inject constructor(
    private val repository: PeriodRepository,
    private val feedback: ActionFeedback,
    private val localDateSource: LocalDateSource,
    private val stability: BackupStateGate? = null,
) : PetuViewModel<PeriodSettingsUiState, PeriodLengthSaved>(PeriodSettingsUiState()) {

    init {
        viewModelScope.launch {
            combine(
                repository.getAllCycleEntries(),
                repository.averageCycleLengthOverrideDays,
                repository.averagePeriodLengthOverrideDays,
                localDateSource.current,
            ) { entries, cycleOverride, periodOverride, day ->
                val raw = CycleCalculator.computeStats(entries, day.date)
                // The field always shows the effective value - an explicit override when
                // one is set, otherwise the computed default - so there's always something
                // sensible to edit rather than a blank field next to a separate hint text.
                val cycleEffective = (cycleOverride ?: raw.averageCycleLengthDays ?: CycleCalculator.DEFAULT_CYCLE_LENGTH_DAYS).toString()
                val periodEffective = (periodOverride ?: raw.averagePeriodLengthDays ?: CycleCalculator.DEFAULT_PERIOD_LENGTH_DAYS).toString()
                setState {
                    copy(
                        isLoaded = true,
                        cycleLengthText = if (cycleLengthText == cycleLengthSavedText) cycleEffective else cycleLengthText,
                        cycleLengthSavedText = cycleEffective,
                        periodLengthText = if (periodLengthText == periodLengthSavedText) periodEffective else periodLengthText,
                        periodLengthSavedText = periodEffective,
                        computedCycleLengthDays = raw.averageCycleLengthDays,
                        computedPeriodLengthDays = raw.averagePeriodLengthDays,
                    )
                }
            }.collect {}
        }
    }

    fun onCycleLengthTextChanged(text: String) = setState { copy(cycleLengthText = text, cycleLengthSaveError = null) }
    fun onPeriodLengthTextChanged(text: String) = setState { copy(periodLengthText = text, periodLengthSaveError = null) }

    fun onSaveCycleLength() {
        if (!state.value.canSaveCycleLength) return
        val submittedText = state.value.cycleLengthText
        val value = submittedText.toIntOrNull() ?: return
        val command = try { PeriodCommandToken.capture(stability) }
            catch (e: BackupStateException) { setState { copy(cycleLengthSaveError = e.message) }; return }
        setState { copy(isSavingCycleLength = true, cycleLengthSaveError = null) }
        viewModelScope.launch {
            try {
                command.run { repository.setAverageCycleLengthOverrideDays(value) }
                setState {
                    copy(
                        isSavingCycleLength = false,
                        cycleLengthSavedText = value.toString(),
                        cycleLengthText = if (cycleLengthText == submittedText) value.toString() else cycleLengthText,
                    )
                }
                feedback.show("Cycle length saved")
                sendEffect(PeriodLengthSaved(isCycle = true))
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (e: BackupStateException) {
                setState { copy(isSavingCycleLength = false, cycleLengthSaveError = e.message) }
            } catch (_: Exception) {
                setState { copy(isSavingCycleLength = false, cycleLengthSaveError = "Couldn't save cycle length. Please try again.") }
            }
        }
    }

    fun onSavePeriodLength() {
        if (!state.value.canSavePeriodLength) return
        val submittedText = state.value.periodLengthText
        val value = submittedText.toIntOrNull() ?: return
        val command = try { PeriodCommandToken.capture(stability) }
            catch (e: BackupStateException) { setState { copy(periodLengthSaveError = e.message) }; return }
        setState { copy(isSavingPeriodLength = true, periodLengthSaveError = null) }
        viewModelScope.launch {
            try {
                command.run { repository.setAveragePeriodLengthOverrideDays(value) }
                setState {
                    copy(
                        isSavingPeriodLength = false,
                        periodLengthSavedText = value.toString(),
                        periodLengthText = if (periodLengthText == submittedText) value.toString() else periodLengthText,
                    )
                }
                feedback.show("Period length saved")
                sendEffect(PeriodLengthSaved(isCycle = false))
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (e: BackupStateException) {
                setState { copy(isSavingPeriodLength = false, periodLengthSaveError = e.message) }
            } catch (_: Exception) {
                setState { copy(isSavingPeriodLength = false, periodLengthSaveError = "Couldn't save period length. Please try again.") }
            }
        }
    }
}
