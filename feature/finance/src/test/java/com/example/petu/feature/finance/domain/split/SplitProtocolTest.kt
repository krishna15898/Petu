package com.example.petu.feature.finance.domain.split

import com.example.petu.feature.finance.data.model.TxnSplitCodec
import com.example.petu.feature.finance.data.model.equalSplitPlan
import org.junit.Assert.*
import org.junit.Test
import java.net.InetAddress

class SplitProtocolTest {
    private val owner = "00000000-0000-0000-0000-000000000001"
    private val recipient = "00000000-0000-0000-0000-000000000002"
    private val group = "00000000-0000-0000-0000-000000000003"
    private fun info() = SplitInfo(group, 100L, owner, "Alice", participants = listOf(
        SplitPerson(owner, "Alice", amountMinor = 50), SplitPerson(recipient, "Bob", amountMinor = 50)))
    @Test fun `overflowing sums are not accepted as valid splits`() {
        val invalid = info().copy(originalAmountMinor = 1, participants = listOf(
            SplitPerson(owner, "Alice", amountMinor = Long.MAX_VALUE), SplitPerson(recipient, "Bob", amountMinor = Long.MAX_VALUE),
            SplitPerson("00000000-0000-0000-0000-000000000004", "Other", amountMinor = 3)))
        assertTrue(runCatching { invalid.validate() }.isFailure)
    }
    @Test fun `sender cannot be an absent participant or the recipient`() {
        assertTrue(runCatching { info().copy(senderDeviceId = "00000000-0000-0000-0000-000000000005").validate() }.isFailure)
        val transfer = SplitTransfer(transferId = "$group:$owner", recipientDeviceId = owner, split = info(), merchant = "Dinner",
            category = "OTHER", occurredAtEpochMs = 1000, currency = "INR")
        assertTrue(runCatching { transfer.validate() }.isFailure)
    }
    @Test fun `private and public addresses must be in the actual Wi-Fi subnet`() {
        fun address(value: String) = InetAddress.getByName(value).address
        assertTrue(sameSubnet(address("192.168.1.42"), address("192.168.1.5"), 24))
        assertFalse(sameSubnet(address("192.168.2.42"), address("192.168.1.5"), 24))
        assertFalse(sameSubnet(address("8.8.8.8"), address("192.168.1.5"), 24))
    }
    @Test fun `PR 94 split plans survive codec round trips`() {
        val plan = equalSplitPlan(listOf("old-peer" to "Rahul"))
        assertEquals(50, plan.selfPercent)
        assertEquals(plan, TxnSplitCodec.decode(TxnSplitCodec.encode(plan)))
        assertNull(TxnSplitCodec.decode("not json"))
    }
}
