package com.example.petu.feature.investments.ui.editor

import androidx.lifecycle.viewModelScope
import com.example.petu.core.ui.feedback.ActionFeedback
import com.example.petu.core.ui.mvi.PetuViewModel
import com.example.petu.feature.investments.data.model.CapturedMessageStatus
import com.example.petu.feature.investments.data.model.CompoundingFrequency
import com.example.petu.feature.investments.data.model.Instrument
import com.example.petu.feature.investments.data.model.InstrumentType
import com.example.petu.feature.investments.data.model.OwnerType
import com.example.petu.feature.investments.data.model.ValueSource
import com.example.petu.feature.investments.domain.accrual.FdAccrualCalculator
import com.example.petu.feature.investments.domain.repository.InvestmentsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import javax.inject.Inject
import kotlin.math.roundToInt

data class InstrumentEditorUiState(
    val instrumentId: Long? = null,
    val isEditingExisting: Boolean = false,
    val type: InstrumentType = InstrumentType.BANK_BALANCE,
    val name: String = "",
    val currentValueText: String = "",
    val totalInvestedText: String = "",
    val note: String = "",
    // BANK_BALANCE only
    val accountTail: String = "",
    // FD only
    val principalText: String = "",
    val interestRateText: String = "",
    val startDate: LocalDate = LocalDate.now(),
    val maturityDate: LocalDate? = null,
    val compounding: CompoundingFrequency = CompoundingFrequency.QUARTERLY,
    // MUTUAL_FUND / STOCK only
    val identifier: String = "",
    // Set only when arriving from a Pending Matches "add as new" action (PR6) - resolves
    // that CapturedMessageRecord on save instead of leaving it stuck at PENDING_MATCH.
    val prefillAmountMinor: Long? = null,
    val prefillCapturedMessageId: Long? = null,
) {
    /**
     * FD's current value is computed (see [FdAccrualCalculator]), not typed in - it's read-only
     * in the editor (a brand-new FD would otherwise have an empty, uneditable value field and
     * could never be saved) - so FD validates its own inputs instead of the value text.
     */
    val canSave: Boolean
        get() = when (type) {
            InstrumentType.FD -> name.isNotBlank() && principalText.toLongOrNull() != null && interestRateText.toDoubleOrNull() != null
            else -> name.isNotBlank() && currentValueText.toLongOrNull() != null
        }
}

sealed interface InstrumentEditorEffect {
    data object NavigateBack : InstrumentEditorEffect
}

@HiltViewModel
class InstrumentEditorViewModel @Inject constructor(
    private val repository: InvestmentsRepository,
    private val feedback: ActionFeedback,
) : PetuViewModel<InstrumentEditorUiState, InstrumentEditorEffect>(InstrumentEditorUiState()) {

    fun load(
        instrumentId: Long?,
        prefillType: InstrumentType? = null,
        prefillIdentifier: String? = null,
        prefillAmountMinor: Long? = null,
        prefillCapturedMessageId: Long? = null,
    ) {
        if (instrumentId == null) {
            setState {
                InstrumentEditorUiState(
                    type = prefillType ?: InstrumentType.BANK_BALANCE,
                    identifier = prefillIdentifier.orEmpty(),
                    // A brand-new instrument's initial value is whatever was just invested,
                    // until the next real update - both fields start at the same figure.
                    currentValueText = prefillAmountMinor?.let { (it / 100).toString() }.orEmpty(),
                    totalInvestedText = prefillAmountMinor?.let { (it / 100).toString() }.orEmpty(),
                    prefillAmountMinor = prefillAmountMinor,
                    prefillCapturedMessageId = prefillCapturedMessageId,
                )
            }
            return
        }
        viewModelScope.launch {
            val instrument = repository.getInstrumentById(instrumentId) ?: return@launch
            setState {
                copy(
                    instrumentId = instrument.id,
                    isEditingExisting = true,
                    type = instrument.type,
                    name = instrument.name,
                    currentValueText = (instrument.currentValueMinor / 100).toString(),
                    totalInvestedText = (instrument.totalInvestedMinor / 100).toString(),
                    note = instrument.note.orEmpty(),
                    accountTail = instrument.accountTail.orEmpty(),
                    principalText = instrument.principalMinor?.let { (it / 100).toString() }.orEmpty(),
                    interestRateText = instrument.interestRateBp?.let { (it / 100.0).toString() }.orEmpty(),
                    startDate = instrument.startDate ?: LocalDate.now(),
                    maturityDate = instrument.maturityDate,
                    compounding = instrument.compounding ?: CompoundingFrequency.QUARTERLY,
                    identifier = instrument.identifier.orEmpty(),
                )
            }
        }
    }

    fun onTypeSelected(type: InstrumentType) = setState { copy(type = type) }
    fun onNameChanged(name: String) = setState { copy(name = name) }
    fun onCurrentValueChanged(text: String) = setState { copy(currentValueText = text.filter { it.isDigit() }) }
    fun onTotalInvestedChanged(text: String) = setState { copy(totalInvestedText = text.filter { it.isDigit() }) }
    fun onNoteChanged(note: String) = setState { copy(note = note) }
    fun onAccountTailChanged(tail: String) = setState { copy(accountTail = tail.filter { it.isDigit() }.take(6)) }
    fun onPrincipalChanged(text: String) = setState { copy(principalText = text.filter { it.isDigit() }) }
    fun onInterestRateChanged(text: String) = setState { copy(interestRateText = text.filter { it.isDigit() || it == '.' }) }
    fun onStartDateSelected(date: LocalDate) = setState { copy(startDate = date) }
    fun onMaturityDateSelected(date: LocalDate?) = setState { copy(maturityDate = date) }
    fun onCompoundingSelected(frequency: CompoundingFrequency) = setState { copy(compounding = frequency) }
    fun onIdentifierChanged(identifier: String) = setState { copy(identifier = identifier) }

    fun onSave() {
        val s = state.value
        if (!s.canSave) return

        val baseInstrument = Instrument(
            id = s.instrumentId ?: 0,
            type = s.type,
            name = s.name,
            currentValueMinor = 0,
            totalInvestedMinor = (s.totalInvestedText.toLongOrNull() ?: 0) * 100,
            note = s.note.ifBlank { null },
            lastUpdatedAt = Instant.now(),
            lastUpdateSource = if (s.type == InstrumentType.FD) ValueSource.COMPUTED else ValueSource.MANUAL,
            accountTail = s.accountTail.ifBlank { null },
            principalMinor = s.principalText.toLongOrNull()?.times(100),
            interestRateBp = s.interestRateText.toDoubleOrNull()?.let { (it * 100).roundToInt() },
            startDate = s.startDate,
            maturityDate = s.maturityDate,
            compounding = s.compounding,
            identifier = s.identifier.ifBlank { null },
            unitsMicro = null,
        )

        // FD's value is always computed from principal/rate/compounding, never typed in
        // directly (matches FdAccrualWorker's own daily recompute) - canSave already
        // guarantees principal/rate parsed, so this can only be null for a start date in
        // the future, which the date picker doesn't allow.
        val currentValueMinor = if (s.type == InstrumentType.FD) {
            FdAccrualCalculator.computeValueMinor(baseInstrument, LocalDate.now()) ?: return
        } else {
            s.currentValueText.toLongOrNull()?.times(100) ?: return
        }

        viewModelScope.launch {
            val id = repository.upsertInstrument(baseInstrument.copy(currentValueMinor = currentValueMinor))
            // Arrived here from a Pending Matches "add as new" - resolve that captured
            // message the same way the automatic pipeline would, so it stops showing up
            // as pending. Uses the message's original amount, not whatever the user may
            // have further edited totalInvestedText to, since that's what this message
            // actually contributed.
            if (s.prefillCapturedMessageId != null) {
                repository.updateCapturedMessageResult(
                    s.prefillCapturedMessageId,
                    CapturedMessageStatus.APPLIED,
                    OwnerType.INSTRUMENT,
                    id,
                    s.prefillAmountMinor,
                )
            }
            feedback.show(if (s.isEditingExisting) "Investment saved" else "Investment added")
            sendEffect(InstrumentEditorEffect.NavigateBack)
        }
    }

    fun onDelete() {
        val id = state.value.instrumentId ?: return
        viewModelScope.launch {
            repository.archiveInstrument(id)
            feedback.show("Investment deleted")
            sendEffect(InstrumentEditorEffect.NavigateBack)
        }
    }
}
