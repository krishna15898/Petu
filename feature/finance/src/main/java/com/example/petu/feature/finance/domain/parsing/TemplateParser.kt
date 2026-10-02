package com.example.petu.feature.finance.domain.parsing

import com.example.petu.feature.finance.data.model.Direction
import com.example.petu.feature.finance.domain.ingestion.IngestPipeline
import com.example.petu.feature.finance.domain.ingestion.RawMessage
import java.time.LocalDate

/**
 * Matches a [RawMessage] against [BankMessageTemplates] (or a custom list, for tests) and
 * extracts amount/direction/merchant/account-tail/balance. Amount/account-tail/balance
 * use shared regexes rather than per-template ones - real bank messages vary mostly in
 * their surrounding keywords and merchant preposition, not in how a rupee amount or an
 * account tail is written.
 *
 * Amount is the only field that must be found for [parse] to return anything at all -
 * every other field degrades gracefully (a missing direction falls back to a generic
 * keyword guess, a missing merchant is left null) rather than failing the whole parse,
 * so a message that doesn't fully match any template still produces a usable, if
 * [ParseConfidence.MEDIUM], starting point instead of nothing. [IngestPipeline] surfaces
 * that as a transaction flagged `needsReview` rather than routing it to the review queue
 * with no transaction at all.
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
        "(rs\\.?|inr|₹|sgd|usd|\\$|eur|€|gbp|£|aed|thb|฿)\\s*([0-9][0-9,]*(?:\\.[0-9]{1,2})?)",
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

    private val monthAbbreviations = mapOf(
        "jan" to 1, "feb" to 2, "mar" to 3, "apr" to 4, "may" to 5, "jun" to 6,
        "jul" to 7, "aug" to 8, "sep" to 9, "oct" to 10, "nov" to 11, "dec" to 12,
    )

    /** "22-Jul-26", "22-Jul-2026", "22 Jul 2026" - day-month-year, abbreviated month name. */
    private val abbreviatedMonthDateRegex = Regex(
        """\b(\d{1,2})[-\s](jan|feb|mar|apr|may|jun|jul|aug|sep|oct|nov|dec)[-\s](\d{2,4})\b""",
        RegexOption.IGNORE_CASE,
    )

    /**
     * "14-07-2025", "14/07/2025" - day-month-year, numeric, matching the DD-MM-YYYY
     * convention Indian bank/UPI SMS use (day-first, never month-first). Requires a
     * 4-digit year specifically - a 2-digit-year numeric date is too easy to
     * false-positive on an unrelated short digit sequence (a reference/account
     * fragment), whereas requiring a literal month name makes the abbreviated form
     * above safe with a shorter year.
     */
    private val numericDateRegex = Regex("""\b(\d{1,2})[-/](\d{1,2})[-/](\d{4})\b""")

    /** A date explicitly written in the message (e.g. "on 14-07-2025"), if any - see [ParsedTxn.statedDate]. */
    private fun findStatedDate(body: String): LocalDate? {
        abbreviatedMonthDateRegex.find(body)?.let { match ->
            val day = match.groupValues[1].toIntOrNull()
            val month = monthAbbreviations[match.groupValues[2].lowercase()]
            val year = normalizeYear(match.groupValues[3])
            if (day != null && month != null) {
                runCatching { LocalDate.of(year, month, day) }.getOrNull()?.let { return it }
            }
        }
        numericDateRegex.find(body)?.let { match ->
            val day = match.groupValues[1].toIntOrNull()
            val month = match.groupValues[2].toIntOrNull()
            val year = match.groupValues[3].toIntOrNull()
            if (day != null && month != null && year != null) {
                runCatching { LocalDate.of(year, month, day) }.getOrNull()?.let { return it }
            }
        }
        return null
    }

    private fun normalizeYear(raw: String): Int {
        val value = raw.toInt()
        return if (raw.length <= 2) 2000 + value else value
    }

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

    private fun findMerchant(body: String, preposition: MerchantPreposition): String? =
        merchantRegex(preposition).find(body)?.groupValues?.get(1)?.trim()?.takeIf { it.isNotEmpty() }

    private val genericDebitKeywords = listOf("debited", "debit", "spent", "paid", "purchase", "withdrawn", "sent")
    private val genericCreditKeywords = listOf("credited", "credit", "received", "refund", "deposited")

    /** Used only when no [MessageTemplate] matched at all, so there's no template-declared direction to trust. */
    private fun genericDirection(body: String): Direction {
        val upper = body.uppercase()
        val hasCredit = genericCreditKeywords.any { upper.contains(it.uppercase()) }
        val hasDebit = genericDebitKeywords.any { upper.contains(it.uppercase()) }
        // Most transactional messages are spends, and an unclear/ambiguous case is more
        // often a badly-worded debit than a credit - defaults to DEBIT rather than
        // refusing to guess, since needsReview already flags this as uncertain.
        return if (hasCredit && !hasDebit) Direction.CREDIT else Direction.DEBIT
    }

    fun parse(message: RawMessage, templates: List<MessageTemplate> = BankMessageTemplates.templates): ParsedTxn? {
        val body = message.body

        val amountMatch = amountRegex.find(body) ?: return null
        val currency = normalizeCurrency(amountMatch.groupValues[1])
        val amountText = amountMatch.groupValues[2]
        val amountMinor = parseAmountToMinor(amountText) ?: return null

        val template = templates.firstOrNull { t -> t.requiredKeywords.all { body.contains(it, ignoreCase = true) } }
        val direction = template?.direction ?: genericDirection(body)

        // Template's own preposition first; if that comes up empty (or no template
        // matched), try the others generically rather than giving up on merchant
        // entirely - real messages occasionally use a different preposition than the
        // template's usual one (e.g. "debited ... at Croma" instead of "... to Croma").
        // Needing the generic fallback (even when it succeeds) still means the
        // template's own shape assumption didn't hold, so it only counts as a full
        // HIGH-confidence match when the template's declared preposition hit directly.
        val merchantFromTemplate = template?.let { findMerchant(body, it.merchantPreposition) }
        val merchant = merchantFromTemplate
            ?: MerchantPreposition.entries.firstNotNullOfOrNull { findMerchant(body, it) }

        val accountTail = accountTailRegex.find(body)?.groupValues?.get(1)
        val balanceMinor = balanceRegex.find(body)?.groupValues?.get(1)?.let { parseAmountToMinor(it) }
        val statedDate = findStatedDate(body)

        return ParsedTxn(
            amountMinor = amountMinor,
            currency = currency,
            direction = direction,
            merchantRaw = merchant,
            accountTail = accountTail,
            balanceMinor = balanceMinor,
            statedDate = statedDate,
            confidence = if (template != null && merchantFromTemplate != null) ParseConfidence.HIGH else ParseConfidence.MEDIUM,
        )
    }

    private fun normalizeCurrency(raw: String): String = when (raw.trim().uppercase()) {
        "RS", "RS.", "INR", "₹" -> "INR"
        "SGD" -> "SGD"
        "USD", "$" -> "USD"
        "EUR", "€" -> "EUR"
        "GBP", "£" -> "GBP"
        "AED" -> "AED"
        "THB", "฿" -> "THB"
        else -> raw.trim().uppercase()
    }

    /** "1,234.50" -> 123450 (minor currency units). Null for unparsable amount text. */
    internal fun parseAmountToMinor(amountText: String): Long? {
        val value = amountText.replace(",", "").trim().toDoubleOrNull() ?: return null
        return Math.round(value * 100)
    }
}
}|eur|€|gbp|£|aed|thb|฿)\s*([0-9][0-9,]*(?:\.[0-9]{1,2})?)""",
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

    private val monthAbbreviations = mapOf(
        "jan" to 1, "feb" to 2, "mar" to 3, "apr" to 4, "may" to 5, "jun" to 6,
        "jul" to 7, "aug" to 8, "sep" to 9, "oct" to 10, "nov" to 11, "dec" to 12,
    )

    /** "22-Jul-26", "22-Jul-2026", "22 Jul 2026" - day-month-year, abbreviated month name. */
    private val abbreviatedMonthDateRegex = Regex(
        """\b(\d{1,2})[-\s](jan|feb|mar|apr|may|jun|jul|aug|sep|oct|nov|dec)[-\s](\d{2,4})\b""",
        RegexOption.IGNORE_CASE,
    )

    /**
     * "14-07-2025", "14/07/2025" - day-month-year, numeric, matching the DD-MM-YYYY
     * convention Indian bank/UPI SMS use (day-first, never month-first). Requires a
     * 4-digit year specifically - a 2-digit-year numeric date is too easy to
     * false-positive on an unrelated short digit sequence (a reference/account
     * fragment), whereas requiring a literal month name makes the abbreviated form
     * above safe with a shorter year.
     */
    private val numericDateRegex = Regex("""\b(\d{1,2})[-/](\d{1,2})[-/](\d{4})\b""")

    /** A date explicitly written in the message (e.g. "on 14-07-2025"), if any - see [ParsedTxn.statedDate]. */
    private fun findStatedDate(body: String): LocalDate? {
        abbreviatedMonthDateRegex.find(body)?.let { match ->
            val day = match.groupValues[1].toIntOrNull()
            val month = monthAbbreviations[match.groupValues[2].lowercase()]
            val year = normalizeYear(match.groupValues[3])
            if (day != null && month != null) {
                runCatching { LocalDate.of(year, month, day) }.getOrNull()?.let { return it }
            }
        }
        numericDateRegex.find(body)?.let { match ->
            val day = match.groupValues[1].toIntOrNull()
            val month = match.groupValues[2].toIntOrNull()
            val year = match.groupValues[3].toIntOrNull()
            if (day != null && month != null && year != null) {
                runCatching { LocalDate.of(year, month, day) }.getOrNull()?.let { return it }
            }
        }
        return null
    }

    private fun normalizeYear(raw: String): Int {
        val value = raw.toInt()
        return if (raw.length <= 2) 2000 + value else value
    }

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

    private fun findMerchant(body: String, preposition: MerchantPreposition): String? =
        merchantRegex(preposition).find(body)?.groupValues?.get(1)?.trim()?.takeIf { it.isNotEmpty() }

    private val genericDebitKeywords = listOf("debited", "debit", "spent", "paid", "purchase", "withdrawn", "sent")
    private val genericCreditKeywords = listOf("credited", "credit", "received", "refund", "deposited")

    /** Used only when no [MessageTemplate] matched at all, so there's no template-declared direction to trust. */
    private fun genericDirection(body: String): Direction {
        val upper = body.uppercase()
        val hasCredit = genericCreditKeywords.any { upper.contains(it.uppercase()) }
        val hasDebit = genericDebitKeywords.any { upper.contains(it.uppercase()) }
        // Most transactional messages are spends, and an unclear/ambiguous case is more
        // often a badly-worded debit than a credit - defaults to DEBIT rather than
        // refusing to guess, since needsReview already flags this as uncertain.
        return if (hasCredit && !hasDebit) Direction.CREDIT else Direction.DEBIT
    }

    fun parse(message: RawMessage, templates: List<MessageTemplate> = BankMessageTemplates.templates): ParsedTxn? {
        val body = message.body

        val amountMatch = amountRegex.find(body) ?: return null
        val currency = normalizeCurrency(amountMatch.groupValues[1])
        val amountText = amountMatch.groupValues[2]
        val amountMinor = parseAmountToMinor(amountText) ?: return null

        val template = templates.firstOrNull { t -> t.requiredKeywords.all { body.contains(it, ignoreCase = true) } }
        val direction = template?.direction ?: genericDirection(body)

        // Template's own preposition first; if that comes up empty (or no template
        // matched), try the others generically rather than giving up on merchant
        // entirely - real messages occasionally use a different preposition than the
        // template's usual one (e.g. "debited ... at Croma" instead of "... to Croma").
        // Needing the generic fallback (even when it succeeds) still means the
        // template's own shape assumption didn't hold, so it only counts as a full
        // HIGH-confidence match when the template's declared preposition hit directly.
        val merchantFromTemplate = template?.let { findMerchant(body, it.merchantPreposition) }
        val merchant = merchantFromTemplate
            ?: MerchantPreposition.entries.firstNotNullOfOrNull { findMerchant(body, it) }

        val accountTail = accountTailRegex.find(body)?.groupValues?.get(1)
        val balanceMinor = balanceRegex.find(body)?.groupValues?.get(1)?.let { parseAmountToMinor(it) }
        val statedDate = findStatedDate(body)

        return ParsedTxn(
            amountMinor = amountMinor,
            currency = currency,
            direction = direction,
            merchantRaw = merchant,
            accountTail = accountTail,
            balanceMinor = balanceMinor,
            statedDate = statedDate,
            confidence = if (template != null && merchantFromTemplate != null) ParseConfidence.HIGH else ParseConfidence.MEDIUM,
        )
    }

    private fun normalizeCurrency(raw: String): String = when (raw.trim().uppercase()) {
        "RS", "RS.", "INR", "₹" -> "INR"
        "SGD" -> "SGD"
        "USD", "$" -> "USD"
        "EUR", "€" -> "EUR"
        "GBP", "£" -> "GBP"
        "AED" -> "AED"
        "THB", "฿" -> "THB"
        else -> raw.trim().uppercase()
    }

    /** "1,234.50" -> 123450 (minor currency units). Null for unparsable amount text. */
    internal fun parseAmountToMinor(amountText: String): Long? {
        val value = amountText.replace(",", "").trim().toDoubleOrNull() ?: return null
        return Math.round(value * 100)
    }
}
