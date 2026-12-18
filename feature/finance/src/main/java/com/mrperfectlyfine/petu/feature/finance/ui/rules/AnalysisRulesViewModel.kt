package com.mrperfectlyfine.petu.feature.finance.ui.rules

import androidx.lifecycle.viewModelScope
import com.mrperfectlyfine.petu.core.ui.mvi.PetuViewModel
import com.mrperfectlyfine.petu.feature.finance.data.db.FinanceDatabase
import com.mrperfectlyfine.petu.feature.finance.data.model.AnalysisRule
import com.mrperfectlyfine.petu.feature.finance.data.model.AnalysisRulePreview
import com.mrperfectlyfine.petu.feature.finance.data.model.AnalysisRuleVersion
import com.mrperfectlyfine.petu.feature.finance.domain.rules.AnalysisRulePreviewScheduler
import com.mrperfectlyfine.petu.feature.finance.domain.rules.AnalysisRuleRepository
import com.mrperfectlyfine.petu.feature.finance.domain.rules.AnalysisRules
import com.mrperfectlyfine.petu.feature.finance.domain.rules.RuleMessageRepository
import com.mrperfectlyfine.petu.feature.finance.data.db.RuleMessageSource
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import com.mrperfectlyfine.petu.core.backup.BackupStateGate
import com.mrperfectlyfine.petu.core.backup.BackupStateException
import java.util.UUID
import javax.inject.Inject

data class AnalysisRulesState(
    val accounts: List<com.mrperfectlyfine.petu.feature.finance.data.model.Account> = emptyList(),
    val rules: List<AnalysisRule> = emptyList(),
    val appliedRules: List<AnalysisRule> = emptyList(),
    val draft: AnalysisRule? = null,
    val previousPrompt: String? = null,
    val versions: List<AnalysisRuleVersion> = emptyList(),
    val preview: AnalysisRulePreview? = null,
    val isSaving: Boolean = false,
    val isPreparingTransactionDraft: Boolean = false,
    val isTesting: Boolean = false,
    val error: String? = null,
    val messagePicker: RuleMessagePickerState = RuleMessagePickerState(),
)

data class RuleMessagePickerState(
    val isOpen: Boolean = false,
    val query: String = "",
    val messages: List<RuleMessageSource> = emptyList(),
    val isLoading: Boolean = false,
    val hasMore: Boolean = true,
    val isSelecting: Boolean = false,
    val error: String? = null,
    val selectionError: String? = null,
)

sealed interface AnalysisRulesEffect { data object Saved : AnalysisRulesEffect }

@HiltViewModel
class AnalysisRulesViewModel @Inject constructor(
    private val repository: AnalysisRuleRepository,
    private val db: FinanceDatabase,
    private val previews: AnalysisRulePreviewScheduler,
    private val backupGate: BackupStateGate,
    private val messages: RuleMessageRepository,
) : PetuViewModel<AnalysisRulesState, AnalysisRulesEffect>(AnalysisRulesState()) {
    private var previewObserver: Job? = null
    private var openedPreviewId: String? = null
    private var messageJob: Job? = null
    private var messageRequest = 0L
    private var messageGeneration: Long? = null

    init {
        viewModelScope.launch { db.accountDao().observeAll().collect { setState { copy(accounts = it) } } }
        viewModelScope.launch { repository.rules.collect { setState { copy(rules = it) } } }
    }

    fun open(rule: AnalysisRule) {
        closeMessagePicker()
        previewObserver?.cancel()
        setState { copy(draft = AnalysisRules.forEditor(rule), previousPrompt = null, versions = emptyList(), preview = null, isTesting = false, error = null) }
        viewModelScope.launch {
            try {
                val existing = repository.get(rule.id)
                val history = repository.versions(rule.id)
                if (state.value.draft?.id == rule.id) setState {
                    copy(previousPrompt = existing?.prompt?.takeIf { it != rule.prompt }, versions = history)
                }
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (error: BackupStateException) { setState { copy(error = error.message) } }
        }
    }

    fun openApplied(txnId: Long, ruleId: String?) {
        viewModelScope.launch {
            try {
                val snapshots = AnalysisRules.decodeAll(db.txnDao().getById(txnId)?.analysisRuleJson)
                    .filter { ruleId == null || it.id == ruleId }
                setState { copy(appliedRules = snapshots, error = if (snapshots.isEmpty()) "This spend's saved analysis rule is unavailable." else null) }
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) { setState { copy(error = "Couldn't open the saved rule. Please try again.") } }
        }
    }

    fun closeApplied() = setState { copy(appliedRules = emptyList()) }

    fun create() = open(AnalysisRule(
        id = UUID.randomUUID().toString(), name = "", matchText = "", fields = AnalysisRules.availableFields.joinToString(","),
        prompt = "${AnalysisRules.promptIntroduction}\nCategory: Other\nDirection: DEBIT",
        exampleMessage = "",
    ))

    fun createFromTransaction(txnId: Long) {
        val current = state.value
        if (current.isPreparingTransactionDraft || current.isSaving || current.draft != null) return
        val generation = captureGeneration() ?: return
        setState { copy(isPreparingTransactionDraft = true, error = null) }
        viewModelScope.launch {
            try {
                val draft = backupGate.withStableState(generation) {
                    val txn = requireNotNull(db.txnDao().getById(txnId)) { "This transaction is no longer available." }
                    AnalysisRules.draftFromTransaction(txn)
                }
                open(draft)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: BackupStateException) {
                setState { copy(error = error.message) }
            } catch (error: IllegalArgumentException) {
                setState { copy(error = error.message) }
            } catch (_: Exception) {
                setState { copy(error = "Couldn't create a rule from this transaction. Try again.") }
            } finally {
                setState { copy(isPreparingTransactionDraft = false) }
            }
        }
    }

    fun chooseMessage() {
        if (state.value.isSaving || state.value.draft != null) return
        messageGeneration = captureGeneration() ?: return
        closeMessagePicker()
        setState { copy(messagePicker = RuleMessagePickerState(isOpen = true)) }
        loadMessages()
    }

    fun closeMessagePicker() {
        messageRequest++
        messageJob?.cancel()
        setState { copy(messagePicker = RuleMessagePickerState()) }
    }

    fun changeMessageQuery(value: String) {
        val current = state.value.messagePicker
        val query = value.take(200)
        if (!current.isOpen || current.isSelecting || query == current.query) return
        messageRequest++
        messageJob?.cancel()
        setState { copy(messagePicker = RuleMessagePickerState(isOpen = true, query = query)) }
        loadMessages()
    }

    fun loadMoreMessages() {
        if (state.value.messagePicker.error == null) loadMessages()
    }

    fun retryMessages() { loadMessages() }

    private fun loadMessages() {
        val current = state.value.messagePicker
        val generation = messageGeneration ?: return
        if (!current.isOpen || current.isLoading || current.isSelecting || !current.hasMore) return
        val request = ++messageRequest
        setState { copy(messagePicker = messagePicker.copy(isLoading = true, error = null)) }
        messageJob = viewModelScope.launch {
            try {
                val page = messages.page(current.query, current.messages.lastOrNull(), generation)
                if (request != messageRequest) return@launch
                setState { copy(messagePicker = messagePicker.copy(
                    messages = (current.messages + page).distinctBy { it.sourceKind to it.rowId },
                    hasMore = page.size == RuleMessageRepository.PAGE_SIZE,
                )) }
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (error: BackupStateException) {
                if (request == messageRequest) setState { copy(messagePicker = messagePicker.copy(error = error.message)) }
            } catch (_: Exception) {
                if (request == messageRequest) setState { copy(messagePicker = messagePicker.copy(error = "Couldn't load messages. Try again.")) }
            } finally {
                if (request == messageRequest) setState { copy(messagePicker = messagePicker.copy(isLoading = false)) }
            }
        }
    }

    fun useMessage(source: RuleMessageSource) {
        val current = state.value.messagePicker
        val generation = messageGeneration ?: return
        if (!current.isOpen || current.isSelecting) return
        messageJob?.cancel()
        val request = ++messageRequest
        setState { copy(messagePicker = messagePicker.copy(isSelecting = true, isLoading = false, selectionError = null)) }
        messageJob = viewModelScope.launch {
            try {
                val draft = messages.draft(source, generation)
                if (request == messageRequest) {
                    messageJob = null
                    open(draft)
                }
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (error: BackupStateException) {
                if (request == messageRequest) setState { copy(messagePicker = messagePicker.copy(selectionError = error.message)) }
            } catch (error: IllegalArgumentException) {
                if (request == messageRequest) setState { copy(messagePicker = messagePicker.copy(selectionError = error.message)) }
            } catch (_: Exception) {
                if (request == messageRequest) setState { copy(messagePicker = messagePicker.copy(selectionError = "Couldn't use this message. Choose another message or create a blank rule.")) }
            } finally {
                if (request == messageRequest) setState { copy(messagePicker = messagePicker.copy(isSelecting = false)) }
            }
        }
    }

    /** Reattach to the persisted draft/job after a notification tap or process recreation. */
    fun openPreview(id: String) {
        if (openedPreviewId == id) return
        openedPreviewId = id
        val previousDraft = state.value.draft
        viewModelScope.launch {
            try {
                val preview = db.analysisRuleDao().getPreview(id)
                if (openedPreviewId != id || state.value.draft != previousDraft) return@launch
                val rule = preview?.ruleJson?.let(AnalysisRules::decode)
                if (rule == null) {
                    setState { copy(error = "This preview is no longer available. Open a rule and test it again.") }
                    return@launch
                }
                open(rule)
                observePreview(id, AnalysisRules.forEditor(rule))
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) { setState { copy(error = "Couldn't open this preview. Please try again.") } }
        }
    }

    private fun observePreview(id: String, draft: AnalysisRule) {
        previewObserver?.cancel()
        previewObserver = viewModelScope.launch {
            db.analysisRuleDao().observePreview(id).collect { preview ->
                if (state.value.draft == draft) setState {
                    copy(preview = preview, isTesting = preview?.status in setOf("PENDING", "RUNNING"))
                }
            }
        }
    }

    fun change(update: (AnalysisRule) -> AnalysisRule) {
        if (state.value.isSaving) return
        previewObserver?.cancel()
        setState { copy(draft = draft?.let(update), preview = null, isTesting = false, error = null) }
    }

    fun restore(version: AnalysisRuleVersion) {
        val current = state.value.draft ?: return
        val snapshot = AnalysisRules.decode(version.snapshotJson) ?: return
        change { AnalysisRules.forEditor(snapshot).copy(revision = current.revision, createdAtEpochMs = current.createdAtEpochMs) }
    }

    fun close() {
        previewObserver?.cancel()
        setState { copy(draft = null, preview = null, isTesting = false, error = null) }
    }

    private fun captureGeneration(): Long? = try {
        backupGate.captureCommandGeneration()
    } catch (error: BackupStateException) {
        setState { copy(error = error.message) }
        null
    }

    fun save() {
        val draft = state.value.draft ?: return
        if (state.value.isSaving) return
        val generation = captureGeneration() ?: return
        setState { copy(isSaving = true, error = null) }
        viewModelScope.launch {
            try {
                backupGate.withStableState(generation) { repository.save(draft) }
                close()
                sendEffect(AnalysisRulesEffect.Saved)
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (error: BackupStateException) { setState { copy(isTesting = false, error = error.message) } }
            catch (e: IllegalArgumentException) { setState { copy(error = e.message) } }
            catch (_: Exception) { setState { copy(error = "Couldn't save this rule. Please try again.") } }
            finally { setState { copy(isSaving = false) } }
        }
    }

    fun toggle(rule: AnalysisRule) {
        val generation = captureGeneration() ?: return
        viewModelScope.launch {
            try { backupGate.withStableState(generation) { repository.save(rule.copy(enabled = !rule.enabled)) } }
            catch (cancelled: CancellationException) { throw cancelled }
            catch (error: BackupStateException) { setState { copy(error = error.message) } }
            catch (e: Exception) { setState { copy(error = e.message ?: "Couldn't update this rule.") } }
        }
    }

    fun delete(rule: AnalysisRule) {
        val generation = captureGeneration() ?: return
        viewModelScope.launch {
            try { backupGate.withStableState(generation) { repository.delete(rule.id) } }
            catch (cancelled: CancellationException) { throw cancelled }
            catch (error: BackupStateException) { setState { copy(error = error.message) } }
            catch (_: Exception) { setState { copy(error = "Couldn't delete this rule.") } }
        }
    }

    fun test() {
        val draft = state.value.draft ?: return
        if (state.value.isTesting) return
        val generation = captureGeneration() ?: return
        setState { copy(isTesting = true, preview = null, error = null) }
        viewModelScope.launch {
            try {
                val id = backupGate.withCommandGeneration(generation) { previews.enqueue(draft) }
                if (state.value.draft != draft) return@launch
                observePreview(id, draft)
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (error: BackupStateException) { setState { copy(isTesting = false, error = error.message) } }
            catch (e: IllegalArgumentException) { setState { copy(isTesting = false, error = e.message) } }
            catch (_: Exception) { setState { copy(isTesting = false, error = "Couldn't start the preview. Please try again.") } }
        }
    }
}
