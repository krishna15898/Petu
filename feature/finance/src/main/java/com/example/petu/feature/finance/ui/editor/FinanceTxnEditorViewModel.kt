package com.example.petu.feature.finance.ui.editor

import androidx.lifecycle.viewModelScope
import com.example.petu.core.ui.feedback.ActionFeedback
import com.example.petu.core.ui.mvi.PetuViewModel
import com.example.petu.feature.finance.data.model.Account
import com.example.petu.feature.finance.data.model.Category
import com.example.petu.feature.finance.data.model.CategoryRule
import com.example.petu.feature.finance.data.model.CategorySource
import com.example.petu.feature.finance.data.model.Direction
import com.example.petu.feature.finance.data.model.Txn
import com.example.petu.feature.finance.data.model.TxnSource
import com.example.petu.feature.finance.data.model.TxnSplitCodec
import com.example.petu.feature.finance.data.model.TxnSplitPlan
import com.example.petu.feature.finance.data.model.TxnSplitShare
import com.example.petu.feature.finance.data.model.equalSplitPlan
import com.example.petu.feature.finance.domain.nearby.NearbyPetuPeer
import com.example.petu.feature.finance.domain.nearby.NearbySplitDiscovery
import com.example.petu.feature.finance.domain.parsing.MerchantNormalizer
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
    val needsReview: Boolean = false,
    val categoryEdited: Boolean = false,
    val nearbyPeers: List<NearbyPetuPeer> = emptyList(),
    val splitPlan: TxnSplitPlan = TxnSplitPlan(),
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
            val issues = buildList {
                if ((amountText.toDoubleOrNull() ?: 0.0) <= 0.0) add("amount")
                if (merchant.isBlank()) add("title")
                if (category == Category.OTHER && !categoryEdited) add("category")
                if (accounts.isNotEmpty() && accountId == null) add("account")
            }
            return if (issues.isEmpty()) {
                "This automatic capture couldn't be fully verified. Review the details before saving."
            } else {
                "Couldn't confidently read: ${issues.joinToString(", ")}. Review these fields before saving."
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
    private val nearbySplitDiscovery: NearbySplitDiscovery,
) : PetuViewModel<FinanceTxnEditorUiState, FinanceTxnEditorEffect>(FinanceTxnEditorUiState()) {

    init {
        viewModelScope.launch {
            nearbySplitDiscovery.peers.collect { peers ->
                setState { copy(nearbyPeers = peers) }
            }
        }
    }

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
                        splitPlan = TxnSplitCodec.decode(existing.splitPlanJson) ?: TxnSplitPlan(),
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
    fun onCategorySelected(category: Category) = setState {
        copy(category = category, categorySource = CategorySource.USER, categoryEdited = true)
    }
    fun onAccountSelected(accountId: Long?) = setState { copy(accountId = accountId) }
    fun onNoteChanged(note: String) = setState { copy(note = note) }

    fun onDateSelected(date: LocalDate) = setState {
        val zone = ZoneId.systemDefault()
        val existingTime = occurredAt.atZone(zone).toLocalTime()
        copy(occurredAt = date.atTime(existingTime).atZone(zone).toInstant())
    }

    fun onSplitPeerToggled(peer: NearbyPetuPeer) = setState {
        val selected = splitPlan.peers.associateBy { it.peerId }.toMutableMap()
        if (peer.id in selected) {
            selected.remove(peer.id)
        } else {
            selected[peer.id] = TxnSplitShare(peer.id, peer.displayName, 0)
        }
        copy(splitPlan = equalSplitPlan(selected.values.map { it.peerId to it.displayName }))
    }

    fun onSplitPercentChanged(peerId: String, raw: String) = setState {
        val requested = raw.filter(Char::isDigit).toIntOrNull()?.coerceIn(0, 100) ?: 0
        val otherTotal = splitPlan.peers
            .filterNot { it.peerId == peerId }
            .sumOf { it.percent }
        val allowed = requested.coerceAtMost((100 - otherTotal).coerceAtLeast(0))
        val updatedPeers = splitPlan.peers.map {
            if (it.peerId == peerId) it.copy(percent = allowed) else it
        }
        copy(
            splitPlan = splitPlan.copy(
                selfPercent = (100 - updatedPeers.sumOf { it.percent }).coerceAtLeast(0),
                peers = updatedPeers,
            ),
        )
    }

    fun onSplitEqually() = setState {
        copy(splitPlan = equalSplitPlan(splitPlan.peers.map { it.peerId to it.displayName }))
    }

    fun onSave() {
        val current = state.value
        val amountMinor = ((current.amountText.toDoubleOrNull() ?: 0.0) * 100).toLong()
        if (amountMinor <= 0 || current.merchant.isBlank()) return

        val merchant = current.merchant.trim()
        val normalizedMerchant = MerchantNormalizer.normalize(merchant)
        viewModelScope.launch {
            repository.upsertTxn(
                Txn(
                    id = current.txnId ?: 0,
                    accountId = current.accountId,
                    amountMinor = amountMinor,
                    direction = current.direction,
                    merchant = merchant,
                    merchantNormalized = normalizedMerchant,
                    category = current.category,
                    categorySource = current.categorySource,
                    occurredAt = current.occurredAt,
                    note = current.note.trim().ifEmpty { null },
                    source = current.source,
                    sourceApp = current.sourceApp,
                    rawMessageHash = current.rawMessageHash,
                    sourceMessageBody = current.sourceMessageBody,
                    splitPlanJson = TxnSplitCodec.encode(current.splitPlan),
                    needsReview = false,
                ),
            )
            if (current.categoryEdited && normalizedMerchant.isNotBlank()) {
                repository.upsertCategoryRule(
                    CategoryRule(
                        merchantNormalized = normalizedMerchant,
                        category = current.category,
                        source = CategorySource.USER,
                    ),
                )
            }
            val suffix = if (current.splitPlan.isSplit) " · split recorded" else ""
            feedback.show(
                (if (current.isEditingExisting) "Transaction saved" else "Transaction added") + suffix,
            )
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

    private fun formatAmountText(amountMinor: Long): String {
        val rupees = amountMinor / 100.0
        return if (rupees == rupees.toLong().toDouble()) rupees.toLong().toString() else rupees.toString()
    }
}
