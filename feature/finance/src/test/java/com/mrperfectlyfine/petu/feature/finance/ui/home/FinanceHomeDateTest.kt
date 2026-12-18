package com.mrperfectlyfine.petu.feature.finance.ui.home

import androidx.lifecycle.ViewModelStore
import com.mrperfectlyfine.petu.core.backup.BackupStateGate
import com.mrperfectlyfine.petu.core.common.LocalDateSource
import com.mrperfectlyfine.petu.core.common.LocalDay
import com.mrperfectlyfine.petu.core.sharing.domain.NearbySharingNetwork
import com.mrperfectlyfine.petu.core.ui.feedback.ActionFeedback
import com.mrperfectlyfine.petu.feature.finance.data.db.CategoryTotal
import com.mrperfectlyfine.petu.feature.finance.data.model.Category
import com.mrperfectlyfine.petu.feature.finance.data.model.Direction
import com.mrperfectlyfine.petu.feature.finance.data.model.Txn
import com.mrperfectlyfine.petu.feature.finance.domain.repository.FinanceRepository
import com.mrperfectlyfine.petu.feature.finance.domain.split.SharingRepository
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneOffset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.Assert.assertEquals
import org.junit.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever

@OptIn(ExperimentalCoroutinesApi::class)
class FinanceHomeDateTest {
    @Test fun monthRolloverMovesQueryTotalsAndRecentRowsTogetherWithoutADataMutation() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        val store = ViewModelStore()
        try {
            val days = MutableStateFlow(LocalDay(LocalDate.of(2026, 10, 31), ZoneOffset.UTC))
            val dates = mock<LocalDateSource>().also { whenever(it.current).thenReturn(days) }
            val october = MutableStateFlow(listOf(CategoryTotal(Category.OTHER, null, 100)))
            val november = MutableStateFlow(listOf(CategoryTotal(Category.OTHER, null, 200)))
            val repository = mock<FinanceRepository>()
            whenever(repository.getCategoryTotalsForRange(any(), any())).thenAnswer { call ->
                if (call.getArgument<Instant>(0) == Instant.parse("2026-10-01T00:00:00Z")) october else november
            }
            whenever(repository.getAllTxns()).thenReturn(flowOf(listOf(
                Txn(id = 2, amountMinor = 200, direction = Direction.DEBIT, merchant = "November", category = Category.OTHER,
                    occurredAt = Instant.parse("2026-11-01T00:00:01Z")),
                Txn(id = 1, amountMinor = 100, direction = Direction.DEBIT, merchant = "October", category = Category.OTHER,
                    occurredAt = Instant.parse("2026-10-31T23:00:00Z")),
            )))
            val sharing = mock<SharingRepository>().also {
                whenever(it.people).thenReturn(flowOf(emptyList()))
                whenever(it.outbox).thenReturn(flowOf(emptyList()))
            }
            val vm = FinanceHomeViewModel(repository, ActionFeedback(), sharing, mock<NearbySharingNetwork>(), dates, mock<BackupStateGate>())
            store.put("home", vm)
            runCurrent()
            assertEquals(YearMonth.of(2026, 10), vm.state.value.selectedMonth)
            assertEquals(100L, vm.state.value.periodSpendMinor)
            assertEquals(1L, vm.state.value.recentTxns.single().id)

            days.value = LocalDay(LocalDate.of(2026, 11, 1), ZoneOffset.UTC)
            runCurrent()
            assertEquals(YearMonth.of(2026, 11), vm.state.value.selectedMonth)
            assertEquals(200L, vm.state.value.periodSpendMinor)
            assertEquals(2L, vm.state.value.recentTxns.single().id)

            october.value = listOf(CategoryTotal(Category.OTHER, null, 999))
            runCurrent()
            assertEquals(200L, vm.state.value.periodSpendMinor)
            vm.onPreviousPeriod()
            runCurrent()
            assertEquals(YearMonth.of(2026, 10), vm.state.value.selectedMonth)
            assertEquals(999L, vm.state.value.periodSpendMinor)
            assertEquals(1L, vm.state.value.recentTxns.single().id)
        } finally {
            store.clear()
            Dispatchers.resetMain()
        }
    }
}
