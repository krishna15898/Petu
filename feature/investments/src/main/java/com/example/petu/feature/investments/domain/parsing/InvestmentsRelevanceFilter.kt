package com.example.petu.feature.investments.domain.parsing

/**
 * Cheap keyword heuristics run before the template parser, mirroring finance's
 * [com.example.petu.feature.finance.domain.parsing.RelevanceFilter] but tuned for
 * investment-related keywords (bank/liability balance figures, mutual fund/broker
 * purchase confirmations) instead of transaction keywords.
 */
object InvestmentsRelevanceFilter {

    private val otpKeywords = listOf(
        "OTP", "ONE TIME PASSWORD", "VERIFICATION CODE", "SECURITY CODE", "LOGIN CODE",
    )

    private val promoKeywords = listOf(
        "OFFER", "CASHBACK UPTO", "% OFF", "DISCOUNT", "SALE IS LIVE", "WIN ", "CONGRATULATIONS", "T&C APPLY",
    )

    private val investmentKeywords = listOf(
        // bank / liability balance
        "AVAILABLE BALANCE", "AVL BAL", "AVL. BAL", "OUTSTANDING", "TOTAL AMOUNT DUE", "MINIMUM AMOUNT DUE",
        // mutual fund / broker purchase confirmations
        "UNITS ALLOTTED", "FOLIO", "SIP INSTALLMENT", "EXECUTED", "ORDER EXECUTED",
    )

    /** True if [body] looks investment-related: not an OTP, not a pure promo, and contains at least one investment keyword. */
    fun isLikelyInvestmentRelated(body: String): Boolean {
        val upper = body.uppercase()
        if (otpKeywords.any { upper.contains(it) }) return false
        val looksPromotional = promoKeywords.any { upper.contains(it) }
        val looksRelevant = investmentKeywords.any { upper.contains(it) }
        if (looksPromotional && !looksRelevant) return false
        return looksRelevant
    }
}
