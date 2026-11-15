package com.mrperfectlyfine.petu.feature.period.domain.sharing

import com.mrperfectlyfine.petu.feature.period.data.model.SymptomTag
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PeriodPartnerProtocolTest {
    private val sender = "11111111-1111-4111-8111-111111111111"
    private val recipient = "22222222-2222-4222-8222-222222222222"
    private val stream = "33333333-3333-4333-8333-333333333333"
    private val link = "44444444-4444-4444-8444-444444444444"
    private val transferId = "55555555-5555-4555-8555-555555555555"
    private val date = LocalDate.of(2026, 10, 9)

    private fun transfer(body: PeriodPartnerBody) = PeriodPartnerTransfer(
        transferId = transferId, linkId = link, senderDeviceId = sender,
        recipientDeviceId = recipient, senderStreamId = stream, body = body,
    )

    @Test
    fun `cycle and complete symptom day have stable scoped keys and exact wire round trip`() {
        val records = listOf(
            PeriodSharedRecord.Cycle(7, date, date.plusDays(4)),
            PeriodSharedRecord.Symptoms(date, listOf(SymptomTag.FATIGUE, SymptomTag.FLOW_HEAVY), "Saved note\nSecond line"),
        )
        records.forEach { record ->
            val value = transfer(PeriodPartnerBody.Upsert(2, 10, record))
            val decoded = PeriodPartnerTransfer.decode(value.encode())
            assertEquals(value, decoded)
            assertEquals(value.digest(), decoded.digest())
            assertEquals(64, value.digest().length)
        }
        assertEquals("cycle:7", records[0].key)
        assertEquals("symptoms:${date.toEpochDay()}", records[1].key)
    }

    @Test
    fun `digest binds accepted link stream direction consent and content`() {
        val value = transfer(PeriodPartnerBody.Upsert(2, 10, PeriodSharedRecord.Cycle(7, date)))
        val changed = listOf(
            value.copy(linkId = "66666666-6666-4666-8666-666666666666"),
            value.copy(senderStreamId = recipient),
            value.copy(senderDeviceId = recipient, recipientDeviceId = sender),
            value.copy(body = (value.body as PeriodPartnerBody.Upsert).copy(consentRevision = 3)),
            value.copy(body = (value.body as PeriodPartnerBody.Upsert).copy(record = PeriodSharedRecord.Cycle(7, date.minusDays(1)))),
        )
        changed.forEach { assertNotEquals(value.digest(), it.digest()) }
    }

    @Test
    fun `malformed protocol identities revisions dates and duplicate tags are rejected`() {
        val value = transfer(PeriodPartnerBody.Invite)
        listOf(
            value.copy(version = 2),
            value.copy(transferId = "invalid"),
            value.copy(recipientDeviceId = sender),
            value.copy(body = PeriodPartnerBody.Consent(0, true)),
            value.copy(body = PeriodPartnerBody.Upsert(1, 0, PeriodSharedRecord.Cycle(1, date))),
            value.copy(body = PeriodPartnerBody.Upsert(1, 1, PeriodSharedRecord.Cycle(0, date))),
            value.copy(body = PeriodPartnerBody.Upsert(1, 1, PeriodSharedRecord.Cycle(1, date, date.minusDays(1)))),
            value.copy(body = PeriodPartnerBody.Upsert(1, 1, PeriodSharedRecord.Symptoms(date, emptyList()))),
            value.copy(body = PeriodPartnerBody.Upsert(1, 1, PeriodSharedRecord.Symptoms(date, listOf(SymptomTag.CRAMPS, SymptomTag.CRAMPS)))),
            value.copy(body = PeriodPartnerBody.Delete(1, 1, "cycle:01")),
            value.copy(body = PeriodPartnerBody.Delete(1, 1, "symptoms:9223372036854775807")),
        ).forEach { rejected { it.encode() } }
        rejected { PeriodPartnerTransfer.decode(value.encode().replace("\"invite\"", "\"unknown\"")) }
    }

    @Test
    fun `wire budget rejects oversized shared note without changing source value`() {
        val note = "a".repeat(PeriodPartnerTransfer.MAX_PAYLOAD_BYTES)
        val record = PeriodSharedRecord.Symptoms(date, listOf(SymptomTag.FATIGUE), note)
        rejected { transfer(PeriodPartnerBody.Upsert(1, 1, record)).encode() }
        assertEquals(note, record.note)
    }

    private fun rejected(block: () -> Unit) {
        var rejected = false
        try { block() } catch (_: Exception) { rejected = true }
        assertTrue("Expected protocol validation to reject the value", rejected)
    }
}
