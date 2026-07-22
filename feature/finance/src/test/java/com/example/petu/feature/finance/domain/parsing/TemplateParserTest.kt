package com.example.petu.feature.finance.domain.parsing

import com.example.petu.feature.finance.data.model.Direction
import com.example.petu.feature.finance.domain.ingestion.RawMessage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant

/**
 * Fixture corpus for [TemplateParser]. Formats here are illustrative common shapes of
 * Indian bank/UPI SMS phrasing, not verified against any one bank's exact current
 * wording - per docs/super-app/04-feature-specs/finance.md, add real (redacted)
 * messages here as they're found to differ.
 */
class TemplateParserTest {

    private fun sms(body: String, sender: String = "VM-HDFCBK") =
        RawMessage(sourceId = "sms_inbox", sender = sender, body = body, postedAt = Instant.parse("2026-07-22T10:00:00Z"))

    @Test
    fun `parses a UPI debit message`() {
        val parsed = TemplateParser.parse(
            sms("Rs.500.00 debited from A/c XX1234 on 22-Jul-26 to swiggy@ybl. Ref No 123456789012 -HDFC Bank"),
        )
        requireNotNull(parsed)
        assertEquals(50_000L, parsed.amountMinor)
        assertEquals(Direction.DEBIT, parsed.direction)
        assertEquals("swiggy@ybl", parsed.merchantRaw)
        assertEquals("1234", parsed.accountTail)
        assertNull(parsed.balanceMinor)
    }

    @Test
    fun `parses a UPI credit message with a balance figure`() {
        val parsed = TemplateParser.parse(
            sms(
                "INR 25,000.00 credited to your account XXXXX5678 on 22-JUL-26 from RAJESH KUMAR. " +
                    "Avl Bal INR 45,320.50 -SBI",
                sender = "VM-SBIBNK",
            ),
        )
        requireNotNull(parsed)
        assertEquals(2_500_000L, parsed.amountMinor)
        assertEquals(Direction.CREDIT, parsed.direction)
        assertEquals("RAJESH KUMAR", parsed.merchantRaw)
        assertEquals("5678", parsed.accountTail)
        assertEquals(4_532_050L, parsed.balanceMinor)
    }

    @Test
    fun `parses a card-spend message using the card-ending phrasing for account tail`() {
        val parsed = TemplateParser.parse(
            sms(
                "You have spent Rs 1,250.00 on your HDFC Bank Card ending 4532 at DOMINOS PIZZA on 22-Jul-26. " +
                    "Avl Limit: Rs 48,750.00",
            ),
        )
        requireNotNull(parsed)
        assertEquals(125_000L, parsed.amountMinor)
        assertEquals(Direction.DEBIT, parsed.direction)
        assertEquals("DOMINOS PIZZA", parsed.merchantRaw)
        assertEquals("4532", parsed.accountTail)
        // "Avl Limit" must not be mistaken for "Avl Bal".
        assertNull(parsed.balanceMinor)
    }

    @Test
    fun `falls back to the sender when no merchant preposition is found`() {
        val parsed = TemplateParser.parse(sms("Rs.200.00 debited. Ref No 998877."))
        requireNotNull(parsed)
        assertEquals(20_000L, parsed.amountMinor)
        assertEquals("VM-HDFCBK", parsed.merchantRaw)
    }

    @Test
    fun `returns null for a message matching no known template shape`() {
        assertNull(TemplateParser.parse(sms("445566 is your OTP. Do not share it with anyone.")))
    }

    @Test
    fun `returns null when required keywords match but no amount is present`() {
        assertNull(TemplateParser.parse(sms("Your card payment was debited successfully to XYZ.")))
    }
}
