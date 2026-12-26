package com.mrperfectlyfine.petu.feature.finance.ui.rules

import android.os.Looper
import com.mrperfectlyfine.petu.core.backup.BackupStateGate
import org.robolectric.RuntimeEnvironment
import androidx.lifecycle.ViewModelStore
import com.mrperfectlyfine.petu.feature.finance.data.db.AnalysisRuleDao
import com.mrperfectlyfine.petu.feature.finance.data.db.AccountDao
import com.mrperfectlyfine.petu.feature.finance.data.db.FinanceDatabase
import com.mrperfectlyfine.petu.feature.finance.data.model.AnalysisRule
import com.mrperfectlyfine.petu.feature.finance.data.model.AnalysisRulePreview
import com.mrperfectlyfine.petu.feature.finance.domain.rules.AnalysisRulePreviewScheduler
import com.mrperfectlyfine.petu.feature.finance.domain.rules.AnalysisRuleRepository
import com.mrperfectlyfine.petu.feature.finance.domain.rules.AnalysisRules
import com.mrperfectlyfine.petu.feature.finance.domain.rules.RuleMessageRepository
import com.mrperfectlyfine.petu.feature.finance.data.db.RuleMessageSource
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.any
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], manifest = Config.NONE)
class AnalysisRulesViewModelTest {
    private val rule = AnalysisRule(
        id = "rule", name = "Swiggy", matchText = "Paid INR {number} to SWIGGY.",
        fields = "category", prompt = "Category: FOOD_DELIVERY", exampleMessage = "Paid INR 420 to SWIGGY.",
        revision = 3,
    )
    private val pending = AnalysisRulePreview(
        id = "preview", ruleJson = AnalysisRules.encode(rule), modelId = "selected-model", postedAtEpochMs = 0,
    )
    private val persisted = MutableStateFlow<AnalysisRulePreview?>(pending)
    private val repository = mock<AnalysisRuleRepository>()
    private val db = mock<FinanceDatabase>()
    private val dao = mock<AnalysisRuleDao>()
    private val accounts = mock<AccountDao>()
    private val scheduler = mock<AnalysisRulePreviewScheduler>()
    private val messages = mock<RuleMessageRepository>()
    private val store = ViewModelStore()

    private fun model() = runBlocking {
        whenever(repository.rules).thenReturn(flowOf(emptyList()))
        whenever(repository.get(rule.id)).thenReturn(rule.copy(prompt = "Category: Current preference", revision = 4))
        whenever(repository.versions(any())).thenReturn(emptyList())
        whenever(db.analysisRuleDao()).thenReturn(dao)
        whenever(db.accountDao()).thenReturn(accounts)
        whenever(accounts.observeAll()).thenReturn(flowOf(emptyList()))
        whenever(dao.getPreview(pending.id)).thenAnswer { persisted.value }
        whenever(dao.observePreview(pending.id)).thenReturn(persisted)
        AnalysisRulesViewModel(repository, db, scheduler, BackupStateGate(RuntimeEnvironment.getApplication()), messages).also { store.put("rules", it); idle() }
    }

    private fun idle() = shadowOf(Looper.getMainLooper()).idle()
    @After fun close() = store.clear()

    private fun source(id: Long) = RuleMessageSource(0, id, id, "notification", "bank", "Messages",
        "Paid INR 420 to SWIGGY.", 23, null)

    @Test fun pickerPagesAndSearchesWithoutCreatingSpendsRulesOrAnalysisJobs() = runBlocking {
        whenever(messages.page(org.mockito.kotlin.eq(""), org.mockito.kotlin.isNull(), any()))
            .thenReturn((60L downTo 31).map(::source))
        whenever(messages.page(org.mockito.kotlin.eq(""), org.mockito.kotlin.eq(source(31)), any()))
            .thenReturn(listOf(source(30)))
        whenever(messages.page(org.mockito.kotlin.eq("salary"), org.mockito.kotlin.isNull(), any()))
            .thenReturn(listOf(source(9)))
        val vm = model(); vm.chooseMessage(); idle()
        assertTrue(vm.state.value.messagePicker.isOpen)
        assertEquals(30, vm.state.value.messagePicker.messages.size)
        vm.loadMoreMessages(); idle()
        assertEquals(31, vm.state.value.messagePicker.messages.size)
        assertFalse(vm.state.value.messagePicker.hasMore)
        vm.changeMessageQuery("salary"); idle()
        assertEquals(listOf(source(9)), vm.state.value.messagePicker.messages)
        assertNull(vm.state.value.draft)
        verify(repository, never()).save(any())
        verify(scheduler, never()).enqueue(any())
        Unit
    }

    @Test fun selectingMessageOnlyOpensEditableDraftAndBlankOptionRemainsAvailable() = runBlocking {
        whenever(messages.page(any(), org.mockito.kotlin.anyOrNull(), any())).thenReturn(listOf(source(1)))
        val draft = rule.copy(id = "new-message-rule", revision = 0)
        whenever(messages.draft(org.mockito.kotlin.eq(source(1)), any())).thenReturn(draft)
        val vm = model(); vm.chooseMessage(); idle(); vm.useMessage(source(1)); idle()
        assertEquals(AnalysisRules.forEditor(draft), vm.state.value.draft)
        assertFalse(vm.state.value.messagePicker.isOpen)
        vm.change { it.copy(name = "My title", prompt = "My own instructions") }
        vm.chooseMessage() // Never replace an existing edited draft behind the picker.
        assertFalse(vm.state.value.messagePicker.isOpen)
        assertEquals("My own instructions", vm.state.value.draft?.prompt)
        vm.close(); vm.chooseMessage(); idle(); vm.create(); idle()
        assertEquals("", vm.state.value.draft?.exampleMessage)
        assertFalse(vm.state.value.messagePicker.isOpen)
        verify(repository, never()).save(any())
        Unit
    }

    @Test fun messageLoadFailureWaitsForExplicitRetry() = runBlocking {
        org.mockito.kotlin.doAnswer { throw java.io.IOException("Synthetic storage error") }
            .whenever(messages).page(any(), org.mockito.kotlin.anyOrNull(), any())
        val vm = model(); vm.chooseMessage(); idle()
        assertNotNull(vm.state.value.messagePicker.error)
        vm.loadMoreMessages(); idle()
        verify(messages, org.mockito.kotlin.times(1)).page(any(), org.mockito.kotlin.anyOrNull(), any())
        org.mockito.kotlin.doAnswer { emptyList<RuleMessageSource>() }
            .whenever(messages).page(any(), org.mockito.kotlin.anyOrNull(), any())
        vm.retryMessages(); idle()
        assertNull(vm.state.value.messagePicker.error)
        assertFalse(vm.state.value.messagePicker.hasMore)
        Unit
    }

    @Test fun lateMessagePageCannotReplaceANewerSearchOrReopenAClosedPicker() = runBlocking {
        val response = kotlinx.coroutines.CompletableDeferred<List<RuleMessageSource>>()
        org.mockito.kotlin.doSuspendableAnswer {
            kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) { response.await() }
        }.whenever(messages).page(org.mockito.kotlin.eq(""), org.mockito.kotlin.isNull(), any())
        whenever(messages.page(org.mockito.kotlin.eq("new search"), org.mockito.kotlin.isNull(), any()))
            .thenReturn(listOf(source(8)))
        val vm = model(); vm.chooseMessage(); idle()
        vm.changeMessageQuery("new search"); idle()
        response.complete(listOf(source(1))); idle()
        assertEquals("new search", vm.state.value.messagePicker.query)
        assertEquals(listOf(source(8)), vm.state.value.messagePicker.messages)
        vm.closeMessagePicker(); idle()
        assertFalse(vm.state.value.messagePicker.isOpen)
        assertNull(vm.state.value.draft)
    }

    @Test fun recreatedScreenReopensExactDraftAndObservesExistingJobWithoutSavingOrRequeueing() = runBlocking {
        val first = model()
        first.openPreview(pending.id)
        idle()
        assertEquals(AnalysisRules.forEditor(rule), first.state.value.draft)
        assertTrue(first.state.value.isTesting)
        store.clear()

        val recreated = model()
        recreated.openPreview(pending.id)
        idle()
        assertEquals(AnalysisRules.forEditor(rule), recreated.state.value.draft)
        assertEquals("Category: Current preference", recreated.state.value.previousPrompt)
        persisted.value = pending.copy(status = "COMPLETE", resultJson = "{\"category\":\"FOOD_DELIVERY\"}")
        idle()
        assertEquals(persisted.value, recreated.state.value.preview)
        assertFalse(recreated.state.value.isTesting)
        verify(repository, never()).save(any())
        verify(scheduler, never()).enqueue(any())
        Unit
    }

    @Test fun openingRuleUsesAllFieldsAndFormatWithoutRewritingItsPromptOrSaving() = runBlocking {
        val viewModel = model()
        viewModel.open(rule.copy(scope = AnalysisRule.MERCHANT, matchText = "SWIGGY", sender = "bank", sourceId = "sms", priority = 9))
        idle()
        val draft = viewModel.state.value.draft!!
        assertEquals(AnalysisRules.availableFields.toSet(), AnalysisRules.fields(draft))
        assertEquals(AnalysisRule.FORMAT, draft.scope)
        assertEquals(AnalysisRules.fingerprint(rule.exampleMessage), draft.matchText)
        assertEquals(rule.prompt, draft.prompt)
        assertNull(draft.sender)
        assertNull(draft.sourceId)
        assertEquals(0, draft.priority)
        verify(repository, never()).save(any())
        Unit
    }

    @Test fun previouslyDisabledRuleBecomesActiveOnlyWhenSaved() = runBlocking {
        val viewModel = model()
        val inactive = rule.copy(enabled = false)
        viewModel.open(inactive)
        idle()

        val draft = AnalysisRules.forEditor(inactive)
        assertEquals(draft, viewModel.state.value.draft)
        verify(repository, never()).save(any())

        viewModel.save()
        idle()

        verify(repository).save(draft.copy(enabled = true))
        assertNull(viewModel.state.value.draft)
    }

    @Test fun editingReopenedDraftDiscardsOldPreviewAndIgnoresItsLaterResult() {
        val viewModel = model()
        viewModel.openPreview(pending.id)
        idle()
        viewModel.change { it.copy(prompt = "Category: Office lunches") }
        persisted.value = pending.copy(status = "COMPLETE", resultJson = "{\"category\":\"FOOD_DELIVERY\"}")
        idle()
        assertNull(viewModel.state.value.preview)
        assertFalse(viewModel.state.value.isTesting)
        assertEquals("Category: Office lunches", viewModel.state.value.draft?.prompt)
        viewModel.openPreview(pending.id)
        idle()
        assertEquals("Category: Office lunches", viewModel.state.value.draft?.prompt)
    }
    @Test fun appliedRuleOpensSpendSnapshotEvenAfterRuleWasEditedOrDeleted() = runBlocking {
        val txns = mock<com.mrperfectlyfine.petu.feature.finance.data.db.TxnDao>()
        whenever(db.txnDao()).thenReturn(txns)
        val txn = com.mrperfectlyfine.petu.feature.finance.data.model.Txn(id = 7, amountMinor = 42_000,
            direction = com.mrperfectlyfine.petu.feature.finance.data.model.Direction.DEBIT,
            merchant = "Swiggy", category = com.mrperfectlyfine.petu.feature.finance.data.model.Category.FOOD_DELIVERY,
            occurredAt = java.time.Instant.EPOCH, analysisRuleJson = AnalysisRules.encode(rule))
        whenever(txns.getById(7)).thenReturn(txn)
        val viewModel = model()
        viewModel.openApplied(7, rule.id)
        idle()
        assertEquals(listOf(rule), viewModel.state.value.appliedRules)
        assertNull(viewModel.state.value.draft)
        verify(repository, never()).save(any())
        verify(scheduler, never()).enqueue(any())
        Unit
    }

}
