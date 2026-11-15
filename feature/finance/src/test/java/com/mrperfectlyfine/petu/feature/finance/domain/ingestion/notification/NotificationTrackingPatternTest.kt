package com.mrperfectlyfine.petu.feature.finance.domain.ingestion.notification

import com.mrperfectlyfine.petu.feature.finance.data.model.*
import com.mrperfectlyfine.petu.feature.finance.domain.ingestion.RawMessage
import com.mrperfectlyfine.petu.feature.finance.domain.parsing.*
import org.junit.Assert.*
import org.junit.Test
import java.time.Instant

class NotificationTrackingPatternTest {
    private val at = Instant.parse("2026-10-15T10:00:00Z")
    private val body = "Sent Rs.55.00\nFrom HDFC Bank A/C *1234\nTo QA RECIPIENT\nOn 15/10/26\nRef 123456789012\nNot You?\nCall 1800000000/SMS BLOCK UPI to 7000000000"
    private val record = RawMessageRecord(1, "notification", "dev.synthetic.messages", "Messages", body, at, "hash")
    private fun message(value: String = body) = RawMessage("notification", record.sender, value, at.plusSeconds(10), "Messages")

    @Test fun sentBankPaymentIsRelevantAndParsesItsOwnAmountRecipientAndDate() {
        assertTrue(RelevanceFilter.isLikelyTransactional(body))
        assertTrue(RelevanceFilter.isLikelyTransactional("HDFC Bank: $body"))
        val parsed = TemplateParser.parse(message())!!
        assertEquals(5500L, parsed.amountMinor); assertEquals(Direction.DEBIT, parsed.direction)
        assertEquals("1234", parsed.accountTail); assertEquals("QA RECIPIENT", parsed.merchantRaw)
        assertEquals(java.time.LocalDate.of(2026,10,15), parsed.statedDate)
    }
    @Test fun matchingFormatVariesAmountRecipientAccountDateReferenceAndPhoneWithoutCachingValues() {
        val rule = NotificationTrackingPatterns.from(record, at.toEpochMilli())
        val changed = body.replace("55.00","1200.75").replace("1234","5678").replace("QA RECIPIENT","OTHER PERSON")
            .replace("15/10/26","16/10/26").replace("123456789012","999999999999").replace("1800000000","1800999999")
        assertTrue(rule.format, NotificationTrackingPatterns.matches(rule, message(changed)))
        assertEquals(120075L, TemplateParser.parse(message(changed))!!.amountMinor)
    }
    @Test fun savedFormatNeverBroadensToOtherAppsBanksOrExistingHistory() {
        val rule = NotificationTrackingPatterns.from(record, at.toEpochMilli())
        assertFalse(NotificationTrackingPatterns.matches(rule, message().copy(sender="dev.synthetic.other")))
        assertFalse(NotificationTrackingPatterns.matches(rule, message(body.replace("HDFC","OTHER BANK"))))
        assertFalse(NotificationTrackingPatterns.matches(rule, message().copy(postedAt=at.minusSeconds(1))))
    }
    @Test fun nonCompletedAndUnrelatedSentWordingStaysIgnored() {
        for (text in listOf("An OTP was sent for Rs.55 from your account", "Rs.55 will be sent from your account",
            "Present Rs.55 voucher for your account", "Sent Rs.55 offer for your account: APPLY NOW")) {
            assertFalse(text, RelevanceFilter.isLikelyTransactional(text))
        }
    }
}
