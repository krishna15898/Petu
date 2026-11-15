package com.mrperfectlyfine.petu.feature.finance.domain.parsing

import com.mrperfectlyfine.petu.feature.finance.data.model.Direction
import com.mrperfectlyfine.petu.feature.finance.domain.ingestion.RawMessage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

/**
 * Fixture corpus for [TemplateParser]. Formats here are illustrative common shapes of
 * Indian bank/UPI message (notification/SMS) phrasing, not verified against any
 * one bank's exact current wording - per docs/super-app/04-feature-specs/finance.md,
 * add real (redacted) messages here as they're found to differ.
 */
class TemplateParserTest {

    private fun msg(body: String, sender: String = "VM-HDFCBK") =
        RawMessage(sourceId = "notification", sender = sender, body = body, postedAt = Instant.parse("2026-07-22T10:00:00Z"))

    @Test fun `large SMS amounts preserve every paise without floating point rounding`() {
        val parsed = requireNotNull(TemplateParser.parse(msg(
            "INR 90,071,992,547,409.91 debited to CAFE.",
        )))
        assertEquals(9_007_199_254_740_991L, parsed.amountMinor)
        assertEquals(Long.MAX_VALUE, TemplateParser.parseAmountToMinor("92233720368547758.07"))
        assertEquals(0L, TemplateParser.parseAmountToMinor("0.00"))
    }

    @Test fun `oversized or invalid amounts cannot saturate into a tracked spend`() {
        for (amount in listOf("92233720368547758.08", "999999999999999999999999999999999999999", "1.234", "1e309")) {
            assertNull(TemplateParser.parse(msg("INR $amount debited to CAFE.")))
        }
        for (amount in listOf("NaN", "Infinity", "-1", "1e5", "1.234", "")) {
            assertNull(TemplateParser.parseAmountToMinor(amount))
        }
        for (balance in listOf("99999999999999999999999999", "1.234", "1e309")) {
            val parsed = requireNotNull(TemplateParser.parse(msg(
                "INR 61.83 debited to CAFE. Avl Bal INR $balance.",
            )))
            assertEquals(6183L, parsed.amountMinor)
            assertNull(parsed.balanceMinor)
        }
    }

    @Test fun blankMerchantCaptureCannotCreateAnInvalidRange() {
        for (preposition in listOf("to", "from", "at")) {
            val message = "Paid INR 1 $preposition    "
            org.junit.Assert.assertNull(TemplateParser.merchantRange(message))
            com.mrperfectlyfine.petu.feature.finance.domain.rules.AnalysisRules.fingerprint(message)
        }
    }

    @Test
    fun `parses a UPI debit message`() {
        val parsed = TemplateParser.parse(
            msg("Rs.500.00 debited from A/c XX1234 on 22-Jul-26 to swiggy@ybl. Ref No 123456789012 -HDFC Bank"),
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
            msg(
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

    @Test fun `a leading balance or available limit cannot become the payment amount`() {
        for (prefix in listOf("Avl bal Rs.10,000.", "Available balance INR10,000.", "Avl Limit: Rs10,000.")) {
            val parsed = requireNotNull(TemplateParser.parse(msg(
                "$prefix Rs.500 debited from A/C 1234 to CAFE.",
            )))
            assertEquals(prefix, 50_000L, parsed.amountMinor)
            assertEquals(prefix, ParseConfidence.HIGH, parsed.confidence)
        }
        val credit = requireNotNull(TemplateParser.parse(msg(
            "Avl Bal INR10000. INR500 credited to A/C 1234 from FRIEND.",
        )))
        assertEquals(50_000L, credit.amountMinor)
        assertEquals(Direction.CREDIT, credit.direction)
    }

    @Test fun `balance-only amount never masquerades as a completed transaction`() {
        assertNull(TemplateParser.parse(msg("Your account was debited to CAFE. Avl Bal Rs10000.")))
    }

    @Test fun `multiple unexplained amounts require review despite a matching merchant template`() {
        val parsed = requireNotNull(TemplateParser.parse(msg(
            "INR1000 debited to CAFE. Previous transaction INR500.",
        )))
        assertEquals(100_000L, parsed.amountMinor)
        assertEquals(ParseConfidence.MEDIUM, parsed.confidence)
    }

    @Test
    fun `parses a card-spend message using the card-ending phrasing for account tail`() {
        val parsed = TemplateParser.parse(
            msg(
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
    fun `merchant is left null when no preposition match is found, not replaced with the sender`() {
        val parsed = TemplateParser.parse(msg("Rs.200.00 debited. Ref No 998877."))
        requireNotNull(parsed)
        assertEquals(20_000L, parsed.amountMinor)
        assertEquals(Direction.DEBIT, parsed.direction)
        assertNull(parsed.merchantRaw)
        assertEquals(ParseConfidence.MEDIUM, parsed.confidence)
    }

    @Test
    fun `a message matching no template shape still parses generically when it has an amount`() {
        // "on myntra shopping" uses a preposition no template's requiredKeywords would
        // route through - the point is that a real amount is never discarded just
        // because the message doesn't fit any known shape precisely.
        val parsed = TemplateParser.parse(msg("INR 40 debited for purchase on myntra shopping. Thanks for shopping!"))
        requireNotNull(parsed)
        assertEquals(4_000L, parsed.amountMinor)
        assertEquals(Direction.DEBIT, parsed.direction)
    }

    @Test
    fun `generic extraction still finds a merchant introduced by a preposition other than the template's own`() {
        val parsed = TemplateParser.parse(msg("Rs.500.00 debited for purchase at Croma Electronics. Ref No 111"))
        requireNotNull(parsed)
        assertEquals("Croma Electronics", parsed.merchantRaw)
        assertEquals(ParseConfidence.MEDIUM, parsed.confidence)
    }

    @Test
    fun `generic direction guessing prefers credit only when no debit keyword is also present`() {
        val parsed = TemplateParser.parse(msg("INR 1000 was refunded to your wallet for order 55"))
        requireNotNull(parsed)
        assertEquals(Direction.CREDIT, parsed.direction)
    }

    @Test
    fun `returns null for a message with no amount at all`() {
        assertNull(TemplateParser.parse(msg("445566 is your OTP. Do not share it with anyone.")))
    }

    @Test
    fun `mixed OTP credit uses completed amount direction and metadata instead of request`() {
        val parsed = requireNotNull(TemplateParser.parse(msg(
            "OTP 864219 to authorize INR900 purchase from A/c XX1111 at REQUEST STORE. " +
                "INR61.83 credited to A/c XX8888 on 22-Jul-26 from QA REFUND STORE. " +
                "Avl Bal INR9000. Do not disclose verification code.",
        )))
        assertEquals(6_183L, parsed.amountMinor)
        assertEquals("INR", parsed.currency)
        assertEquals(Direction.CREDIT, parsed.direction)
        assertEquals("QA REFUND STORE", parsed.merchantRaw)
        assertEquals("8888", parsed.accountTail)
        assertEquals(900_000L, parsed.balanceMinor)
        assertEquals(LocalDate.of(2026, 7, 22), parsed.statedDate)
    }

    @Test
    fun `mixed OTP debit preserves rupee abbreviation decimal and completed amount`() {
        val parsed = requireNotNull(TemplateParser.parse(msg(
            "OTP 864219 for INR900 purchase. Rs. 61.83 has been debited from A/c XX8888 to QA STORE. Never share OTP.",
        )))
        assertEquals(6_183L, parsed.amountMinor)
        assertEquals(Direction.DEBIT, parsed.direction)
        assertEquals("QA STORE", parsed.merchantRaw)
    }

    @Test
    fun `a future debit does not override the single completed OTP credit`() {
        val parsed = requireNotNull(TemplateParser.parse(msg(
            "OTP 864219. INR900 will be debited after authorization. " +
                "Your account has been credited with INR61.83 from QA REFUND STORE.",
        )))
        assertEquals(6_183L, parsed.amountMinor)
        assertEquals(Direction.CREDIT, parsed.direction)
        assertEquals("QA REFUND STORE", parsed.merchantRaw)
    }

    @Test
    fun `comma separated OTP request metadata cannot become the completed credit`() {
        val parsed = requireNotNull(TemplateParser.parse(msg(
            "OTP864219 for INR900 purchase from A/c XX1111, INR61.83 credited to A/c XX8888 from QA REFUND STORE.",
        )))
        assertEquals(6_183L, parsed.amountMinor)
        assertEquals(Direction.CREDIT, parsed.direction)
        assertEquals("8888", parsed.accountTail)
        assertEquals("QA REFUND STORE", parsed.merchantRaw)
    }

    @Test
    fun `extracts a numeric DD-MM-YYYY stated date`() {
        val parsed = TemplateParser.parse(
            msg("Rs. 56 debited from your paytm wallet on 14-07-2025 for irctc train booking"),
        )
        requireNotNull(parsed)
        assertEquals(LocalDate.of(2025, 7, 14), parsed.statedDate)
    }

    @Test
    fun `extracts an abbreviated-month stated date with a two-digit year`() {
        val parsed = TemplateParser.parse(
            msg("Rs.500.00 debited from A/c XX1234 on 22-Jul-26 to swiggy@ybl. Ref No 111"),
        )
        requireNotNull(parsed)
        assertEquals(LocalDate.of(2026, 7, 22), parsed.statedDate)
    }

    @Test
    fun `stated date is null when the message has no recognizable date`() {
        val parsed = TemplateParser.parse(msg("Rs.200.00 debited. Ref No 998877."))
        requireNotNull(parsed)
        assertNull(parsed.statedDate)
    }

    @Test
    fun `a short digit sequence with dashes is not mistaken for a date`() {
        // No 4-digit year present - shouldn't false-positive on the account/ref numbers.
        val parsed = TemplateParser.parse(msg("Rs.200.00 debited from A/c XX-12-34. Ref No 99-88-77."))
        requireNotNull(parsed)
        assertNull(parsed.statedDate)
    }

    @Test
    fun `returns null when required keywords match but no amount is present`() {
        assertNull(TemplateParser.parse(msg("Your card payment was debited successfully to XYZ.")))
    }

    @Test
    fun `parses SGD card spend currency and amount`() {
        val parsed = TemplateParser.parse(
            msg("SGD1.38 spent on your SBI Credit Card ending 9317 at ORACLESINGAPORE on 24/09/2026."),
        )
        requireNotNull(parsed)
        assertEquals(138L, parsed.amountMinor)
        assertEquals("SGD", parsed.currency)
        assertEquals(Direction.DEBIT, parsed.direction)
        assertEquals("9317", parsed.accountTail)
    }


    @Test
    fun `explicit short numeric transaction date is parsed safely`() {
        val parsed = TemplateParser.parse(
            msg("SGD1.38 spent on your SBI Credit Card ending 9317 at ORACLESINGAPORE on 24/09/26."),
        )
        requireNotNull(parsed)
        assertEquals(LocalDate.of(2026, 9, 24), parsed.statedDate)
    }

}
