package com.example.petu.feature.investments.domain.parsing

import com.example.petu.feature.investments.data.model.InstrumentType
import com.example.petu.feature.investments.data.model.LiabilityType

/**
 * Compiled-in template bank (same v1 scope decision as finance's `BankMessageTemplates` -
 * not DB-backed). These are illustrative common shapes of Indian bank/AMC/broker message
 * phrasing, **not verified against any real bank/AMC/broker's exact current wording**
 * - the highest-flagged risk of this whole feature. Refine against real (redacted)
 * messages once available, the same way finance's own template bank is meant to
 * grow - `InvestmentsTemplateParserTest`'s fixture corpus is where new shapes/edge
 * cases belong as they're found.
 *
 * Order matters: the first template whose [InvestmentMessageTemplate.requiredKeywords]
 * all match wins.
 */
object InvestmentMessageTemplates {
    val templates: List<InvestmentMessageTemplate> = listOf(
        InvestmentMessageTemplate(
            id = "bank_available_balance",
            kind = InvestmentMessageKind.BANK_BALANCE,
            requiredKeywords = listOf("AVAILABLE BALANCE"),
        ),
        InvestmentMessageTemplate(
            id = "bank_avl_bal",
            kind = InvestmentMessageKind.BANK_BALANCE,
            requiredKeywords = listOf("AVL BAL"),
        ),
        InvestmentMessageTemplate(
            id = "credit_card_total_due",
            kind = InvestmentMessageKind.LIABILITY_BALANCE,
            requiredKeywords = listOf("TOTAL AMOUNT DUE"),
            liabilityTypeHint = LiabilityType.CREDIT_CARD,
        ),
        InvestmentMessageTemplate(
            id = "loan_outstanding",
            kind = InvestmentMessageKind.LIABILITY_BALANCE,
            requiredKeywords = listOf("OUTSTANDING", "LOAN"),
            liabilityTypeHint = LiabilityType.LOAN,
        ),
        InvestmentMessageTemplate(
            id = "mf_units_allotted",
            kind = InvestmentMessageKind.INSTRUMENT_PURCHASE,
            requiredKeywords = listOf("UNITS ALLOTTED"),
            instrumentTypeHint = InstrumentType.MUTUAL_FUND,
        ),
        InvestmentMessageTemplate(
            id = "mf_sip_installment",
            kind = InvestmentMessageKind.INSTRUMENT_PURCHASE,
            requiredKeywords = listOf("SIP INSTALLMENT"),
            instrumentTypeHint = InstrumentType.MUTUAL_FUND,
        ),
        InvestmentMessageTemplate(
            id = "stock_order_executed",
            kind = InvestmentMessageKind.INSTRUMENT_PURCHASE,
            requiredKeywords = listOf("EXECUTED"),
            instrumentTypeHint = InstrumentType.STOCK,
        ),
    )
}
