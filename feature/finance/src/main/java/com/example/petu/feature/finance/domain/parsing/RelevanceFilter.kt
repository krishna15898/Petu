package com.example.petu.feature.finance.domain.parsing

/**
 * Cheap high-precision transaction filter run before parsing/AI.
 *
 * Bank/card senders also post marketing, EMI, balance-transfer and account-service
 * notifications containing words such as "credit" or "transfer". Those must not turn
 * into zero-amount review transactions just because a financial word appeared.
 */
object RelevanceFilter {

    private val otpKeywords = listOf(
        "OTP", "ONE TIME PASSWORD", "VERIFICATION CODE", "SECURITY CODE", "LOGIN CODE",
    )

    private val promoKeywords = listOf(
        "OFFER", "CASHBACK UPTO", "% OFF", "DISCOUNT", "SALE IS LIVE", "WIN ",
        "CONGRATULATIONS", "T&C APPLY", "BALANCE TRANSFER", "EMI FACILITY",
        "APPLY NOW", "CLICK HERE",
    )

    // These verbs describe an event that actually happened. They are strong enough to
    // keep even a malformed transaction notification whose amount could not be parsed.
    private val strongTransactionKeywords = listOf(
        "DEBITED", "CREDITED", "SPENT", "PAID", "RECEIVED", "WITHDRAWN",
        "PURCHASED", "REFUNDED", "DEPOSITED",
    )

    // These words are common in product/marketing copy ("credit card", "balance
    // transfer") so they only count when paired with an explicit currency amount.
    private val weakTransactionKeywords = listOf(
        "DEBIT", "CREDIT", "TRANSFERRED", "TRANSFER", "PURCHASE",
    )

    private val currencyAmountRegex = Regex(
        """(?:rs\.?|inr|₹)\s*[0-9][0-9,]*(?:\.[0-9]{1,2})?""",
        RegexOption.IGNORE_CASE,
    )

    fun isLikelyTransactional(body: String): Boolean {
        val upper = body.uppercase()
        if (otpKeywords.any { upper.contains(it) }) return false

        val hasStrongEvent = strongTransactionKeywords.any { upper.contains(it) }
        val hasWeakFinancialWord = weakTransactionKeywords.any { upper.contains(it) }
        val hasAmount = currencyAmountRegex.containsMatchIn(body)
        val looksPromotional = promoKeywords.any { upper.contains(it) }
        val looksLikeBillOrStatement = (
            upper.contains("BILL") && (
                upper.contains("GENERATED") ||
                    upper.contains("PAYABLE AMOUNT") ||
                    upper.contains("PAYMENT DUE") ||
                    upper.contains("DUE BY") ||
                    upper.contains("BILL SUMMARY")
                )
            ) ||
            (upper.contains("STATEMENT") && upper.contains("GENERATED"))

        // A real explicit transaction event wins even if the message also contains
        // promo-ish wording (for example, a cashback that was actually credited).
        if (hasStrongEvent) return true

        // Bill/statement generation is a request to pay later, not money that already
        // moved. This specifically guards monthly telecom/electricity/water statements
        // that contain amounts, "credit card", and payment links.
        if (looksLikeBillOrStatement) return false

        // Weak financial terminology is accepted only when the notification also has
        // a concrete amount and doesn't read like marketing copy.
        return hasWeakFinancialWord && hasAmount && !looksPromotional
    }
}
