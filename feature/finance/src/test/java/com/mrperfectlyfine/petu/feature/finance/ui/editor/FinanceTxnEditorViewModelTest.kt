package com.mrperfectlyfine.petu.feature.finance.ui.editor

import android.os.Looper
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModelStore
import com.mrperfectlyfine.petu.core.ai.task.LocalAiExecutionPolicy
import com.mrperfectlyfine.petu.core.backup.BackupStateGate
import org.robolectric.RuntimeEnvironment
import com.mrperfectlyfine.petu.core.datastore.profile.LocalProfile
import com.mrperfectlyfine.petu.core.datastore.profile.ProfileStore
import com.mrperfectlyfine.petu.core.ui.feedback.ActionFeedback
import com.mrperfectlyfine.petu.feature.finance.data.model.Category
import com.mrperfectlyfine.petu.feature.finance.data.model.Account
import com.mrperfectlyfine.petu.feature.finance.data.model.AccountType
import com.mrperfectlyfine.petu.feature.finance.data.model.Direction
import com.mrperfectlyfine.petu.feature.finance.data.model.Txn
import com.mrperfectlyfine.petu.feature.finance.domain.async.FinanceLocalAiScheduler
import com.mrperfectlyfine.petu.feature.finance.domain.repository.FinanceRepository
import com.mrperfectlyfine.petu.feature.finance.domain.rules.AnalysisRuleRepository
import com.mrperfectlyfine.petu.feature.finance.domain.rules.AnalysisRulePreferences
import com.mrperfectlyfine.petu.feature.finance.data.model.TxnSource
import com.mrperfectlyfine.petu.core.sharing.domain.NearbySharingNetwork
import com.mrperfectlyfine.petu.feature.finance.domain.split.SharingRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.mock
import org.mockito.kotlin.any
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import com.mrperfectlyfine.petu.core.ai.task.InvalidModelSelectionException
import com.mrperfectlyfine.petu.feature.finance.domain.categories.SpendCategoryChoices
import com.mrperfectlyfine.petu.feature.finance.domain.categories.SpendCategorySettings
import android.content.Context
import org.mockito.kotlin.whenever
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Instant

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], manifest = Config.NONE)
class FinanceTxnEditorViewModelTest {
    private val txn = Txn(id = 1, amountMinor = 15_000, direction = Direction.DEBIT,
        merchant = "SWIGGY", category = Category.OTHER, occurredAt = Instant.EPOCH,
        needsReview = true, aiAnalysisStatus = "RUNNING", aiJobId = "job")
    private val txns = MutableStateFlow(listOf(txn))
    private val categoryChoices = MutableStateFlow(SpendCategoryChoices())
    private val store = ViewModelStore()
    private lateinit var lastRepository: FinanceRepository
    private lateinit var lastPolicy: LocalAiExecutionPolicy
    private lateinit var lastRulePreferences: AnalysisRulePreferences
    private lateinit var lastRules: AnalysisRuleRepository
    private fun idle() = shadowOf(Looper.getMainLooper()).idle()
    @After fun close() = store.clear()

    private fun model(accounts: List<Account> = emptyList(), selectedTxn: Txn? = txn, gate: BackupStateGate = BackupStateGate(RuntimeEnvironment.getApplication()), requestedId: Long? = selectedTxn?.id, showCorrectionPrompts: Boolean = true) = runBlocking {
        val repository = mock<FinanceRepository>().also { lastRepository = it }
        val policy = mock<LocalAiExecutionPolicy>().also { lastPolicy = it }
        val profiles = mock<ProfileStore>()
        val sharing = mock<SharingRepository>()
        val network = mock<NearbySharingNetwork>()
        whenever(repository.getAllTxns()).thenReturn(txns)
        whenever(repository.getAllAccounts()).thenReturn(flowOf(accounts))
        selectedTxn?.let { whenever(repository.getTxnById(it.id)).thenReturn(it) }
        whenever(profiles.ensureDeviceId()).thenReturn("device")
        whenever(profiles.profile).thenReturn(flowOf(LocalProfile()))
        whenever(sharing.people).thenReturn(flowOf(emptyList()))
        whenever(sharing.outbox).thenReturn(flowOf(emptyList()))
        whenever(network.nearbyPeers).thenReturn(MutableStateFlow(emptyList()))
        val preferences = mock<AnalysisRulePreferences>().also { lastRulePreferences = it }
        whenever(preferences.showCorrectionPrompt).thenReturn(flowOf(showCorrectionPrompts))
        val categories = mock<SpendCategorySettings>()
        whenever(categories.preferences).thenReturn(categoryChoices)
        val rules = mock<AnalysisRuleRepository>().also { lastRules = it }
        FinanceTxnEditorViewModel(repository, mock<ActionFeedback>(), network, sharing, profiles,
            mock<FinanceLocalAiScheduler>(), policy, rules, categories, preferences, gate, SavedStateHandle())
            .also { store.put("editor", it); it.load(requestedId); idle() }
    }

    @Test fun managingCategoriesUpdatesThePickerAndKeepsTheOpenSpendsCategory() {
        val saved = txn.copy(customCategory = "Cycling")
        txns.value = listOf(saved)
        val vm = model(selectedTxn = saved)
        categoryChoices.value = SpendCategoryChoices().withCategory("Cycling", false).withCategory("Gifts", true)
        idle()
        val state = vm.state.value
        assertEquals("Cycling", state.selectedCategoryLabel)
        assertEquals(false, "Cycling" in state.availableCategoryLabels.orEmpty())
        assertEquals(false, "Cycling" in state.recentCategoryLabels)
        assertEquals(true, "Gifts" in state.availableCategoryLabels.orEmpty())
    }

    private fun correction(showPrompts: Boolean = true): FinanceTxnEditorViewModel {
        val captured = txn.copy(aiAnalysisStatus = null, source = TxnSource.NOTIFICATION,
            sourceId = "notification", sourceSender = "Synthetic bank",
            sourceMessageBody = "Rs.150.00 debited at SWIGGY. Ref 12345678")
        txns.value = listOf(captured)
        return model(selectedTxn = captured, showCorrectionPrompts = showPrompts)
            .also { it.onMerchantChanged("Office lunch"); it.onSave(); idle() }
    }

    @Test fun optedOutEditsStillSaveWithoutProposingOrSavingRules() = runBlocking {
        val vm = correction(showPrompts = false)
        verify(lastRepository).upsertTxn(org.mockito.kotlin.argThat { merchant == "Office lunch" })
        assertNull(vm.state.value.ruleProposal)
        assertEquals(FinanceTxnEditorEffect.NavigateBack, vm.effects.first())
        verify(lastRules, never()).get(any())
        verify(lastRules, never()).save(any())
        Unit
    }

    @Test fun checkboxIsOptionalAndRememberedForEitherPromptActionWithoutSavingARule() = runBlocking {
        for (review in listOf(false, true)) for (remember in listOf(false, true)) {
            val vm = correction()
            assertNotNull(vm.state.value.ruleProposal)
            vm.onRulePromptChoice(remember, review)
            idle()
            if (remember) verify(lastRulePreferences).setShowCorrectionPrompt(false)
            else verify(lastRulePreferences, never()).setShowCorrectionPrompt(any())
            assertEquals(if (review) FinanceTxnEditorEffect.ReviewRule else FinanceTxnEditorEffect.NavigateBack,
                vm.effects.first())
            assertEquals(review, vm.state.value.ruleProposal != null)
            verify(lastRules, never()).save(any())
        }
    }

    @Test fun failedPreferenceWriteKeepsSavedSpendAndPromptForExplicitRetry() = runBlocking {
        val vm = correction()
        org.mockito.kotlin.doAnswer { throw java.io.IOException("Synthetic storage error") }
            .whenever(lastRulePreferences).setShowCorrectionPrompt(false)
        vm.onRulePromptChoice(dontShowAgain = true, reviewRule = false)
        idle()
        assertNotNull(vm.state.value.ruleProposal)
        assertTrue(vm.state.value.rulePromptError.orEmpty().contains("spend is saved"))
        assertFalse(vm.state.value.isSavingRulePrompt)
        verify(lastRulePreferences).setShowCorrectionPrompt(false)
        verify(lastRepository, org.mockito.kotlin.times(1)).upsertTxn(any())
        // An explicit retry only repeats the preference write, never the transaction save.
        org.mockito.kotlin.doAnswer { Unit }.whenever(lastRulePreferences).setShowCorrectionPrompt(false)
        vm.onRulePromptChoice(dontShowAgain = true, reviewRule = false)
        idle()
        assertNull(vm.state.value.ruleProposal)
        verify(lastRulePreferences, org.mockito.kotlin.times(2)).setShowCorrectionPrompt(false)
        verify(lastRepository, org.mockito.kotlin.times(1)).upsertTxn(any())
        Unit
    }

    @Test fun missingRequestedTransactionIsTerminalDeletedAndCannotCreateOrDeleteAnotherRow() = runBlocking {
        val viewModel = model(selectedTxn = null, requestedId = 999L)
        val state = viewModel.state.value
        assertTrue(state.isLoaded)
        assertTrue(state.isDeleted)
        assertEquals(999L, state.txnId)
        assertEquals("This transaction was deleted from this device.", state.error)
        assertFalse(state.canSave)
        assertFalse(state.canSplit)
        viewModel.onSave()
        viewModel.onDeleteClicked()
        idle()
        verify(lastRepository, never()).upsertTxn(any())
        verify(lastRepository, never()).deleteTxn(any())
        Unit
    }

    @Test fun openEditorFollowsFailureAndSuccessWithoutNavigationOrReload() {
        val viewModel = model()
        assertTrue(viewModel.state.value.isAnalyzing)
        txns.value = listOf(txn.copy(aiAnalysisStatus = "FAILED", aiAnalysisError = "Busy"))
        idle()
        assertEquals("FAILED", viewModel.state.value.aiAnalysisStatus)
        assertFalse(viewModel.state.value.isAnalyzing)
        assertEquals("Busy", viewModel.state.value.aiAnalysisError)
        assertNull(viewModel.state.value.reviewMessage)
        txns.value = listOf(txn.copy(aiAnalysisStatus = null, aiJobId = null, merchant = "Swiggy order"))
        idle()
        assertNull(viewModel.state.value.aiAnalysisStatus)
        assertNull(viewModel.state.value.aiAnalysisError)
        assertEquals("Swiggy order", viewModel.state.value.merchant)
    }

    @Test fun liveCompletionKeepsTypedTitleAndAmount() {
        val viewModel = model()
        viewModel.onMerchantChanged("Office lunch")
        viewModel.onAmountChanged("125")
        txns.value = listOf(txn.copy(aiAnalysisStatus = null, aiJobId = null, merchant = "Swiggy order", amountMinor = 20_000))
        idle()
        assertEquals("Office lunch", viewModel.state.value.merchant)
        assertEquals("125", viewModel.state.value.amountText)
        assertNull(viewModel.state.value.aiAnalysisStatus)
    }

    @Test fun existingArchivedAssignmentStaysVisibleAndOtherArchivedAccountsAreExcluded() {
        val active = Account(id = 1, name = "Everyday", type = AccountType.BANK)
        val assigned = Account(id = 2, name = "Old card", type = AccountType.CARD, isArchived = true)
        val unrelated = assigned.copy(id = 3, name = "Other old card")
        val viewModel = model(listOf(active, assigned, unrelated), txn.copy(accountId = assigned.id))
        assertTrue(viewModel.state.value.isLoaded)
        assertEquals(assigned.id, viewModel.state.value.accountId)
        assertEquals(listOf(active, assigned), viewModel.state.value.accounts)
    }

    @Test fun newSpendDefaultsToFirstActiveAccount() {
        val archived = Account(id = 1, name = "Old card", type = AccountType.CARD, isArchived = true)
        val active = Account(id = 2, name = "Everyday", type = AccountType.BANK)
        val viewModel = model(listOf(archived, active), null)
        assertTrue(viewModel.state.value.isLoaded)
        assertFalse(viewModel.state.value.isDeleted)
        assertEquals(listOf(active), viewModel.state.value.accounts)
        assertEquals(active.id, viewModel.state.value.accountId)
    }

    @Test fun newSpendHasNoDefaultWhenAllAccountsAreArchived() {
        val archived = Account(id = 1, name = "Old card", type = AccountType.CARD, isArchived = true)
        val viewModel = model(listOf(archived), null)
        assertTrue(viewModel.state.value.isLoaded)
        assertTrue(viewModel.state.value.accounts.isEmpty())
        assertNull(viewModel.state.value.accountId)
    }
    @Test fun retryWithUnknownModelRetainsSavedFieldsAndShowsActionableError() = runBlocking {
        val captured = txn.copy(sourceMessageBody = "Rs.150.00 debited to SWIGGY.", aiAnalysisStatus = "FAILED")
        txns.value = listOf(captured)
        val viewModel = model(selectedTxn = captured)
        val error = InvalidModelSelectionException()
        whenever(lastPolicy.readyModelId(any())).thenThrow(error)
        viewModel.onRetryLocalAnalysis()
        idle()
        assertEquals(error.message, viewModel.state.value.error)
        assertEquals(captured.merchant, viewModel.state.value.merchant)
        assertEquals("150", viewModel.state.value.amountText)
        assertEquals("FAILED", viewModel.state.value.aiAnalysisStatus)
        assertFalse(viewModel.state.value.isSaving)
        verify(lastRepository, never()).upsertTxn(any())
        Unit
    }

    @Test fun recoveryRequiredKeepsEditorDraftAndDoesNotStartSave() = runBlocking {
        val context: Context = RuntimeEnvironment.getApplication()
        context.getSharedPreferences("backup_restore_state", Context.MODE_PRIVATE).edit()
            .putBoolean("recovery_required", true).commit()
        val viewModel = model(gate = BackupStateGate(context))
        viewModel.onMerchantChanged("Typed draft")
        viewModel.onSave()
        idle()
        assertEquals("Typed draft", viewModel.state.value.merchant)
        assertTrue(viewModel.state.value.error.orEmpty().contains("recovery"))
        assertFalse(viewModel.state.value.isSaving)
        verify(lastRepository, never()).upsertTxn(any())
        context.getSharedPreferences("backup_restore_state", Context.MODE_PRIVATE).edit().clear().commit()
        Unit
    }

}
