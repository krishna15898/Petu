package com.example.petu.feature.investments.ui.editor

import androidx.lifecycle.viewModelScope
import com.example.petu.core.ui.feedback.ActionFeedback
import com.example.petu.core.ui.mvi.PetuViewModel
import com.example.petu.feature.investments.data.model.Liability
import com.example.petu.feature.investments.data.model.LiabilityType
import com.example.petu.feature.investments.data.model.ValueSource
import com.example.petu.feature.investments.domain.repository.InvestmentsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import javax.inject.Inject
import kotlin.math.roundToInt

data class LiabilityEditorUiState(
    val liabilityId: Long? = null,
    val isEditingExisting: Boolean = false,
    val type: LiabilityType = LiabilityType.LOAN,
    val name: String = "",
    val outstandingBalanceText: String = "",
    val note: String = "",
    val accountTail: String = "",
    val originalPrincipalText: String = "",
    val interestRateText: String = "",
    val dueDate: LocalDate? = null,
) {
    val canSave: Boolean get() = name.isNotBlank() && outstandingBalanceText.toLongOrNull() != null
}

sealed interface LiabilityEditorEffect {
    data object NavigateBack : LiabilityEditorEffect
}

@HiltViewModel
class LiabilityEditorViewModel @Inject constructor(
    private val repository: InvestmentsRepository,
    private val feedback: ActionFeedback,
) : PetuViewModel<LiabilityEditorUiState, LiabilityEditorEffect>(LiabilityEditorUiState()) {

    fun load(liabilityId: Long?) {
        if (liabilityId == null) {
            setState { LiabilityEditorUiState() }
            return
        }
        viewModelScope.launch {
            val liability = repository.getLiabilityById(liabilityId) ?: return@launch
            setState {
                copy(
                    liabilityId = liability.id,
                    isEditingExisting = true,
                    type = liability.type,
                    name = liability.name,
                    outstandingBalanceText = (liability.outstandingBalanceMinor / 100).toString(),
                    note = liability.note.orEmpty(),
                    accountTail = liability.accountTail.orEmpty(),
                    originalPrincipalText = liability.originalPrincipalMinor?.let { (it / 100).toString() }.orEmpty(),
                    interestRateText = liability.interestRateBp?.let { (it / 100.0).toString() }.orEmpty(),
                    dueDate = liability.dueDate,
                )
            }
        }
    }

    fun onTypeSelected(type: LiabilityType) = setState { copy(type = type) }
    fun onNameChanged(name: String) = setState { copy(name = name) }
    fun onOutstandingBalanceChanged(text: String) = setState { copy(outstandingBalanceText = text.filter { it.isDigit() }) }
    fun onNoteChanged(note: String) = setState { copy(note = note) }
    fun onAccountTailChanged(tail: String) = setState { copy(accountTail = tail.filter { it.isDigit() }.take(6)) }
    fun onOriginalPrincipalChanged(text: String) = setState { copy(originalPrincipalText = text.filter { it.isDigit() }) }
    fun onInterestRateChanged(text: String) = setState { copy(interestRateText = text.filter { it.isDigit() || it == '.' }) }
    fun onDueDateSelected(date: LocalDate?) = setState { copy(dueDate = date) }

    fun onSave() {
        val s = state.value
        val outstandingBalanceMinor = s.outstandingBalanceText.toLongOrNull()?.times(100) ?: return
        viewModelScope.launch {
            repository.upsertLiability(
                Liability(
                    id = s.liabilityId ?: 0,
                    type = s.type,
                    name = s.name,
                    outstandingBalanceMinor = outstandingBalanceMinor,
                    note = s.note.ifBlank { null },
                    lastUpdatedAt = Instant.now(),
                    lastUpdateSource = ValueSource.MANUAL,
                    accountTail = s.accountTail.ifBlank { null },
                    originalPrincipalMinor = s.originalPrincipalText.toLongOrNull()?.times(100),
                    interestRateBp = s.interestRateText.toDoubleOrNull()?.let { (it * 100).roundToInt() },
                    dueDate = s.dueDate,
                ),
            )
            feedback.show(if (s.isEditingExisting) "Liability saved" else "Liability added")
            sendEffect(LiabilityEditorEffect.NavigateBack)
        }
    }

    fun onDelete() {
        val id = state.value.liabilityId ?: return
        viewModelScope.launch {
            repository.archiveLiability(id)
            feedback.show("Liability deleted")
            sendEffect(LiabilityEditorEffect.NavigateBack)
        }
    }
}
