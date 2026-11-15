package com.mrperfectlyfine.petu.feature.finance.domain.parsing

import com.mrperfectlyfine.petu.feature.finance.data.model.Direction

internal data class CompletedOtpTransaction(
    val body: String,
    val currency: String,
    val amountText: String,
    val direction: Direction,
)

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

    private val nonTransactionStatusPhrases = listOf(
        "BILL HAS BEEN GENERATED",
        "BILL GENERATED",
        "CURRENT MONTH PAYABLE AMOUNT",
        "AMOUNT DUE",
        "DUE BY",
        "BILL SUMMARY",
        "STATEMENT HAS BEEN GENERATED",
        "STATEMENT GENERATED",
    )

    private val currencyAmountRegex = Regex(
        "(rs\\.?|inr|₹|sgd|usd|\\$|eur|€|gbp|£|aed|thb|฿)\\s*([0-9][0-9,]*(?:\\.[0-9]{1,2})?)",
        RegexOption.IGNORE_CASE,
    )
    private val completedCurrencyAmountRegex = Regex(
        "(?<![\\p{L}\\p{N}_])" + currencyAmountRegex.pattern + "(?![0-9]|[.,][0-9])",
        RegexOption.IGNORE_CASE,
    )

    private val clauseBoundaryRegex = Regex("""[;!\n]|,(?=\s)|(?<![Rr][Ss])\.(?=\s|$)""")
    private val safetyWarningRegex = Regex(
        """\b(?:never|do\s+not|don't)\s+(?:share|disclose|reveal)\b""",
        RegexOption.IGNORE_CASE,
    )
    private val amountThenEventRegex = Regex(
        """^\s+(?:(?:has|have)\s+been\s+|was\s+|is\s+)?(?:successfully\s+)?(debited|credited)\b""",
        RegexOption.IGNORE_CASE,
    )
    private val eventThenAmountRegex = Regex(
        """\b(debited|credited)\s+(?:successfully\s+)?(?:(?:by|with|of|for)\s+)?$""",
        RegexOption.IGNORE_CASE,
    )
    private val nonCompletedPrefixRegex = Regex(
        """\b(?:will|would|shall|may|might|can|could|should|must|cannot|can't|won't|wouldn't|pending|awaiting|request(?:ed)?|authori[sz](?:e|ed|ation)|approval|expected|scheduled|whether)\b|\b(?:not|never|no|hasn't|haven't|wasn't|weren't|isn't|aren't|to)(?:\s+\w+){0,3}\s*$""",
        RegexOption.IGNORE_CASE,
    )
    private val conditionalContextRegex = Regex(
        """\b(?:if|once|upon|when|unless|pending|awaiting)\b|\bafter\s+(?:you|approval|authori[sz]ation|verification|confirmation)\b""",
        RegexOption.IGNORE_CASE,
    )
    private val sharedAmountEventRegex = Regex(
        completedCurrencyAmountRegex.pattern + "\\s*(?:and|,)\\s*" +
            completedCurrencyAmountRegex.pattern + amountThenEventRegex.pattern.removePrefix("^"),
        RegexOption.IGNORE_CASE,
    )

    /** Shared with the parser so an OTP's request amount cannot become the spend. */
    internal fun completedOtpTransaction(body: String): CompletedOtpTransaction? {
        if (otpKeywords.none { body.contains(it, ignoreCase = true) }) return null
        if (sharedAmountEventRegex.containsMatchIn(body)) return null
        val events = mutableListOf<CompletedOtpTransaction>()
        for (rawClause in body.split(clauseBoundaryRegex)) {
            val clause = safetyWarningRegex.find(rawClause)?.let { rawClause.substring(0, it.range.first) } ?: rawClause
            if ('?' in clause || conditionalContextRegex.containsMatchIn(clause)) continue
            for (amount in completedCurrencyAmountRegex.findAll(clause)) {
                val amountText = amount.groupValues[2]
                if (amountText.replace(",", "").toBigDecimalOrNull()?.signum() != 1) continue
                val prefix = clause.substring(0, amount.range.first)
                val suffix = clause.substring(amount.range.last + 1)
                val after = amountThenEventRegex.find(suffix)
                val before = eventThenAmountRegex.find(prefix)
                for ((event, governingPrefix) in listOfNotNull(
                    after?.let { it.groupValues[1] to prefix },
                    before?.let { it.groupValues[1] to prefix.substring(0, it.range.first) },
                )) {
                    if (nonCompletedPrefixRegex.containsMatchIn(governingPrefix)) continue
                    events += CompletedOtpTransaction(
                        body = clause.trim(), currency = amount.groupValues[1], amountText = amountText,
                        direction = if (event.equals("credited", true)) Direction.CREDIT else Direction.DEBIT,
                    )
                }
            }
        }
        return events.singleOrNull()
    }

    private val sentCurrencyPayment = Regex(
        """^\s*(?:[^\r\n:]{1,120}:\s*)?sent\s+(?:rs\.?|inr|₹)\s*[0-9][0-9,]*(?:\.[0-9]{1,2})?\b""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.MULTILINE),
    )
    private val bankAccountContext = Regex("""\b(?:a/?c|acct?|account)\b""", RegexOption.IGNORE_CASE)

    fun isLikelyTransactional(body: String): Boolean {
        val upper = body.uppercase()
        if (otpKeywords.any { upper.contains(it) }) return completedOtpTransaction(body) != null

        val hasSentPayment = sentCurrencyPayment.containsMatchIn(body) && bankAccountContext.containsMatchIn(body)
        val hasStrongEvent = strongTransactionKeywords.any { upper.contains(it) }
        val hasWeakFinancialWord = weakTransactionKeywords.any { upper.contains(it) }
        val hasAmount = currencyAmountRegex.containsMatchIn(body)
        val looksPromotional = promoKeywords.any { upper.contains(it) }
        val isStatusOnly = nonTransactionStatusPhrases.any { upper.contains(it) }

        // A generated bill/statement or amount-due notice is not a completed money
        // movement. Reject it unless the same notification also states that a real
        // debit/credit/payment/refund already happened.
        if (isStatusOnly && !hasStrongEvent && !hasSentPayment) return false

        // A real explicit transaction event wins even if the message also contains
        // promo-ish wording (for example, a cashback that was actually credited).
        if (hasStrongEvent || (hasSentPayment && !looksPromotional)) return true

        // Weak financial terminology is accepted only when the notification also has
        // a concrete amount and doesn't read like marketing copy.
        return hasWeakFinancialWord && hasAmount && !looksPromotional
    }
}
