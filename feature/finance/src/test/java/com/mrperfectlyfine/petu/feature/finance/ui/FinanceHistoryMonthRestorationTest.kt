package com.mrperfectlyfine.petu.feature.finance.ui

import android.os.Looper
import com.mrperfectlyfine.petu.feature.finance.domain.categories.SpendCategoryChoices
import com.mrperfectlyfine.petu.feature.finance.domain.categories.SpendCategorySettings
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModelStore
import com.mrperfectlyfine.petu.core.backup.BackupStateGate
import com.mrperfectlyfine.petu.core.ui.feedback.ActionFeedback
import com.mrperfectlyfine.petu.feature.finance.data.model.RawMessageRecord
import com.mrperfectlyfine.petu.feature.finance.data.model.Category
import com.mrperfectlyfine.petu.feature.finance.data.model.Direction
import com.mrperfectlyfine.petu.feature.finance.data.model.Txn
import com.mrperfectlyfine.petu.feature.finance.domain.ingestion.IngestPipeline
import com.mrperfectlyfine.petu.feature.finance.domain.repository.FinanceRepository
import com.mrperfectlyfine.petu.feature.finance.domain.split.SharingRepository
import com.mrperfectlyfine.petu.feature.finance.ui.list.FinanceTransactionsViewModel
import com.mrperfectlyfine.petu.feature.finance.ui.list.TransactionAccountFilter
import com.mrperfectlyfine.petu.feature.finance.ui.settings.FinanceCapturedMessagesViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.doReturn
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
        val saved = SavedStateHandle(mapOf(
            FINANCE_HISTORY_MONTH_KEY to "2027-01",
            "month" to "2026-09",
            "category" to "GROCERIES",
        ))
        val model = transactions(saved)
        assertEquals(YearMonth.of(2027, 1), model.state.value.selectedMonth)
        assertEquals("Groceries", model.state.value.categoryFilter)
        model.onSearchQueryChanged("coffee")
        model.onCategoryFilterSelected("Office lunches")
        model.onAccountFilterSelected(TransactionAccountFilter.Assigned(7))
        model.onSelectionStarted(99)
        model.onPreviousMonth()
        assertEquals(YearMonth.of(2026, 12), model.state.value.selectedMonth)
        assertEquals("coffee", model.state.value.searchQuery)
        assertEquals("Office lunches", model.state.value.categoryFilter)
        assertEquals(TransactionAccountFilter.Assigned(7), model.state.value.accountFilter)
        assertTrue(model.state.value.selectedIds.isEmpty())
        txns.value = listOf(Txn(
            id = 1, accountId = 7, amountMinor = 100, direction = Direction.DEBIT, merchant = "Coffee refresh",
            category = Category.OTHER, customCategory = "Office lunches", occurredAt = Instant.parse("2026-12-01T10:00:00Z"),
        ))
        idle()
        assertEquals(listOf(1L), model.state.value.allTxns.map { it.id })
        assertEquals(listOf(1L), model.state.value.visibleTxns.map { it.id })
        assertEquals("Office lunches", model.state.value.categoryFilter)
        assertEquals("coffee", model.state.value.searchQuery)
        assertEquals(TransactionAccountFilter.Assigned(7), model.state.value.accountFilter)
        assertEquals(YearMonth.of(2026, 12), model.state.value.selectedMonth)

        model.onSelectionStarted(1)
        val recreated = transactions(recreate(saved))
        assertEquals(YearMonth.of(2026, 12), recreated.state.value.selectedMonth)
        assertEquals("coffee", recreated.state.value.searchQuery)
        assertEquals("Office lunches", recreated.state.value.categoryFilter)
        assertEquals(TransactionAccountFilter.Assigned(7), recreated.state.value.accountFilter)
        assertEquals(listOf(1L), recreated.state.value.visibleTxns.map { it.id })
        assertTrue(recreated.state.value.selectedIds.isEmpty())
        recreated.onNextMonth()
        assertEquals(YearMonth.of(2027, 1), recreated.state.value.selectedMonth)
        assertEquals("coffee", recreated.state.value.searchQuery)
        assertEquals("Office lunches", recreated.state.value.categoryFilter)
        assertEquals(TransactionAccountFilter.Assigned(7), recreated.state.value.accountFilter)
    }

    @Test fun entryMonthSeedsHistoryAndLaterRestorationKeepsTheBrowsedMonth() {
        val saved = SavedStateHandle(mapOf("month" to "2026-09"))
        val model = transactions(saved)
        assertEquals(YearMonth.of(2026, 9), model.state.value.selectedMonth)
        assertEquals("2026-09", saved.get<String>(FINANCE_HISTORY_MONTH_KEY))

        model.onPreviousMonth()
        val recreated = transactions(recreate(saved))
        assertEquals("2026-09", saved.get<String>("month"))
        assertEquals(YearMonth.of(2026, 8), recreated.state.value.selectedMonth)
        assertEquals("2026-08", saved.get<String>(FINANCE_HISTORY_MONTH_KEY))
    }

    @Test fun legacyEntryWithoutMonthOrCategoryUsesTheCurrentMonthAndNoFilter() {
        val expectedMonth = YearMonth.now()
        val saved = SavedStateHandle()
        val model = transactions(saved)

        assertEquals(expectedMonth, model.state.value.selectedMonth)
        assertEquals(expectedMonth.toString(), saved.get<String>(FINANCE_HISTORY_MONTH_KEY))
        assertNull(model.state.value.categoryFilter)
        assertEquals("", model.state.value.searchQuery)
        assertEquals(TransactionAccountFilter.All, model.state.value.accountFilter)
    }

    @Test fun customEntryCategoryRemainsVerbatimAndFreshEntriesUseTheirOwnFilter() {
        val first = transactions(SavedStateHandle(mapOf(
            "month" to "2026-09",
            "category" to "Office lunches",
        )))
        assertEquals("Office lunches", first.state.value.categoryFilter)
        first.onCategoryFilterSelected("Personal spending")

        val second = transactions(SavedStateHandle(mapOf(
            "month" to "2026-08",
            "category" to "FOOD_DELIVERY",
        )))
        assertEquals("Food delivery", second.state.value.categoryFilter)
        assertEquals(YearMonth.of(2026, 8), second.state.value.selectedMonth)
        assertEquals("Personal spending", first.state.value.categoryFilter)
        assertEquals(YearMonth.of(2026, 9), first.state.value.selectedMonth)
    }

    @Test fun clearedCategoryStaysClearedAfterRecreationInsteadOfReapplyingTheRouteSeed() {
        val saved = SavedStateHandle(mapOf("category" to "GROCERIES", "month" to "2026-09"))
        val model = transactions(saved)
        assertEquals("Groceries", model.state.value.categoryFilter)
        model.onCategoryFilterSelected(null)

        val restoredState = recreate(saved)
        val recreated = transactions(restoredState)
        assertEquals("GROCERIES", restoredState.get<String>("category"))
        assertNull(recreated.state.value.categoryFilter)
        recreated.onPreviousMonth()
        assertNull(transactions(recreate(restoredState)).state.value.categoryFilter)
    }

    @Test fun accountChoicesRetainTheirKindAndExactIdAfterRecreation() {
        val saved = SavedStateHandle(mapOf("month" to "2026-09"))
        val model = transactions(saved)
        val choices = listOf(
            TransactionAccountFilter.Assigned(7),
            TransactionAccountFilter.Unassigned,
            TransactionAccountFilter.Assigned(-1),
            TransactionAccountFilter.All,
            TransactionAccountFilter.Assigned(0),
            TransactionAccountFilter.Assigned(Long.MAX_VALUE),
        )
        choices.forEach { choice ->
            model.onAccountFilterSelected(choice)
            val recreated = transactions(recreate(saved))
            assertEquals(choice, recreated.state.value.accountFilter)
        }
    }

    @Test fun capturedPagingPreservesSearchAndRestoresAbsoluteMonth() {
        val saved = SavedStateHandle(mapOf(FINANCE_HISTORY_MONTH_KEY to "2027-01"))
        val model = captured(saved)
        model.onSearchQueryChanged(" Bank ")
        model.onPreviousMonth()
        assertEquals(YearMonth.of(2026, 12), model.state.value.selectedMonth)
        assertEquals(" Bank ", model.state.value.searchQuery)
        captures.value = listOf(RawMessageRecord(
            id = 1, sourceId = "sms", sender = "Bank", body = "Refresh", contentHash = "refresh",
            postedAt = Instant.parse("2026-12-01T10:00:00Z"),
        ))
        idle()
        assertEquals(listOf(1L), model.state.value.messages.map { it.id })
        assertEquals(listOf(1L), model.state.value.visibleMessages.map { it.id })

        val recreated = captured(recreate(saved))
        assertEquals(YearMonth.of(2026, 12), recreated.state.value.selectedMonth)
        assertEquals(" Bank ", recreated.state.value.searchQuery)
        assertEquals(listOf(1L), recreated.state.value.visibleMessages.map { it.id })
        recreated.onNextMonth()
        assertEquals(YearMonth.of(2027, 1), recreated.state.value.selectedMonth)
        assertEquals(" Bank ", recreated.state.value.searchQuery)
    }

    private fun transactions(saved: SavedStateHandle): FinanceTransactionsViewModel {
        val repo = repository()
        val sharing = mock<SharingRepository>()
        whenever(sharing.people).thenReturn(flowOf(emptyList()))
        val categories = mock<SpendCategorySettings>()
        whenever(categories.preferences).thenReturn(flowOf(SpendCategoryChoices()))
        return FinanceTransactionsViewModel(repo, mock<ActionFeedback>(), sharing, mock<BackupStateGate>(), categories, saved)
            .also { store.put("history-${modelCount++}", it); idle() }
    }

    private fun captured(saved: SavedStateHandle): FinanceCapturedMessagesViewModel =
        FinanceCapturedMessagesViewModel(repository(), mock<IngestPipeline>(), mock<ActionFeedback>(), mock<BackupStateGate>(), saved, com.mrperfectlyfine.petu.feature.finance.domain.ingestion.notification.NotificationAppCatalog(org.robolectric.RuntimeEnvironment.getApplication()), mock<com.mrperfectlyfine.petu.feature.finance.domain.ingestion.FinanceConsentState> { on { trackedApps } doReturn kotlinx.coroutines.flow.flowOf(emptyList()) })
            .also { store.put("history-${modelCount++}", it); idle() }

    private fun repository(): FinanceRepository = mock<FinanceRepository>().also {
        whenever(it.getAllTxns()).thenReturn(txns)
        whenever(it.getAllAccounts()).thenReturn(flowOf(emptyList()))
        whenever(it.getAllRawMessages()).thenReturn(captures)
    }

    private fun recreate(saved: SavedStateHandle) = SavedStateHandle(saved.keys().associateWith { saved.get<Any>(it) })
    private fun idle() = shadowOf(Looper.getMainLooper()).idle()
}
