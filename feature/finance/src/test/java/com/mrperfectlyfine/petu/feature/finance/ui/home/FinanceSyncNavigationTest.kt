package com.mrperfectlyfine.petu.feature.finance.ui.home

import androidx.lifecycle.ViewModelStore
import com.mrperfectlyfine.petu.core.backup.BackupStateGate
import com.mrperfectlyfine.petu.core.common.LocalDateSource
import com.mrperfectlyfine.petu.core.common.LocalDay
import com.mrperfectlyfine.petu.core.sharing.domain.NearbySharingNetwork
import com.mrperfectlyfine.petu.core.ui.feedback.ActionFeedback
import com.mrperfectlyfine.petu.feature.finance.data.model.*
import com.mrperfectlyfine.petu.feature.finance.domain.repository.FinanceRepository
import com.mrperfectlyfine.petu.feature.finance.domain.split.SharingRepository
import com.mrperfectlyfine.petu.feature.finance.domain.split.SplitInfo
import com.mrperfectlyfine.petu.feature.finance.domain.split.SplitPerson
import com.mrperfectlyfine.petu.feature.finance.domain.split.SplitTransfer
import com.mrperfectlyfine.petu.feature.finance.domain.split.splitJson
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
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
            val owner = "00000000-0000-0000-0000-000000000001"
            val peer = "00000000-0000-0000-0000-000000000002"
            val split = SplitInfo("00000000-0000-0000-0000-000000000003", 200, owner, "Owner",
                participants = listOf(SplitPerson(owner, "Owner", amountMinor = 100), SplitPerson(peer, "Peer", amountMinor = 100)))
            val transfer = SplitTransfer(transferId = split.transferIdFor(peer), recipientDeviceId = peer, split = split,
                merchant = "Old shared meal", category = "OTHER", occurredAtEpochMs = 0, currency = "INR")
            val txns = MutableStateFlow(listOf(Txn(id = 91, amountMinor = 100, direction = Direction.DEBIT,
                merchant = "Old shared meal", category = Category.OTHER, occurredAt = Instant.EPOCH, splitGroupId = split.groupId,
                splitInfoJson = splitJson.encodeToString(SplitInfo.serializer(), split))))
            whenever(repository.getAllTxns()).thenReturn(txns)
            whenever(repository.getCategoryTotalsForRange(any(), any())).thenReturn(flowOf(emptyList()))
            val sharing = mock<SharingRepository>()
            whenever(sharing.people).thenReturn(flowOf(emptyList()))
            whenever(sharing.outbox).thenReturn(flowOf(listOf(PendingSplit(transfer.transferId, split.groupId, peer,
                splitJson.encodeToString(SplitTransfer.serializer(), transfer), status = "FAILED"))))
            val dates = mock<LocalDateSource>().also {
                whenever(it.current).thenReturn(MutableStateFlow(LocalDay(LocalDate.of(2026, 11, 2), ZoneOffset.UTC)))
            }
            val vm = FinanceHomeViewModel(repository, ActionFeedback(), sharing, mock<NearbySharingNetwork>(), dates, mock<BackupStateGate>())
            store.put("home", vm)
            assertTrue(vm.state.value.recentTxns.isEmpty())
            assertEquals(91L, vm.state.value.pendingExpenses.single().txn.id)
            txns.value = emptyList()
            assertTrue(vm.state.value.pendingExpenses.isEmpty())
            assertEquals(1, vm.state.value.outbox.size)
        } finally { store.clear(); Dispatchers.resetMain() }
    }
}
