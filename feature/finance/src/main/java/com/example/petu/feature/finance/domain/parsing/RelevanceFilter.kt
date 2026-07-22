package com.example.petu.feature.finance.domain.parsing

/**
 * Cheap keyword/sender heuristics run before the (comparatively expensive) template
 * parser. Real-world bank/UPI sender traffic is majority OTP and promotional messages -
 * dropping those here keeps the template parser and review queue from drowning in noise.
 */
object RelevanceFilter {

    private val otpKeywords = listOf(
        "OTP", "ONE TIME PASSWORD", "VERIFICATION CODE", "SECURITY CODE", "LOGIN CODE",
    )

    private val promoKeywords = listOf(
        "OFFER", "CASHBACK UPTO", "% OFF", "DISCOUNT", "SALE IS LIVE", "WIN ", "CONGRATULATIONS", "T&C APPLY",
    )

    private val transactionKeywords = listOf(
        "DEBITED", "CREDITED", "SPENT", "PAID", "RECEIVED", "WITHDRAWN", "TRANSFERRED",
        "DEBIT", "CREDIT", "PURCHASE",
    )

    /**
     * True if [body] looks like a real transaction message: not an OTP, not a pure
     * promo (a promo *mentioning* a real debit/credit, e.g. "cashback credited to your
     * account", still passes), and it does contain at least one transaction keyword.
     */
    fun isLikelyTransactional(body: String): Boolean {
        val upper = body.uppercase()
        if (otpKeywords.any { upper.contains(it) }) return false
        val looksPromotional = promoKeywords.any { upper.contains(it) }
        val looksTransactional = transactionKeywords.any { upper.contains(it) }
        if (looksPromotional && !looksTransactional) return false
        return looksTransactional
    }
}
