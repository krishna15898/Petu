package com.mrperfectlyfine.petu.feature.finance.domain.split

import com.mrperfectlyfine.petu.feature.finance.data.model.TxnSplitCodec
import com.mrperfectlyfine.petu.feature.finance.data.model.equalSplitPlan
import org.junit.Assert.*
import org.junit.Test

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
    @Test fun `PR 94 split plans survive codec round trips`() {
        val plan = equalSplitPlan(listOf("old-peer" to "Rahul"))
        assertEquals(50, plan.selfPercent)
        assertEquals(plan, TxnSplitCodec.decode(TxnSplitCodec.encode(plan)))
        assertNull(TxnSplitCodec.decode("not json"))
    }

    @Test fun `legacy transfer encoding and replay digest do not change for included participants`() {
        val legacy = """{"protocolVersion":2,"transferId":"$group:$recipient","recipientDeviceId":"$recipient","split":{"groupId":"$group","originalAmountMinor":100,"senderDeviceId":"$owner","senderName":"Alice","senderPhotoBase64":null,"participants":[{"deviceId":"$owner","name":"Alice","photoBase64":null,"amountMinor":50},{"deviceId":"$recipient","name":"Bob","photoBase64":null,"amountMinor":50}],"allocationPercents":null,"revision":1,"appliedAtEpochMs":0,"editHistory":[]},"merchant":"Dinner","category":"OTHER","customCategory":null,"occurredAtEpochMs":1000,"currency":"INR","sourceMessageBody":null,"originalOccurredAtEpochMs":null}"""
        val transfer = splitJson.decodeFromString(SplitTransfer.serializer(), legacy)
        transfer.validate()
        assertEquals(legacy, splitJson.encodeToString(SplitTransfer.serializer(), transfer))
        assertEquals(java.security.MessageDigest.getInstance("SHA-256").digest(legacy.toByteArray())
            .joinToString("") { "%02x".format(it.toInt() and 0xff) }, transfer.digest())
        assertTrue(transfer.split.participants.all { it.included })
    }

    @Test fun `excluded participants must have zero shares and someone must remain included`() {
        val removed = info().copy(participants = listOf(
            SplitPerson(owner, "Alice", amountMinor = 100),
            SplitPerson(recipient, "Bob", amountMinor = 0, included = false)), allocationPercents = listOf(100, 0))
        removed.validate()
        val decoded = splitJson.decodeFromString(SplitInfo.serializer(), splitJson.encodeToString(SplitInfo.serializer(), removed))
        assertFalse(decoded.participants.last().included)
        assertTrue(runCatching { removed.copy(participants = info().participants.map { it.copy(included = false) }).validate() }.isFailure)
        assertTrue(runCatching { removed.copy(allocationPercents = listOf(99, 1)).validate() }.isFailure)
    }
}
