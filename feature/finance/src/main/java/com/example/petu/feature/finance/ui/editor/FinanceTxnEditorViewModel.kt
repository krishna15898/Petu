package com.example.petu.feature.finance.ui.editor

import androidx.lifecycle.viewModelScope
import com.example.petu.core.datastore.profile.LocalProfile
import com.example.petu.core.datastore.profile.ProfileStore
import com.example.petu.core.ui.feedback.ActionFeedback
import com.example.petu.core.ui.mvi.PetuViewModel
import com.example.petu.feature.finance.data.model.Account
import com.example.petu.feature.finance.data.model.Category
import com.example.petu.feature.finance.data.model.CategoryRule
import com.example.petu.feature.finance.data.model.CategorySource
import com.example.petu.feature.finance.data.model.Direction
import com.example.petu.feature.finance.data.model.PendingSplit
import com.example.petu.feature.finance.data.model.SavedPerson
import com.example.petu.feature.finance.data.model.Txn
import com.example.petu.feature.finance.data.model.TxnSource
import com.example.petu.feature.finance.domain.parsing.MerchantNormalizer
import com.example.petu.feature.finance.domain.repository.FinanceRepository
import com.example.petu.feature.finance.domain.split.FinanceSplitNetwork
import com.example.petu.feature.finance.domain.split.SharingRepository
import com.example.petu.feature.finance.domain.split.SplitInfo
import com.example.petu.feature.finance.domain.split.splitJson
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.math.BigDecimal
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
    val isSaving: Boolean = false,
    val needsReview: Boolean = false,
    val categoryEdited: Boolean = false,
    val source: TxnSource = TxnSource.MANUAL,
    val sourceApp: String? = null,
    val categorySource: CategorySource = CategorySource.USER,
    val rawMessageHash: String? = null,
    val sourceMessageBody: String? = null,
    val currency: String = "INR",
    val profile: LocalProfile = LocalProfile(),
    val people: List<SavedPerson> = emptyList(),
    val onlineIds: Set<String> = emptySet(),
    val outbox: List<PendingSplit> = emptyList(),
    val splitInfo: SplitInfo? = null,
    val error: String? = null,
) {
    val isEditingExisting: Boolean get() = txnId != null
    val isShared: Boolean get() = splitInfo != null
    val parsedAmountMinor: Long?
        get() = runCatching {
            BigDecimal(amountText.trim()).movePointRight(2).longValueExact().takeIf { it > 0 }
        }.getOrNull()
    val canSave: Boolean
        get() = isLoaded && !isSaving && if (isShared) true else merchant.isNotBlank() && parsedAmountMinor != null
    val canSplit: Boolean
        get() = canSave && !isShared && direction == Direction.DEBIT && source != TxnSource.NEARBY_SPLIT

    val reviewMessage: String?
        get() {
            if (!needsReview || isShared) return null
            val issues = buildList {
                if (parsedAmountMinor == null) add("amount")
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

private data class SharingSnapshot(
    val profile: LocalProfile,
    val people: List<SavedPerson>,
    val outbox: List<PendingSplit>,
)

@HiltViewModel
class FinanceTxnEditorViewModel @Inject constructor(
    private val repository: FinanceRepository,
    private val feedback: ActionFeedback,
    private val network: FinanceSplitNetwork,
    private val sharing: SharingRepository,
    private val profiles: ProfileStore,
) : PetuViewModel<FinanceTxnEditorUiState, FinanceTxnEditorEffect>(FinanceTxnEditorUiState()) {

    private var original: Txn? = null

    init {
        viewModelScope.launch {
            profiles.ensureDeviceId()
            combine(profiles.profile, sharing.people, sharing.outbox, ::SharingSnapshot).collect { snapshot ->
                setState {
                    copy(
                        profile = snapshot.profile,
                        people = snapshot.people,
                        outbox = snapshot.outbox,
                    )
                }
            }
        }
        viewModelScope.launch {
            network.nearbyPeers.collect { peers ->
                setState { copy(onlineIds = peers.map { it.id }.toSet()) }
            }
        }
    }

    fun load(txnId: Long?) {
        if (state.value.isLoaded) return
        viewModelScope.launch {
            try {
                val accounts = repository.getActiveAccounts().first()
                val existing = txnId?.let { repository.getTxnById(it) }
                original = existing
                if (existing != null) {
                    val split = existing.splitInfoJson?.let {
                        runCatching { splitJson.decodeFromString(SplitInfo.serializer(), it) }.getOrNull()
                    }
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
                            currency = existing.currency,
                            splitInfo = split,
                        )
                    }
                } else {
                    setState { copy(accounts = accounts, accountId = accounts.firstOrNull()?.id, isLoaded = true) }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                setState { copy(isLoaded = true, error = "Couldn't load this transaction. Go back and try again.") }
            }
        }
    }

    fun onAmountChanged(text: String) = setState { if (isShared || isSaving) this else copy(amountText = text, error = null) }
    fun onDirectionSelected(direction: Direction) = setState { if (isShared || isSaving) this else copy(direction = direction) }
    fun onMerchantChanged(merchant: String) = setState { if (isShared || isSaving) this else copy(merchant = merchant.take(120), error = null) }
    fun onCategorySelected(category: Category) = setState {
        if (isShared || isSaving) this else copy(category = category, categorySource = CategorySource.USER, categoryEdited = true)
    }
    fun onAccountSelected(accountId: Long?) = setState { if (isShared || isSaving) this else copy(accountId = accountId) }
    fun onNoteChanged(note: String) = setState { if (isSaving) this else copy(note = note.take(1000)) }

    fun onDateSelected(date: LocalDate) = setState {
        if (isShared || isSaving) this else {
            val zone = ZoneId.systemDefault()
            val existingTime = occurredAt.atZone(zone).toLocalTime()
            copy(occurredAt = date.atTime(existingTime).atZone(zone).toInstant())
        }
    }

    fun startSplitDiscovery() = network.startDiscovery()
    fun stopSplitDiscovery() = network.stopDiscovery()

    fun onSave() {
        val current = state.value
        if (!current.canSave) return
        setState { copy(isSaving = true, error = null) }
        viewModelScope.launch {
            try {
                if (current.isShared) {
                    val id = current.txnId ?: return@launch
                    val latest = repository.getTxnById(id) ?: return@launch
                    repository.upsertTxn(latest.copy(note = current.note.trim().ifEmpty { null }))
                } else {
                    val amountMinor = current.parsedAmountMinor ?: return@launch
                    val txn = buildTxn(current, amountMinor)
                    repository.upsertTxn(txn)
                    saveCategoryRuleIfNeeded(current, txn.merchantNormalized)
                }
                feedback.show(if (current.isShared) "Private note saved" else if (current.isEditingExisting) "Transaction saved" else "Transaction added")
                sendEffect(FinanceTxnEditorEffect.NavigateBack)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                setState { copy(error = "Couldn't save this transaction. Please try again.") }
            } finally {
                setState { copy(isSaving = false) }
            }
        }
    }

    fun onSplitConfirmed(recipientIds: List<String>, percentages: List<Int>?) {
        val current = state.value
        val amountMinor = current.parsedAmountMinor
        if (!current.canSplit || amountMinor == null || recipientIds.isEmpty()) return
        setState { copy(isSaving = true, error = null) }
        viewModelScope.launch {
            try {
                val txn = buildTxn(current, amountMinor)
                sharing.queueSplit(txn, recipientIds, percentages)
                saveCategoryRuleIfNeeded(current, txn.merchantNormalized)
                network.syncNow()
                feedback.show("Split saved · your share is recorded and delivery is queued")
                sendEffect(FinanceTxnEditorEffect.NavigateBack)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: IllegalStateException) {
                setState { copy(error = error.message ?: "Couldn't save this split.") }
            } catch (_: Exception) {
                setState { copy(error = "Couldn't save this split. Check the shares and try again.") }
            } finally {
                setState { copy(isSaving = false) }
            }
        }
    }

    fun onDeleteClicked() {
        val id = state.value.txnId ?: return
        if (state.value.isSaving) return
        setState { copy(isSaving = true) }
        viewModelScope.launch {
            try {
                repository.deleteTxn(id)
                feedback.show("Transaction deleted from this device")
                sendEffect(FinanceTxnEditorEffect.NavigateBack)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                setState { copy(error = "Couldn't delete this transaction.") }
            } finally {
                setState { copy(isSaving = false) }
            }
        }
    }

    private suspend fun saveCategoryRuleIfNeeded(current: FinanceTxnEditorUiState, normalizedMerchant: String) {
        if (current.categoryEdited && normalizedMerchant.isNotBlank()) {
            repository.upsertCategoryRule(
                CategoryRule(
                    merchantNormalized = normalizedMerchant,
                    category = current.category,
                    source = CategorySource.USER,
                ),
            )
        }
    }

    private fun buildTxn(current: FinanceTxnEditorUiState, amountMinor: Long): Txn {
        val merchant = current.merchant.trim()
        val base = original ?: Txn(
            amountMinor = amountMinor,
            direction = current.direction,
            merchant = merchant,
            category = current.category,
            occurredAt = current.occurredAt,
        )
        return base.copy(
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

    private fun formatAmountText(amountMinor: Long): String =
        BigDecimal.valueOf(amountMinor, 2).stripTrailingZeros().toPlainString()
}
