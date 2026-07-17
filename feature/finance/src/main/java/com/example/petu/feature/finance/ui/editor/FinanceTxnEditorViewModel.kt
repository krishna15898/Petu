package com.example.petu.feature.finance.ui.editor

import androidx.lifecycle.viewModelScope
import com.example.petu.core.ui.mvi.PetuViewModel
import com.example.petu.feature.finance.data.model.Account
import com.example.petu.feature.finance.data.model.Category
import com.example.petu.feature.finance.data.model.Direction
import com.example.petu.feature.finance.data.model.Txn
import com.example.petu.feature.finance.domain.repository.FinanceRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject

data class FinanceTxnEditorUiState(
    val txnId: Long? = null,
    val amountText: String = "",
    val direction: Direction = Direction.DEBIT,
    val merchant: String = "",
    val category: Category = Category.OTHER,
    val accountId: Long? = null,
    val accounts: List<Account> = emptyList(),
    val occurredAt: Instant = Instant.now(),
    val note: String = "",
    val isLoaded: Boolean = false,
) {
    val isEditingExisting: Boolean get() = txnId != null
    val canSave: Boolean get() = merchant.isNotBlank() && (amountText.toDoubleOrNull() ?: 0.0) > 0.0
}

sealed interface FinanceTxnEditorEffect {
    data object NavigateBack : FinanceTxnEditorEffect
}

@HiltViewModel
class FinanceTxnEditorViewModel @Inject constructor(
    private val repository: FinanceRepository,
) : PetuViewModel<FinanceTxnEditorUiState, FinanceTxnEditorEffect>(FinanceTxnEditorUiState()) {

    fun load(txnId: Long?) {
        viewModelScope.launch {
            val accounts = repository.getActiveAccounts().first()
            val existing = txnId?.let { repository.getTxnById(it) }

            if (existing != null) {
                setState {
                    copy(
                        txnId = existing.id,
                        amountText = formatAmountText(existing.amountMinor),
                        direction = existing.direction,
                        merchant = existing.merchant,
                        category = existing.category,
                        accountId = existing.accountId,
                        accounts = accounts,
                        occurredAt = existing.occurredAt,
                        note = existing.note.orEmpty(),
                        isLoaded = true,
                    )
                }
            } else {
                setState { copy(accounts = accounts, accountId = accounts.firstOrNull()?.id, isLoaded = true) }
            }
        }
    }

    fun onAmountChanged(text: String) = setState { copy(amountText = text) }
    fun onDirectionSelected(direction: Direction) = setState { copy(direction = direction) }
    fun onMerchantChanged(merchant: String) = setState { copy(merchant = merchant) }
    fun onCategorySelected(category: Category) = setState { copy(category = category) }
    fun onAccountSelected(accountId: Long?) = setState { copy(accountId = accountId) }
    fun onNoteChanged(note: String) = setState { copy(note = note) }

    fun onDateSelected(date: LocalDate) = setState {
        val zone = ZoneId.systemDefault()
        val existingTime = occurredAt.atZone(zone).toLocalTime()
        copy(occurredAt = date.atTime(existingTime).atZone(zone).toInstant())
    }

    fun onSave() {
        val current = state.value
        val amountMinor = ((current.amountText.toDoubleOrNull() ?: 0.0) * 100).toLong()
        if (amountMinor <= 0 || current.merchant.isBlank()) return

        viewModelScope.launch {
            repository.upsertTxn(
                Txn(
                    id = current.txnId ?: 0,
                    accountId = current.accountId,
                    amountMinor = amountMinor,
                    direction = current.direction,
                    merchant = current.merchant.trim(),
                    category = current.category,
                    occurredAt = current.occurredAt,
                    note = current.note.trim().ifEmpty { null },
                ),
            )
            sendEffect(FinanceTxnEditorEffect.NavigateBack)
        }
    }

    fun onDeleteClicked() {
        val id = state.value.txnId ?: return
        viewModelScope.launch {
            repository.deleteTxn(id)
            sendEffect(FinanceTxnEditorEffect.NavigateBack)
        }
    }

    private fun formatAmountText(amountMinor: Long): String {
        val rupees = amountMinor / 100.0
        return if (rupees == rupees.toLong().toDouble()) rupees.toLong().toString() else rupees.toString()
    }
}
