package com.example.petu.feature.finance.ui.editor

import androidx.lifecycle.viewModelScope
import com.example.petu.core.ui.feedback.ActionFeedback
import com.example.petu.core.ui.mvi.PetuViewModel
import com.example.petu.feature.finance.data.model.Account
import com.example.petu.feature.finance.data.model.Category
import com.example.petu.feature.finance.data.model.CategorySource
import com.example.petu.feature.finance.data.model.Direction
import com.example.petu.feature.finance.data.model.Txn
import com.example.petu.feature.finance.data.model.TxnSource
import com.example.petu.feature.finance.domain.parsing.MerchantNormalizer
import com.example.petu.feature.finance.domain.repository.FinanceRepository
import com.example.petu.feature.finance.domain.split.FinanceSplitNetwork
import com.example.petu.feature.finance.domain.split.NearbySplitTransfer
import com.example.petu.feature.finance.domain.split.PeerSplitShare
import com.example.petu.feature.finance.domain.split.allocateSplitAmounts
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
    val needsReview: Boolean = false,
    // Not user-editable here, but must round-trip through a save unchanged - otherwise
    // fixing up one field of an auto-captured txn (the exact "needsReview" flow this
    // screen exists for) would silently wipe its capture provenance back to looking
    // like a fresh manual entry (source=MANUAL, sourceApp=null, categorySource=USER).
    val source: TxnSource = TxnSource.MANUAL,
    val sourceApp: String? = null,
    val categorySource: CategorySource = CategorySource.USER,
    val rawMessageHash: String? = null,
    val sourceMessageBody: String? = null,
) {
    val isEditingExisting: Boolean get() = txnId != null
    val canSave: Boolean get() = merchant.isNotBlank() && (amountText.toDoubleOrNull() ?: 0.0) > 0.0

    val reviewMessage: String?
        get() {
            if (!needsReview) return null
            val missing = buildList {
                if ((amountText.toDoubleOrNull() ?: 0.0) <= 0.0) add("amount")
                if (merchant.isBlank()) add("title")
                if (accountId == null) add("account")
            }
            return if (missing.isEmpty()) {
                "This notification could not be parsed confidently. Please review the fields below."
            } else {
                "Couldn't identify ${missing.joinToString(", ")} from the notification. Please fill in the highlighted fields."
            }
        }
}

sealed interface FinanceTxnEditorEffect {
    data object NavigateBack : FinanceTxnEditorEffect
}

@HiltViewModel
class FinanceTxnEditorViewModel @Inject constructor(
    private val repository: FinanceRepository,
    private val feedback: ActionFeedback,
    private val splitNetwork: FinanceSplitNetwork,
) : PetuViewModel<FinanceTxnEditorUiState, FinanceTxnEditorEffect>(FinanceTxnEditorUiState()) {

    val nearbyPeers = splitNetwork.nearbyPeers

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
                        needsReview = existing.needsReview,
                        source = existing.source,
                        sourceApp = existing.sourceApp,
                        categorySource = existing.categorySource,
                        rawMessageHash = existing.rawMessageHash,
                        sourceMessageBody = existing.sourceMessageBody,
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

    fun startSplitDiscovery() = splitNetwork.startDiscovery()
    fun stopSplitDiscovery() = splitNetwork.stopDiscovery()

    fun onSave() {
        val current = state.value
        val amountMinor = amountMinor(current) ?: return

        viewModelScope.launch {
            repository.upsertTxn(buildTxn(current, amountMinor))
            feedback.show(if (current.isEditingExisting) "Transaction saved" else "Transaction added")
            sendEffect(FinanceTxnEditorEffect.NavigateBack)
        }
    }

    fun onSplitConfirmed(selfPercent: Int, peerShares: List<PeerSplitShare>) {
        val current = state.value
        val totalMinor = amountMinor(current) ?: return
        if (current.direction != Direction.DEBIT || peerShares.isEmpty()) return
        if (selfPercent + peerShares.sumOf { it.percent } != 100) return

        val allocation = runCatching {
            allocateSplitAmounts(
                totalMinor = totalMinor,
                selfPercent = selfPercent,
                peerPercents = peerShares.map { it.percent },
            )
        }.getOrNull() ?: return

        if (allocation.selfAmountMinor <= 0 || allocation.peerAmountsMinor.any { it <= 0 }) {
            feedback.show("This amount is too small for that percentage split")
            return
        }

        viewModelScope.launch {
            var sentMinor = 0L
            var successCount = 0

            peerShares.forEachIndexed { index, share ->
                val peerAmount = allocation.peerAmountsMinor[index]
                val sent = splitNetwork.sendSplit(
                    peer = share.peer,
                    transfer = NearbySplitTransfer(
                        senderName = splitNetwork.localDisplayName,
                        amountMinor = peerAmount,
                        merchant = current.merchant.trim(),
                        category = current.category.name,
                        occurredAtEpochMs = current.occurredAt.toEpochMilli(),
                        note = current.note.trim().ifEmpty { null },
                    ),
                )
                if (sent) {
                    sentMinor += peerAmount
                    successCount++
                }
            }

            if (successCount == 0) {
                feedback.show("Couldn't reach the selected Petu users")
                return@launch
            }

            // Any peer that disappeared while sending simply remains part of the
            // local user's amount, so money is never lost by a partial network send.
            val localAmount = totalMinor - sentMinor
            repository.upsertTxn(buildTxn(current, localAmount))

            val totalPeers = peerShares.size
            val message = if (successCount == totalPeers) {
                "Expense split with $successCount nearby user${if (successCount == 1) "" else "s"}"
            } else {
                "Split sent to $successCount of $totalPeers users; you kept the unsent share"
            }
            feedback.show(message)
            sendEffect(FinanceTxnEditorEffect.NavigateBack)
        }
    }

    fun onDeleteClicked() {
        val id = state.value.txnId ?: return
        viewModelScope.launch {
            repository.deleteTxn(id)
            feedback.show("Transaction deleted")
            sendEffect(FinanceTxnEditorEffect.NavigateBack)
        }
    }

    private fun amountMinor(current: FinanceTxnEditorUiState): Long? {
        val amountMinor = ((current.amountText.toDoubleOrNull() ?: 0.0) * 100).toLong()
        return amountMinor.takeIf { it > 0 && current.merchant.isNotBlank() }
    }

    private fun buildTxn(current: FinanceTxnEditorUiState, amountMinor: Long): Txn {
        val merchant = current.merchant.trim()
        return Txn(
            id = current.txnId ?: 0,
            accountId = current.accountId,
            amountMinor = amountMinor,
            direction = current.direction,
            merchant = merchant,
            merchantNormalized = MerchantNormalizer.normalize(merchant),
            category = current.category,
            categorySource = current.categorySource,
            occurredAt = current.occurredAt,
            note = current.note.trim().ifEmpty { null },
            source = current.source,
            sourceApp = current.sourceApp,
            rawMessageHash = current.rawMessageHash,
            sourceMessageBody = current.sourceMessageBody,
            needsReview = false,
        )
    }

    private fun formatAmountText(amountMinor: Long): String {
        val rupees = amountMinor / 100.0
        return if (rupees == rupees.toLong().toDouble()) rupees.toLong().toString() else rupees.toString()
    }
}
