package com.example.petu.feature.investments.domain.parsing

import com.example.petu.feature.investments.data.model.InstrumentType
import com.example.petu.feature.investments.data.model.LiabilityType

/**
 * Compiled-in template bank (same v1 scope decision as finance's `BankSmsTemplates` -
 * not DB-backed). These are illustrative common shapes of Indian bank/AMC/broker SMS
 * phrasing, **not verified against any real bank/AMC/broker's exact current wording**
 * - the highest-flagged risk of this whole feature. Refine against real (redacted)
 * messages once available, the same way finance's own template bank is meant to
 * grow - [InvestmentsTemplateParserTest]'s fixture corpus is where new shapes/edge
 * cases belong as they're found.
 *
 * Order matters: the first template whose [InvestmentSmsTemplate.requiredKeywords]
 * all match wins.
 */
object InvestmentSmsTemplates {
    val templates: List<InvestmentSmsTemplate> = listOf(
        InvestmentSmsTemplate(
            id = "bank_available_balance",
            kind = InvestmentMessageKind.BANK_BALANCE,
            requiredKeywords = listOf("AVAILABLE BALANCE"),
        ),
        InvestmentSmsTemplate(
            id = "bank_avl_bal",
            kind = InvestmentMessageKind.BANK_BALANCE,
            requiredKeywords = listOf("AVL BAL"),
        ),
        InvestmentSmsTemplate(
            id = "credit_card_total_due",
            kind = InvestmentMessageKind.LIABILITY_BALANCE,
            requiredKeywords = listOf("TOTAL AMOUNT DUE"),
            liabilityTypeHint = LiabilityType.CREDIT_CARD,
        ),
        InvestmentSmsTemplate(
            id = "loan_outstanding",
            kind = InvestmentMessageKind.LIABILITY_BALANCE,
            requiredKeywords = listOf("OUTSTANDING", "LOAN"),
            liabilityTypeHint = LiabilityType.LOAN,
        ),
        InvestmentSmsTemplate(
            id = "mf_units_allotted",
            kind = InvestmentMessageKind.INSTRUMENT_PURCHASE,
            requiredKeywords = listOf("UNITS ALLOTTED"),
            instrumentTypeHint = InstrumentType.MUTUAL_FUND,
        ),
        InvestmentSmsTemplate(
            id = "mf_sip_installment",
            kind = InvestmentMessageKind.INSTRUMENT_PURCHASE,
            requiredKeywords = listOf("SIP INSTALLMENT"),
            instrumentTypeHint = InstrumentType.MUTUAL_FUND,
        ),
        InvestmentSmsTemplate(
            id = "stock_order_executed",
            kind = InvestmentMessageKind.INSTRUMENT_PURCHASE,
            requiredKeywords = listOf("EXECUTED"),
            instrumentTypeHint = InstrumentType.STOCK,
        ),
    )
}
