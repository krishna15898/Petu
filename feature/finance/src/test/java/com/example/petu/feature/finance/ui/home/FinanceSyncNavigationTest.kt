package com.example.petu.feature.finance.ui.home

import androidx.lifecycle.ViewModelStore
import com.example.petu.core.sharing.domain.NearbySharingNetwork
import com.example.petu.core.ui.feedback.ActionFeedback
import com.example.petu.feature.finance.data.model.*
import com.example.petu.feature.finance.domain.repository.FinanceRepository
import com.example.petu.feature.finance.domain.split.SharingRepository
import java.time.Instant
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.test.*
import org.junit.Assert.*
import org.junit.Test
import org.mockito.kotlin.*

@OptIn(ExperimentalCoroutinesApi::class)
class FinanceSyncNavigationTest {
    @Test fun syncRowsResolveTheirOriginalTransactionAcrossMonthsAndStopLinkingDeletedRows() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        val store = ViewModelStore()
        try {
            val repository = mock<FinanceRepository>()
            val txns = MutableStateFlow(listOf(Txn(id = 91, amountMinor = 100, direction = Direction.DEBIT,
                merchant = "Old shared meal", category = Category.OTHER, occurredAt = Instant.EPOCH, splitGroupId = "group")))
            whenever(repository.getAllTxns()).thenReturn(txns)
            whenever(repository.getCategoryTotalsForRange(any(), any())).thenReturn(flowOf(emptyList()))
            val sharing = mock<SharingRepository>()
            whenever(sharing.people).thenReturn(flowOf(emptyList()))
            whenever(sharing.outbox).thenReturn(flowOf(listOf(PendingSplit("transfer", "group", "person", "{}", status = "FAILED"))))
            val vm = FinanceHomeViewModel(repository, ActionFeedback(), sharing, mock<NearbySharingNetwork>())
            store.put("home", vm)
            assertTrue(vm.state.value.recentTxns.isEmpty())
            assertEquals(91L, vm.state.value.splitTxnIds["group"])
            txns.value = emptyList()
            assertFalse(vm.state.value.splitTxnIds.containsKey("group"))
            assertEquals(1, vm.state.value.outbox.size)
        } finally { store.clear(); Dispatchers.resetMain() }
    }
}
