package com.example.petu.feature.finance.domain.parsing

import com.example.petu.feature.finance.domain.ingestion.RawMessage

/**
 * Matches a [RawMessage] against [BankSmsTemplates] (or a custom list, for tests) and
 * extracts amount/direction/merchant/account-tail/balance. Amount/account-tail/balance
 * use shared regexes rather than per-template ones - real bank messages vary mostly in
 * their surrounding keywords and merchant preposition, not in how a rupee amount or an
 * account tail is written.
 *
 * Known limitation: amount extraction takes the *first* currency-prefixed number in the
 * body. Most bank messages put the transaction amount before any balance figure, so
 * this is usually right, but a message that leads with balance would fool it - exactly
 * the kind of gap the review queue and (future, LLM-assisted) extraction fallback exist
 * to catch; this deterministic parser intentionally trades some recall for zero
 * external dependencies and full unit-testability.
 */
object TemplateParser {

    private val amountRegex = Regex(
        """(?:rs\.?|inr|₹)\s*([0-9][0-9,]*(?:\.[0-9]{1,2})?)""",
        RegexOption.IGNORE_CASE,
    )

    private val accountTailRegex = Regex(
        """(?:a/?c|acct?|account|card)\b.{0,20}?(\d{3,6})\b""",
        RegexOption.IGNORE_CASE,
    )

    private val balanceRegex = Regex(
        """(?:avl\.?\s*bal|available\s*balance|bal)\.?:?\s*(?:rs\.?|inr|₹)?\s*([0-9][0-9,]*(?:\.[0-9]{1,2})?)""",
        RegexOption.IGNORE_CASE,
    )

    private fun merchantRegex(preposition: MerchantPreposition): Regex {
        val word = when (preposition) {
            MerchantPreposition.TO -> "to"
            MerchantPreposition.FROM -> "from"
            MerchantPreposition.AT -> "at"
        }
        return Regex(
            """\b$word\s+([a-zA-Z0-9@._&\- ]{2,40}?)(?=[.,]|\s+on\b|\s+ref\b|\s+upi\b|\s+avl\b|\s+bal\b|$)""",
            RegexOption.IGNORE_CASE,
        )
    }

    fun parse(message: RawMessage, templates: List<SmsTemplate> = BankSmsTemplates.templates): ParsedTxn? {
        val body = message.body
        val template = templates.firstOrNull { t -> t.requiredKeywords.all { body.contains(it, ignoreCase = true) } }
            ?: return null

        val amountText = amountRegex.find(body)?.groupValues?.get(1) ?: return null
        val amountMinor = parseAmountToMinor(amountText) ?: return null

        val merchant = merchantRegex(template.merchantPreposition).find(body)
            ?.groupValues?.get(1)?.trim()?.takeIf { it.isNotEmpty() }
            ?: message.sender

        val accountTail = accountTailRegex.find(body)?.groupValues?.get(1)
        val balanceMinor = balanceRegex.find(body)?.groupValues?.get(1)?.let { parseAmountToMinor(it) }

        return ParsedTxn(
            amountMinor = amountMinor,
            direction = template.direction,
            merchantRaw = merchant,
            accountTail = accountTail,
            balanceMinor = balanceMinor,
            confidence = ParseConfidence.HIGH,
        )
    }

    /** "1,234.50" -> 123450 (paise). Null for unparsable amount text. */
    internal fun parseAmountToMinor(amountText: String): Long? {
        val value = amountText.replace(",", "").trim().toDoubleOrNull() ?: return null
        return Math.round(value * 100)
    }
}
