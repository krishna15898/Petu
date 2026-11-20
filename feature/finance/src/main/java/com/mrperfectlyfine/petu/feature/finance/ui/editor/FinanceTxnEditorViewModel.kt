package com.mrperfectlyfine.petu.feature.finance.ui.editor

import com.mrperfectlyfine.petu.core.ai.task.LocalAiExecutionPolicy
import com.mrperfectlyfine.petu.core.ai.task.InvalidModelSelectionException
import com.mrperfectlyfine.petu.core.backup.BackupStateGate
import com.mrperfectlyfine.petu.core.backup.BackupStateException
import com.mrperfectlyfine.petu.feature.finance.domain.ai.FinanceTasks
import com.mrperfectlyfine.petu.feature.finance.domain.categories.SpendCategorySettings
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.mrperfectlyfine.petu.core.datastore.profile.LocalProfile
import com.mrperfectlyfine.petu.core.datastore.profile.ProfileStore
import com.mrperfectlyfine.petu.core.sharing.data.model.SavedPerson
import com.mrperfectlyfine.petu.core.sharing.domain.NearbySharingNetwork
import com.mrperfectlyfine.petu.core.ui.feedback.ActionFeedback
import com.mrperfectlyfine.petu.core.ui.mvi.PetuViewModel
import com.mrperfectlyfine.petu.feature.finance.data.model.*
import com.mrperfectlyfine.petu.feature.finance.domain.parsing.MerchantNormalizer
import com.mrperfectlyfine.petu.feature.finance.domain.async.FinanceLocalAiScheduler
import com.mrperfectlyfine.petu.feature.finance.domain.repository.FinanceRepository
import com.mrperfectlyfine.petu.feature.finance.domain.rules.AnalysisRuleRepository
import com.mrperfectlyfine.petu.feature.finance.domain.rules.AnalysisRulePreferences
import com.mrperfectlyfine.petu.feature.finance.domain.rules.AnalysisRules
import com.mrperfectlyfine.petu.feature.finance.domain.ingestion.RawMessage
import com.mrperfectlyfine.petu.feature.finance.domain.split.*
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID
import javax.inject.Inject

data class FinanceTxnEditorUiState(
    val txnId: Long? = null, val amountText: String = "", val direction: Direction = Direction.DEBIT,
    val merchant: String = "", val category: Category = Category.OTHER, val customCategory: String? = null,
    val accountId: Long? = null, val accounts: List<Account> = emptyList(), val occurredAt: Instant = Instant.now(),
    val isAddingCategory: Boolean = false,
    val recentCategoryLabels: List<String> = emptyList(), val availableCategoryLabels: List<String>? = null,
    val originalOccurredAtEpochMs: Long? = Instant.now().toEpochMilli(), val note: String = "",
    val isCreatingAccount: Boolean = false, val isLoaded: Boolean = false, val isDeleted: Boolean = false, val isSaving: Boolean = false, val needsReview: Boolean = false, val categoryEdited: Boolean = false,
    val source: TxnSource = TxnSource.MANUAL, val sourceApp: String? = null, val categorySource: CategorySource = CategorySource.USER,
    val rawMessageHash: String? = null, val sourceMessageBody: String? = null, val currency: String = "INR",
    val sourceCurrency: String? = null, val sourceAmountMinor: Long? = null,
    val profile: LocalProfile = LocalProfile(), val people: List<SavedPerson> = emptyList(), val onlineIds: Set<String> = emptySet(),
    val outbox: List<PendingSplit> = emptyList(), val splitInfo: SplitInfo? = null,
    val sharedRecord: Boolean = false, val legacyPlan: TxnSplitPlan? = null,
    val aiAnalysisStatus: String? = null, val aiModelId: String? = null, val aiJobId: String? = null,
    val aiAnalysisError: String? = null,
    val error: String? = null,
    val ruleProposal: AnalysisRule? = null,
    val isSavingRulePrompt: Boolean = false,
    val rulePromptError: String? = null,
    val analysisRuleJson: String? = null,
) {
    val isEditingExisting get() = txnId != null
    val isShared get() = sharedRecord || splitInfo != null
    val isIncomingShared get() = source == TxnSource.NEARBY_SPLIT
    val isOutgoingSplit get() = splitInfo != null && !isIncomingShared
    val parsedAmountMinor: Long? get() = runCatching {
        val value = amountText.trim()
        require(value.length in 1..24 && Regex("[0-9]+(?:\\.[0-9]{0,2})?").matches(value))
        BigDecimal(value).movePointRight(2).longValueExact().takeIf { it > 0 || (it == 0L && splitInfo != null) }
    }.getOrNull()
    val canSave get() =
        isLoaded &&
            !isDeleted &&
            !isSaving && !isAddingCategory &&
            ruleProposal == null &&
            (isIncomingShared || (merchant.isNotBlank() && parsedAmountMinor != null))
    val canSplit get() = canSave && !isShared && direction == Direction.DEBIT && source != TxnSource.NEARBY_SPLIT && currency == "INR"
    val canEditSplit get() = isOutgoingSplit && !isSaving && splitInfo?.senderDeviceId == profile.deviceId
    val selectedCategoryLabel: String get() = customCategory?.takeIf { it.isNotBlank() } ?: category.label
    val isAnalyzing get() = aiAnalysisStatus in setOf(FinanceLocalAiScheduler.STATUS_PENDING, FinanceLocalAiScheduler.STATUS_RUNNING)
    val reviewMessage: String? get() {
        if (isShared || aiAnalysisStatus != null) return null
        legacyPlan?.takeIf { it.isSplit }?.let { plan ->
            return "Previously recorded plan: You ${plan.selfPercent}% · ${plan.peers.joinToString { "${it.displayName} ${it.percent}%" }}. " +
                "This older plan was not sent. Choose saved people to create a delivered split."
        }
        if (!needsReview) return null
        val issues = buildList {
            if (parsedAmountMinor == null) add("amount")
            if (merchant.isBlank()) add("title")
            if (category == Category.OTHER && customCategory.isNullOrBlank() && !categoryEdited) add("category")
            if (accounts.isNotEmpty() && accountId == null) add("account")
        }
        return if (issues.isEmpty()) "Please review this automatically captured transaction."
            else "Couldn't confidently read: ${issues.joinToString(", ")}. Review these fields before saving."
    }
}

/** Follow saved analysis results while keeping anything the user has started editing. */
internal fun FinanceTxnEditorUiState.withAnalysisUpdate(previous: Txn, latest: Txn): FinanceTxnEditorUiState {
    val categoryUntouched = !categoryEdited && category == previous.category && customCategory == previous.customCategory
    val amountUntouched = parsedAmountMinor == previous.amountMinor ||
        amountText == BigDecimal.valueOf(previous.amountMinor, 2).stripTrailingZeros().toPlainString()
    return copy(
        amountText = if (amountUntouched) BigDecimal.valueOf(latest.amountMinor, 2).stripTrailingZeros().toPlainString() else amountText,
        merchant = if (merchant == previous.merchant) latest.merchant else merchant,
        direction = if (direction == previous.direction) latest.direction else direction,
        category = if (categoryUntouched) latest.category else category,
        customCategory = if (categoryUntouched) latest.customCategory else customCategory,
        categorySource = if (categoryUntouched) latest.categorySource else categorySource,
        sourceCurrency = if (amountUntouched) latest.sourceCurrency else sourceCurrency,
        sourceAmountMinor = if (amountUntouched) latest.sourceAmountMinor else sourceAmountMinor,
        needsReview = latest.needsReview,
        aiAnalysisStatus = latest.aiAnalysisStatus, aiModelId = latest.aiModelId,
        aiJobId = latest.aiJobId, aiAnalysisError = latest.aiAnalysisError,
        analysisRuleJson = latest.analysisRuleJson,
    )
}
sealed interface FinanceTxnEditorEffect {
    data object NavigateBack : FinanceTxnEditorEffect
    data object ReviewRule : FinanceTxnEditorEffect
}
private data class SharingSnapshot(val profile: LocalProfile, val people: List<SavedPerson>, val outbox: List<PendingSplit>)

@HiltViewModel
class FinanceTxnEditorViewModel @Inject constructor(
    private val repository: FinanceRepository, private val feedback: ActionFeedback,
    private val network: NearbySharingNetwork, private val sharing: SharingRepository,
    private val profiles: ProfileStore, private val localAiScheduler: FinanceLocalAiScheduler,
    private val aiPolicy: LocalAiExecutionPolicy,
    private val analysisRules: AnalysisRuleRepository,
    private val categories: SpendCategorySettings,
    private val rulePreferences: AnalysisRulePreferences,
    private val backupGate: BackupStateGate,
    savedStateHandle: SavedStateHandle,
) : PetuViewModel<FinanceTxnEditorUiState, FinanceTxnEditorEffect>(FinanceTxnEditorUiState()) {
    private val operationId = savedStateHandle.get<String>("split.operationId") ?: UUID.randomUUID().toString().also {
        savedStateHandle["split.operationId"] = it
    }
    private var original: Txn? = null
    private var loading = false
    init {
        viewModelScope.launch {
            profiles.ensureDeviceId()
            combine(profiles.profile, sharing.people, sharing.outbox, ::SharingSnapshot).collect { data ->
                setState { copy(profile = data.profile, people = data.people, outbox = data.outbox) }
            }
        }
        viewModelScope.launch { network.nearbyPeers.collect { peers -> setState { copy(onlineIds = peers.map { it.id }.toSet()) } } }
        viewModelScope.launch {
            combine(repository.getAllTxns(), categories.preferences) { txns, choices ->
                val labels = choices.visibleLabels(txns.mapNotNullTo(mutableSetOf()) { it.customCategory })
                val recent = recentCategoryLabels(txns, labels)
                labels to recent
            }.collect { (labels, recent) ->
                setState { copy(availableCategoryLabels = labels, recentCategoryLabels = recent) }
            }
        }
    }
    fun load(txnId: Long?) {
        if (state.value.isLoaded || loading) return
        loading = true
        viewModelScope.launch {
            try {
                val allAccounts = repository.getAllAccounts().first()
                // Recover a manual split committed before a process death/navigation acknowledgement.
                val existing = if (txnId != null) repository.getTxnById(txnId) else sharing.findSplit(operationId)
                if (txnId != null && existing == null) {
                    setState { copy(txnId = txnId, isLoaded = true, isDeleted = true,
                        error = "This transaction was deleted from this device.") }
                    return@launch
                }
                // Keep the existing assignment visible without offering unrelated
                // archived accounts when adding or editing a spend.
                val accounts = allAccounts.filter { !it.isArchived || it.id == existing?.accountId }
                val raw = existing?.rawMessageHash?.let { repository.getRawMessageByHash(it) }
                original = existing?.copy(
                    sourceId = existing.sourceId ?: raw?.sourceId,
                    sourceSender = existing.sourceSender ?: raw?.sender,
                )
                if (existing == null) setState { copy(accounts = accounts, accountId = accounts.firstOrNull()?.id, isLoaded = true) }
                else setState { copy(txnId = existing.id, amountText = BigDecimal.valueOf(existing.amountMinor, 2).stripTrailingZeros().toPlainString(),
                    direction = existing.direction, merchant = existing.merchant, category = existing.category,
                    customCategory = existing.customCategory, accountId = existing.accountId,
                    accounts = accounts, occurredAt = existing.occurredAt,
                    originalOccurredAtEpochMs = existing.originalOccurredAtEpochMs ?: existing.occurredAt.toEpochMilli(),
                    note = existing.note.orEmpty(), isLoaded = true,
                    needsReview = existing.needsReview, source = existing.source, sourceApp = existing.sourceApp,
                    categorySource = existing.categorySource, rawMessageHash = existing.rawMessageHash,
                    sourceMessageBody = existing.sourceMessageBody, currency = existing.currency,
                    sourceCurrency = existing.sourceCurrency, sourceAmountMinor = existing.sourceAmountMinor,
                    sharedRecord = existing.splitGroupId != null, splitInfo = existing.splitInfoOrNull(),
                    legacyPlan = TxnSplitCodec.decode(existing.splitPlanJson),
                    aiAnalysisStatus = existing.aiAnalysisStatus, aiModelId = existing.aiModelId,
                    aiJobId = existing.aiJobId, aiAnalysisError = existing.aiAnalysisError,
                    analysisRuleJson = existing.analysisRuleJson) }
                if (existing != null) observeAnalysis(existing.id)
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) { setState { copy(error = "Couldn't load this transaction. Go back and try again.") } }
            finally { loading = false }
        }
    }
    private fun observeAnalysis(id: Long) {
        viewModelScope.launch {
            repository.getAllTxns().map { txns -> txns.firstOrNull { it.id == id } }
                .distinctUntilChanged().collect { latest ->
                    val previous = original ?: return@collect
                    if (latest == null || latest == previous || state.value.isSaving) return@collect
                    setState { withAnalysisUpdate(previous, latest) }
                    original = latest.copy(sourceId = latest.sourceId ?: previous.sourceId, sourceSender = latest.sourceSender ?: previous.sourceSender)
                }
        }
    }
    // Money allocation becomes an immutable ledger operation once a transaction is
    // split. The sender may still edit local transaction metadata; the recipient's
    // imported transaction remains read-only apart from its private note.
    fun onAmountChanged(text: String) = setState {
        if (isShared || isSaving) this else copy(amountText = text, error = null)
    }
    fun onDirectionSelected(value: Direction) = setState {
        if (isShared || isSaving) this else copy(direction = value)
    }
    fun onMerchantChanged(value: String) = setState {
        if (isIncomingShared || isSaving) this else copy(merchant = value.take(120), error = null)
    }
    fun addCategory(label: String) {
        if (state.value.isIncomingShared || state.value.isSaving || state.value.isAddingCategory) return
        val generation = captureGeneration() ?: return
        setState { copy(isAddingCategory = true, error = null) }
        launchCommand(generation) {
            try {
                categories.setVisible(label, true)
                onCategorySelected(label)
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (error: BackupStateException) { setState { copy(error = error.message) } }
            catch (_: Exception) { setState { copy(error = "Couldn't add category. Try again.") } }
            finally { setState { copy(isAddingCategory = false) } }
        }
    }

    fun onCategorySelected(label: String) = setState {
        if (isIncomingShared || isSaving) this
        else {
            val cleaned = normalizeCustomCategoryLabel(label)
            val builtIn = builtInCategoryForLabel(cleaned)
            if (builtIn != null) {
                copy(
                    category = builtIn,
                    customCategory = null,
                    categorySource = CategorySource.USER,
                    categoryEdited = true,
                )
            } else if (cleaned.isNotBlank()) {
                copy(
                    category = Category.OTHER,
                    customCategory = cleaned,
                    categorySource = CategorySource.USER,
                    categoryEdited = true,
                )
            } else {
                this
            }
        }
    }
    fun createAccount(name: String, type: AccountType, onCreated: () -> Unit) {
        val clean = name.trim().take(80)
        if (clean.isBlank() || state.value.isCreatingAccount || state.value.isIncomingShared) return
        val generation = captureGeneration() ?: return
        setState { copy(isCreatingAccount = true, error = null) }
        launchCommand(generation) {
            try {
                val account = Account(name = clean, type = type)
                val id = repository.upsertAccount(account)
                setState { copy(accounts = (accounts + account.copy(id = id)).sortedBy { it.name.lowercase() }, accountId = id) }
                onCreated()
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (error: BackupStateException) { setState { copy(error = error.message) } }
            catch (_: Exception) { setState { copy(error = "Couldn't create account.") } }
            finally { setState { copy(isCreatingAccount = false) } }
        }
    }

    fun onAccountSelected(value: Long?) = setState {
        if (isIncomingShared || isSaving) this else copy(accountId = value)
    }
    fun onNoteChanged(value: String) = setState { if (isSaving) this else copy(note = value.take(1000)) }
    fun onDateSelected(date: LocalDate) = setState {
        if (isIncomingShared || isSaving) this else {
            val zone = ZoneId.systemDefault()
            copy(occurredAt = date.atTime(occurredAt.atZone(zone).toLocalTime()).atZone(zone).toInstant())
        }
    }
    fun startSplitDiscovery() = network.startDiscovery()
    fun stopSplitDiscovery() = network.stopDiscovery()

    private fun captureGeneration(): Long? = try {
        backupGate.captureCommandGeneration()
    } catch (error: BackupStateException) {
        setState { copy(error = error.message) }
        null
    }

    private fun launchCommand(generation: Long, block: suspend () -> Unit) = viewModelScope.launch {
        backupGate.withCommandGeneration(generation) { block() }
    }

    fun onSave() {
        val current = state.value
        if (!current.canSave) return
        val generation = captureGeneration() ?: return
        setState { copy(isSaving = true, error = null) }
        launchCommand(generation) {
            try {
                var proposal: AnalysisRule? = null
                if (current.isIncomingShared) {
                    val latest = checkNotNull(repository.getTxnById(checkNotNull(current.txnId)))
                    repository.upsertTxn(latest.copy(note = current.note.trim().ifEmpty { null }))
                } else {
                    val txn = buildTxn(current)
                    repository.upsertTxn(txn)
                    if (current.isOutgoingSplit) {
                        sharing.refreshPendingSplitMetadata(txn)
                    }
                    val before = original
                    if (before != null && !current.isShared && !before.sourceMessageBody.isNullOrBlank()) {
                        try {
                            if (rulePreferences.showCorrectionPrompt.first()) {
                                val message = RawMessage(
                                    sourceId = before.sourceId.orEmpty(), sender = before.sourceSender.orEmpty(),
                                    body = checkNotNull(before.sourceMessageBody), postedAt = before.occurredAt,
                                )
                                val owner = AnalysisRules.correctionOwner(before, txn)
                                val currentOwner = owner?.let { analysisRules.get(it.id) }
                                proposal = AnalysisRules.propose(before, txn, message, currentOwner)
                            }
                        } catch (cancelled: CancellationException) { throw cancelled }
                        catch (changed: BackupStateException) { throw changed }
                        catch (_: Exception) { feedback.show("Spend saved. Couldn't suggest a rule this time.") }
                    }
                }
                feedback.show(
                    if (current.isIncomingShared) "Private note saved"
                    else if (current.isEditingExisting) "Transaction saved"
                    else "Transaction added",
                )
                if (proposal != null) setState { copy(ruleProposal = proposal) }
                else sendEffect(FinanceTxnEditorEffect.NavigateBack)
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (error: BackupStateException) { setState { copy(error = error.message) } }
            catch (_: Exception) { setState { copy(error = "Couldn't save this transaction. Please try again.") } }
            finally { setState { copy(isSaving = false) } }
        }
    }
    fun onSplitConfirmed(
        recipientIds: List<String>,
        percentages: List<Int>?,
        amountsMinor: List<Long>?,
    ) {
        val current = state.value
        if (!current.canSplit || recipientIds.isEmpty()) return
        val generation = captureGeneration() ?: return
        setState { copy(isSaving = true, error = null) }
        launchCommand(generation) {
            try {
                val txn = buildTxn(current)
                sharing.queueSplit(
                    input = txn,
                    recipientIds = recipientIds,
                    customPercents = percentages,
                    customAmountsMinor = amountsMinor,
                    operationId = operationId,
                )
                network.wakePending()
                feedback.show("Split saved · your share is recorded and delivery is queued")
                sendEffect(FinanceTxnEditorEffect.NavigateBack)
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (error: BackupStateException) { setState { copy(error = error.message) } }
            catch (_: Exception) { setState { copy(error = "Couldn't save this split. Check the people and shares, then retry.") } }
            finally { setState { copy(isSaving = false) } }
        }
    }
    fun onEditSplitConfirmed(percentages: List<Int>?, amountsMinor: List<Long>?, includedIds: Set<String>? = null, participantIds: List<String>? = null) {
        val current = state.value
        if (!current.canEditSplit) return
        val generation = captureGeneration() ?: return
        setState { copy(isSaving = true, error = null) }
        launchCommand(generation) {
            try {
                val txn = buildTxn(current)
                val result = sharing.editSplit(
                    input = txn,
                    customPercents = percentages,
                    customAmountsMinor = amountsMinor,
                    includedParticipantIds = includedIds,
                    participantIds = participantIds,
                )
                network.wakePending()
                val latest = checkNotNull(repository.getTxnById(result.txnId))
                original = latest
                setState {
                    copy(
                        amountText = BigDecimal.valueOf(latest.amountMinor, 2).stripTrailingZeros().toPlainString(),
                        splitInfo = latest.splitInfoOrNull(),
                        originalOccurredAtEpochMs = latest.originalOccurredAtEpochMs,
                        isSaving = false,
                    )
                }
                feedback.show("Split updated · changes are queued for the other device")
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: BackupStateException) {
                setState { copy(isSaving = false, error = error.message) }
            } catch (e: Exception) {
                setState {
                    copy(
                        isSaving = false,
                        error = if (e.message == "Split is unchanged.") "The split is unchanged."
                        else "Couldn't update this split. Please try again.",
                    )
                }
            }
        }
    }

    fun onRetryLocalAnalysis() {
        val id = state.value.txnId ?: return
        if (state.value.isSaving) return
        val generation = captureGeneration() ?: return
        setState { copy(isSaving = true, error = null) }
        launchCommand(generation) {
            try {
                val latest = repository.getTxnById(id) ?: return@launchCommand
                if (latest.sourceMessageBody.isNullOrBlank()) return@launchCommand
                val modelId = aiPolicy.readyModelId(FinanceTasks.extractTitle)
                if (modelId == null) {
                    feedback.show("Download the selected local model before retrying")
                    return@launchCommand
                }
                val jobId = localAiScheduler.newJobId()
                backupGate.withStableState {
                    repository.upsertTxn(latest.copy(
                        aiAnalysisStatus = FinanceLocalAiScheduler.STATUS_PENDING,
                        aiModelId = modelId, aiJobId = jobId, aiAnalysisError = null,
                    ))
                    localAiScheduler.enqueue(id, jobId)
                }
                setState { copy(
                    aiAnalysisStatus = FinanceLocalAiScheduler.STATUS_PENDING,
                    aiModelId = modelId, aiJobId = jobId, aiAnalysisError = null,
                ) }
                feedback.show("Transaction analysis queued")
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (error: BackupStateException) { setState { copy(error = error.message) } }
            catch (error: InvalidModelSelectionException) { setState { copy(error = error.message) } }
            finally { setState { copy(isSaving = false) } }
        }
    }

    fun onDeleteClicked() {
        val id = state.value.txnId ?: return
        if (state.value.isSaving || state.value.isDeleted) return
        val generation = captureGeneration() ?: return
        setState { copy(isSaving = true) }
        launchCommand(generation) {
            try { repository.deleteTxn(id); feedback.show("Transaction deleted from this device"); sendEffect(FinanceTxnEditorEffect.NavigateBack) }
            catch (cancelled: CancellationException) { throw cancelled }
            catch (error: BackupStateException) { setState { copy(error = error.message) } }
            catch (_: Exception) { setState { copy(error = "Couldn't delete this transaction.") } }
            finally { setState { copy(isSaving = false) } }
        }
    }
    fun onRulePromptChoice(dontShowAgain: Boolean, reviewRule: Boolean) {
        if (state.value.ruleProposal == null || state.value.isSavingRulePrompt) return
        if (!dontShowAgain) {
            completeRulePromptChoice(reviewRule)
            return
        }
        val generation = try { backupGate.captureCommandGeneration() }
        catch (error: BackupStateException) {
            setState { copy(rulePromptError = error.message) }
            return
        }
        setState { copy(isSavingRulePrompt = true, rulePromptError = null) }
        launchCommand(generation) {
            try {
                rulePreferences.setShowCorrectionPrompt(false)
                completeRulePromptChoice(reviewRule)
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (error: BackupStateException) { setState { copy(rulePromptError = error.message) } }
            catch (_: Exception) {
                setState { copy(rulePromptError = "Your spend is saved, but we couldn't remember this choice. Try again.") }
            } finally { setState { copy(isSavingRulePrompt = false) } }
        }
    }

    private fun completeRulePromptChoice(reviewRule: Boolean) {
        if (reviewRule) {
            setState { copy(rulePromptError = null) }
            sendEffect(FinanceTxnEditorEffect.ReviewRule)
        } else finishRuleReview()
    }

    fun finishRuleReview() {
        setState { copy(ruleProposal = null, rulePromptError = null) }
        sendEffect(FinanceTxnEditorEffect.NavigateBack)
    }
    private fun buildTxn(current: FinanceTxnEditorUiState): Txn {
        val amount = checkNotNull(current.parsedAmountMinor)
        val merchant = current.merchant.trim()
        return (original ?: Txn(amountMinor = amount, direction = current.direction, merchant = merchant,
            category = current.category, occurredAt = current.occurredAt)).copy(
            id = current.txnId ?: 0, accountId = current.accountId, amountMinor = amount, direction = current.direction,
            merchant = merchant, merchantNormalized = original?.merchantNormalized?.takeIf {
                original?.sourceMessageBody != null && it.isNotBlank()
            } ?: MerchantNormalizer.normalize(merchant), category = current.category,
            customCategory = current.customCategory?.let(::normalizeCustomCategoryLabel)?.takeIf { it.isNotBlank() },
            categoryUsedAtEpochMs = if (current.categoryEdited || original == null) Instant.now().toEpochMilli()
                else original?.categoryUsedAtEpochMs,
            categorySource = current.categorySource, occurredAt = current.occurredAt,
            originalOccurredAtEpochMs = original?.originalOccurredAtEpochMs
                ?: current.originalOccurredAtEpochMs
                ?: current.occurredAt.toEpochMilli(),
            note = current.note.trim().ifEmpty { null },
            source = current.source, sourceApp = current.sourceApp, rawMessageHash = current.rawMessageHash,
            sourceMessageBody = current.sourceMessageBody, needsReview = false,
            aiAnalysisStatus = null, aiModelId = null, aiJobId = null, aiAnalysisError = null)
    }
}
