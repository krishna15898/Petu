package com.example.petu.feature.investments.ui.editor

import androidx.lifecycle.viewModelScope
import com.example.petu.core.ui.mvi.PetuViewModel
import com.example.petu.feature.investments.data.model.CompoundingFrequency
import com.example.petu.feature.investments.data.model.Instrument
import com.example.petu.feature.investments.data.model.InstrumentType
import com.example.petu.feature.investments.data.model.ValueSource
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
) {
    val canSave: Boolean get() = name.isNotBlank() && currentValueText.toLongOrNull() != null
}

sealed interface InstrumentEditorEffect {
    data object NavigateBack : InstrumentEditorEffect
}

@HiltViewModel
class InstrumentEditorViewModel @Inject constructor(
    private val repository: InvestmentsRepository,
) : PetuViewModel<InstrumentEditorUiState, InstrumentEditorEffect>(InstrumentEditorUiState()) {

    fun load(instrumentId: Long?) {
        if (instrumentId == null) {
            setState { InstrumentEditorUiState() }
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
        val currentValueMinor = s.currentValueText.toLongOrNull()?.times(100) ?: return
        viewModelScope.launch {
            repository.upsertInstrument(
                Instrument(
                    id = s.instrumentId ?: 0,
                    type = s.type,
                    name = s.name,
                    currentValueMinor = currentValueMinor,
                    totalInvestedMinor = (s.totalInvestedText.toLongOrNull() ?: 0) * 100,
                    note = s.note.ifBlank { null },
                    lastUpdatedAt = Instant.now(),
                    lastUpdateSource = ValueSource.MANUAL,
                    accountTail = s.accountTail.ifBlank { null },
                    principalMinor = s.principalText.toLongOrNull()?.times(100),
                    interestRateBp = s.interestRateText.toDoubleOrNull()?.let { (it * 100).roundToInt() },
                    startDate = s.startDate,
                    maturityDate = s.maturityDate,
                    compounding = s.compounding,
                    identifier = s.identifier.ifBlank { null },
                    unitsMicro = null,
                ),
            )
            sendEffect(InstrumentEditorEffect.NavigateBack)
        }
    }

    fun onDelete() {
        val id = state.value.instrumentId ?: return
        viewModelScope.launch {
            repository.archiveInstrument(id)
            sendEffect(InstrumentEditorEffect.NavigateBack)
        }
    }
}
