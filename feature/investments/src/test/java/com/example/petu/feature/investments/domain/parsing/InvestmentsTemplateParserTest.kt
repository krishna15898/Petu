package com.example.petu.feature.investments.domain.parsing

import com.example.petu.feature.investments.data.model.InstrumentType
import com.example.petu.feature.investments.data.model.LiabilityType
import com.example.petu.feature.investments.domain.ingestion.RawMessage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant

/**
 * Fixture corpus for [InvestmentsTemplateParser]. Formats here are illustrative common
 * shapes of Indian bank/AMC/broker message (notification/SMS) phrasing, **not
 * verified against any real institution's exact current wording** - the
 * highest-flagged risk in this feature's plan. Add real (redacted) messages here
 * as they're found to differ, the same convention finance's own
 * `TemplateParserTest` follows.
 */
class InvestmentsTemplateParserTest {

    private fun msg(body: String, sender: String = "VM-HDFCBK") =
        RawMessage(sourceId = "notification", sender = sender, body = body, postedAt = Instant.parse("2026-07-22T10:00:00Z"))

    @Test
    fun `parses a bank available-balance message using the abbreviated 'avl bal' phrasing`() {
        val parsed = InvestmentsTemplateParser.parse(
            msg("Your A/c XX1234 Avl Bal: Rs 45,320.50 as on 22-Jul-26 -HDFC Bank"),
        )
        val update = parsed as? ParsedInvestmentMessage.BankBalanceUpdate
        requireNotNull(update)
        assertEquals("1234", update.accountTail)
        assertEquals(4_532_050L, update.balanceMinor)
        assertEquals(ParseConfidence.HIGH, update.confidence)
    }

    @Test
    fun `parses a bank available-balance message using the full 'available balance' phrasing`() {
        val parsed = InvestmentsTemplateParser.parse(
            msg("Your savings account 5566 has Available Balance: Rs 12,340.00 as of today", sender = "VM-SBIBNK"),
        )
        val update = parsed as? ParsedInvestmentMessage.BankBalanceUpdate
        requireNotNull(update)
        assertEquals("5566", update.accountTail)
        assertEquals(1_234_000L, update.balanceMinor)
    }

    @Test
    fun `parses a credit card statement's total amount due, not the minimum due`() {
        val parsed = InvestmentsTemplateParser.parse(
            msg("Your HDFC Credit Card XX9012 Total Amount Due: Rs 45,231.00 Minimum Amount Due: Rs 2,500.00 due by 05-Aug-26"),
        )
        val update = parsed as? ParsedInvestmentMessage.LiabilityBalanceUpdate
        requireNotNull(update)
        assertEquals("9012", update.accountTail)
        assertEquals(4_523_100L, update.outstandingBalanceMinor)
        assertEquals(LiabilityType.CREDIT_CARD, update.liabilityTypeHint)
    }

    @Test
    fun `parses a loan outstanding-balance message`() {
        val parsed = InvestmentsTemplateParser.parse(
            msg("Your Loan A/c 7788 Outstanding: Rs 250000.00 as on 22-Jul-26"),
        )
        val update = parsed as? ParsedInvestmentMessage.LiabilityBalanceUpdate
        requireNotNull(update)
        assertEquals("7788", update.accountTail)
        assertEquals(25_000_000L, update.outstandingBalanceMinor)
        assertEquals(LiabilityType.LOAN, update.liabilityTypeHint)
    }

    @Test
    fun `parses a mutual fund purchase confirmation, extracting the raw un-normalized scheme name`() {
        val parsed = InvestmentsTemplateParser.parse(
            msg("Your purchase in HDFC Flexicap Fund is successful. Units Allotted: 123.456. Amount: Rs 5,000.00"),
        )
        val purchase = parsed as? ParsedInvestmentMessage.InstrumentPurchase
        requireNotNull(purchase)
        assertEquals(InstrumentType.MUTUAL_FUND, purchase.instrumentTypeHint)
        assertEquals("HDFC Flexicap Fund", purchase.identifierRaw)
        assertEquals(500_000L, purchase.amountMinor)
        assertEquals(123_456_000L, purchase.unitsMicro)
        assertEquals(ParseConfidence.HIGH, purchase.confidence)
    }

    @Test
    fun `parses a stock trade confirmation, extracting the ticker from the buy-quantity-ticker shape`() {
        val parsed = InvestmentsTemplateParser.parse(
            msg("BUY 10 TCS @ 3500.00, total Rs 35,000.00 executed. Order ID 998877"),
        )
        val purchase = parsed as? ParsedInvestmentMessage.InstrumentPurchase
        requireNotNull(purchase)
        assertEquals(InstrumentType.STOCK, purchase.instrumentTypeHint)
        assertEquals("TCS", purchase.identifierRaw)
        assertEquals(3_500_000L, purchase.amountMinor)
        assertNull(purchase.unitsMicro)
    }

    @Test
    fun `a purchase confirmation with no extractable identifier still parses, at MEDIUM confidence`() {
        val parsed = InvestmentsTemplateParser.parse(
            msg("SIP Installment of Rs 5,000.00 processed successfully. Folio 123456789"),
        )
        val purchase = parsed as? ParsedInvestmentMessage.InstrumentPurchase
        requireNotNull(purchase)
        assertEquals(500_000L, purchase.amountMinor)
        assertNull(purchase.identifierRaw)
        assertEquals(ParseConfidence.MEDIUM, purchase.confidence)
    }

    @Test
    fun `a balance message with no extractable account tail produces nothing, not a partial result`() {
        val parsed = InvestmentsTemplateParser.parse(msg("Avl Bal: Rs 10,000.00 for your savings account"))
        assertNull(parsed)
    }

    @Test
    fun `a message matching no template shape at all returns null`() {
        val parsed = InvestmentsTemplateParser.parse(msg("Congratulations! You've won a free gift card. Claim now!"))
        assertNull(parsed)
    }
}
