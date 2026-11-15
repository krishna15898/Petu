package com.mrperfectlyfine.petu.feature.finance.ui.home

import com.mrperfectlyfine.petu.feature.finance.data.model.*
import com.mrperfectlyfine.petu.feature.finance.domain.split.*
import org.junit.Assert.*
import org.junit.Test
import java.time.Instant

class PendingSharedExpensesTest {
    private val owner = "00000000-0000-0000-0000-000000000001"
    private val peer = "00000000-0000-0000-0000-000000000002"
    private val other = "00000000-0000-0000-0000-000000000004"
    private val group = "00000000-0000-0000-0000-000000000003"
    @Test fun `count is transactions rather than recipients and zero current shares hide stale deliveries`() {
        val split = SplitInfo(group, 100, owner, "Owner", participants = listOf(
            SplitPerson(owner, "Owner", amountMinor = 50), SplitPerson(peer, "Peer", amountMinor = 25), SplitPerson(other, "Other", amountMinor = 25)))
        val txn = Txn(id = 1, amountMinor = 50, direction = Direction.DEBIT, merchant = "Dinner", category = Category.OTHER,
            occurredAt = Instant.EPOCH, originalAmountMinor = 100, splitGroupId = group, splitInfoJson = splitJson.encodeToString(SplitInfo.serializer(), split))
        val outbox = listOf(peer, other).map { id ->
            val transfer = SplitTransfer(transferId = split.transferIdFor(id), recipientDeviceId = id, split = split,
                merchant = "Dinner", category = "OTHER", occurredAtEpochMs = 0, currency = "INR")
            PendingSplit(transfer.transferId, group, id, splitJson.encodeToString(SplitTransfer.serializer(), transfer))
        }
        assertEquals(1, pendingSharedExpenses(listOf(txn), outbox).size)
        assertEquals(2, pendingSharedExpenses(listOf(txn), outbox).single().deliveries.size)
        val removed = split.copy(revision = 2, participants = split.participants.map {
            it.copy(amountMinor = if (it.deviceId == owner) 100 else 0, included = it.deviceId == owner)
        })
        val latest = txn.copy(amountMinor = 100, splitInfoJson = splitJson.encodeToString(SplitInfo.serializer(), removed))
        assertTrue(pendingSharedExpenses(listOf(latest), outbox).isEmpty())
        assertEquals(2, outbox.size)
        assertTrue(pendingSharedExpenses(listOf(txn), outbox.map { it.copy(status = "DELIVERED") }).isEmpty())
    }
}
