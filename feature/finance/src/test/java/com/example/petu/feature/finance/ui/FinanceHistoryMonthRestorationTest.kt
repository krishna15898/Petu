package com.example.petu.feature.finance.ui

import android.os.Looper
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModelStore
import com.example.petu.core.backup.BackupStateGate
import com.example.petu.core.ui.feedback.ActionFeedback
import com.example.petu.feature.finance.data.model.RawMessageRecord
import com.example.petu.feature.finance.data.model.Category
import com.example.petu.feature.finance.data.model.Direction
import com.example.petu.feature.finance.data.model.Txn
import com.example.petu.feature.finance.domain.ingestion.IngestPipeline
import com.example.petu.feature.finance.domain.repository.FinanceRepository
import com.example.petu.feature.finance.domain.split.SharingRepository
import com.example.petu.feature.finance.ui.list.FinanceTransactionsViewModel
import com.example.petu.feature.finance.ui.list.TransactionAccountFilter
import com.example.petu.feature.finance.ui.settings.FinanceCapturedMessagesViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.YearMonth
import java.time.Instant

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], manifest = Config.NONE)
class FinanceHistoryMonthRestorationTest {
    private val store = ViewModelStore()
    private val txns = MutableStateFlow<List<Txn>>(emptyList())
    private val captures = MutableStateFlow<List<RawMessageRecord>>(emptyList())
    private var modelCount = 0

    @After fun close() = store.clear()

    @Test fun transactionPagingPreservesFiltersClearsSelectionAndRestoresAbsoluteMonth() {
        val saved = SavedStateHandle(mapOf(FINANCE_HISTORY_MONTH_KEY to "2027-01"))
        val model = transactions(saved)
        model.onSearchQueryChanged("coffee")
        model.onCategoryFilterSelected("Food")
        model.onAccountFilterSelected(TransactionAccountFilter.Assigned(7))
        model.onSelectionStarted(99)
        model.onPreviousMonth()
        assertEquals(YearMonth.of(2026, 12), model.state.value.selectedMonth)
        assertEquals("coffee", model.state.value.searchQuery)
        assertEquals("Food", model.state.value.categoryFilter)
        assertEquals(TransactionAccountFilter.Assigned(7), model.state.value.accountFilter)
        assertTrue(model.state.value.selectedIds.isEmpty())
        txns.value = listOf(Txn(
            id = 1, amountMinor = 100, direction = Direction.DEBIT, merchant = "Refresh",
            category = Category.OTHER, occurredAt = Instant.parse("2026-12-01T10:00:00Z"),
        ))
        idle()
        assertEquals(listOf(1L), model.state.value.allTxns.map { it.id })
        assertEquals(YearMonth.of(2026, 12), model.state.value.selectedMonth)

        val recreated = transactions(recreate(saved))
        assertEquals(YearMonth.of(2026, 12), recreated.state.value.selectedMonth)
        recreated.onNextMonth()
        assertEquals(YearMonth.of(2027, 1), recreated.state.value.selectedMonth)
    }

    @Test fun capturedPagingPreservesSearchAndRestoresAbsoluteMonth() {
        val saved = SavedStateHandle(mapOf(FINANCE_HISTORY_MONTH_KEY to "2027-01"))
        val model = captured(saved)
        model.onSearchQueryChanged("bank")
        model.onPreviousMonth()
        assertEquals(YearMonth.of(2026, 12), model.state.value.selectedMonth)
        assertEquals("bank", model.state.value.searchQuery)
        captures.value = listOf(RawMessageRecord(
            id = 1, sourceId = "sms", sender = "Bank", body = "Refresh", contentHash = "refresh",
            postedAt = Instant.parse("2026-12-01T10:00:00Z"),
        ))
        idle()
        assertEquals(listOf(1L), model.state.value.messages.map { it.id })

        val recreated = captured(recreate(saved))
        assertEquals(YearMonth.of(2026, 12), recreated.state.value.selectedMonth)
        recreated.onNextMonth()
        assertEquals(YearMonth.of(2027, 1), recreated.state.value.selectedMonth)
    }

    private fun transactions(saved: SavedStateHandle): FinanceTransactionsViewModel {
        val repo = repository()
        val sharing = mock<SharingRepository>()
        whenever(sharing.people).thenReturn(flowOf(emptyList()))
        return FinanceTransactionsViewModel(repo, mock<ActionFeedback>(), sharing, mock<BackupStateGate>(), saved)
            .also { store.put("history-${modelCount++}", it); idle() }
    }

    private fun captured(saved: SavedStateHandle): FinanceCapturedMessagesViewModel =
        FinanceCapturedMessagesViewModel(repository(), mock<IngestPipeline>(), mock<ActionFeedback>(), mock<BackupStateGate>(), saved)
            .also { store.put("history-${modelCount++}", it); idle() }

    private fun repository(): FinanceRepository = mock<FinanceRepository>().also {
        whenever(it.getAllTxns()).thenReturn(txns)
        whenever(it.getAllAccounts()).thenReturn(flowOf(emptyList()))
        whenever(it.getAllRawMessages()).thenReturn(captures)
    }

    private fun recreate(saved: SavedStateHandle) = SavedStateHandle(saved.keys().associateWith { saved.get<Any>(it) })
    private fun idle() = shadowOf(Looper.getMainLooper()).idle()
}
