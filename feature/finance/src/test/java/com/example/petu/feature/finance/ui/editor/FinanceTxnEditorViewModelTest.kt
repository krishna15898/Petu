package com.example.petu.feature.finance.ui.editor

import android.os.Looper
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModelStore
import com.example.petu.core.ai.task.LocalAiExecutionPolicy
import com.example.petu.core.datastore.profile.LocalProfile
import com.example.petu.core.datastore.profile.ProfileStore
import com.example.petu.core.ui.feedback.ActionFeedback
import com.example.petu.feature.finance.data.model.Category
import com.example.petu.feature.finance.data.model.Direction
import com.example.petu.feature.finance.data.model.Txn
import com.example.petu.feature.finance.domain.async.FinanceLocalAiScheduler
import com.example.petu.feature.finance.domain.repository.FinanceRepository
import com.example.petu.feature.finance.domain.rules.AnalysisRuleRepository
import com.example.petu.feature.finance.domain.split.FinanceSplitNetwork
import com.example.petu.feature.finance.domain.split.SharingRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.mock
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
    private val store = ViewModelStore()
    private fun idle() = shadowOf(Looper.getMainLooper()).idle()
    @After fun close() = store.clear()

    private fun model() = runBlocking {
        val repository = mock<FinanceRepository>()
        val profiles = mock<ProfileStore>()
        val sharing = mock<SharingRepository>()
        val network = mock<FinanceSplitNetwork>()
        whenever(repository.getAllTxns()).thenReturn(txns)
        whenever(repository.getActiveAccounts()).thenReturn(flowOf(emptyList()))
        whenever(repository.getTxnById(txn.id)).thenReturn(txn)
        whenever(profiles.ensureDeviceId()).thenReturn("device")
        whenever(profiles.profile).thenReturn(flowOf(LocalProfile()))
        whenever(sharing.people).thenReturn(flowOf(emptyList()))
        whenever(sharing.outbox).thenReturn(flowOf(emptyList()))
        whenever(network.nearbyPeers).thenReturn(MutableStateFlow(emptyList()))
        FinanceTxnEditorViewModel(repository, mock<ActionFeedback>(), network, sharing, profiles,
            mock<FinanceLocalAiScheduler>(), mock<LocalAiExecutionPolicy>(), mock<AnalysisRuleRepository>(), SavedStateHandle())
            .also { store.put("editor", it); it.load(txn.id); idle() }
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
}
