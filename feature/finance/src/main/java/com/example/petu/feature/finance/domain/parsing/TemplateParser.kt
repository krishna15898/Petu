package com.example.petu.feature.finance.domain.parsing

import com.example.petu.feature.finance.data.model.Direction
import com.example.petu.feature.finance.domain.ingestion.RawMessage

/**
 * Matches a [RawMessage] against [BankSmsTemplates] (or a custom list, for tests) and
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

    private fun findMerchant(body: String, preposition: MerchantPreposition): String? =
        merchantRegex(preposition).find(body)?.groupValues?.get(1)?.trim()?.takeIf { it.isNotEmpty() }

    private val genericDebitKeywords = listOf("debited", "debit", "spent", "paid", "purchase", "withdrawn", "sent")
    private val genericCreditKeywords = listOf("credited", "credit", "received", "refund", "deposited")

    /** Used only when no [SmsTemplate] matched at all, so there's no template-declared direction to trust. */
    private fun genericDirection(body: String): Direction {
        val upper = body.uppercase()
        val hasCredit = genericCreditKeywords.any { upper.contains(it.uppercase()) }
        val hasDebit = genericDebitKeywords.any { upper.contains(it.uppercase()) }
        // Most transactional messages are spends, and an unclear/ambiguous case is more
        // often a badly-worded debit than a credit - defaults to DEBIT rather than
        // refusing to guess, since needsReview already flags this as uncertain.
        return if (hasCredit && !hasDebit) Direction.CREDIT else Direction.DEBIT
    }

    fun parse(message: RawMessage, templates: List<SmsTemplate> = BankSmsTemplates.templates): ParsedTxn? {
        val body = message.body

        val amountText = amountRegex.find(body)?.groupValues?.get(1) ?: return null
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

        return ParsedTxn(
            amountMinor = amountMinor,
            direction = direction,
            merchantRaw = merchant,
            accountTail = accountTail,
            balanceMinor = balanceMinor,
            confidence = if (template != null && merchantFromTemplate != null) ParseConfidence.HIGH else ParseConfidence.MEDIUM,
        )
    }

    /** "1,234.50" -> 123450 (paise). Null for unparsable amount text. */
    internal fun parseAmountToMinor(amountText: String): Long? {
        val value = amountText.replace(",", "").trim().toDoubleOrNull() ?: return null
        return Math.round(value * 100)
    }
}
