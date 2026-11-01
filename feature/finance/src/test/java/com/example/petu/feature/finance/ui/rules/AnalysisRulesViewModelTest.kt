package com.example.petu.feature.finance.ui.rules

import android.os.Looper
import com.example.petu.core.backup.BackupStateGate
import org.robolectric.RuntimeEnvironment
import androidx.lifecycle.ViewModelStore
import com.example.petu.feature.finance.data.db.AnalysisRuleDao
import com.example.petu.feature.finance.data.db.AccountDao
import com.example.petu.feature.finance.data.db.FinanceDatabase
import com.example.petu.feature.finance.data.model.AnalysisRule
import com.example.petu.feature.finance.data.model.AnalysisRulePreview
import com.example.petu.feature.finance.domain.rules.AnalysisRulePreviewScheduler
import com.example.petu.feature.finance.domain.rules.AnalysisRuleRepository
import com.example.petu.feature.finance.domain.rules.AnalysisRules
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
    private val store = ViewModelStore()

    private fun model() = runBlocking {
        whenever(repository.rules).thenReturn(flowOf(emptyList()))
        whenever(repository.get(rule.id)).thenReturn(rule.copy(prompt = "Category: Current preference", revision = 4))
        whenever(repository.versions(rule.id)).thenReturn(emptyList())
        whenever(db.analysisRuleDao()).thenReturn(dao)
        whenever(db.accountDao()).thenReturn(accounts)
        whenever(accounts.observeAll()).thenReturn(flowOf(emptyList()))
        whenever(dao.getPreview(pending.id)).thenAnswer { persisted.value }
        whenever(dao.observePreview(pending.id)).thenReturn(persisted)
        AnalysisRulesViewModel(repository, db, scheduler, BackupStateGate(RuntimeEnvironment.getApplication())).also { store.put("rules", it); idle() }
    }

    private fun idle() = shadowOf(Looper.getMainLooper()).idle()
    @After fun close() = store.clear()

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
        val txns = mock<com.example.petu.feature.finance.data.db.TxnDao>()
        whenever(db.txnDao()).thenReturn(txns)
        val txn = com.example.petu.feature.finance.data.model.Txn(id = 7, amountMinor = 42_000,
            direction = com.example.petu.feature.finance.data.model.Direction.DEBIT,
            merchant = "Swiggy", category = com.example.petu.feature.finance.data.model.Category.FOOD_DELIVERY,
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
