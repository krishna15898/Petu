package com.example.petu.feature.investments.domain.parsing

import com.example.petu.feature.investments.data.model.InstrumentType
import com.example.petu.feature.investments.domain.ingestion.RawMessage

/**
 * Matches a [RawMessage] against [InvestmentSmsTemplates] and extracts the fields
 * for whichever [InvestmentMessageKind] the matching template declares.
 *
 * Unlike finance's [com.example.petu.feature.finance.domain.parsing.TemplateParser]
 * (which always returns a partial, `needsReview`-flagged result once an amount is
 * found, even with no template match at all), this parser requires a template match
 * first, since there's no safe "generic" shape to fall back to across three
 * structurally different result kinds - and for the two balance-update kinds
 * specifically, a message with no extractable account-tail digits produces nothing
 * at all (not even a partial result), since the tail is the only way to know *which*
 * instrument/liability a balance figure belongs to.
 */
object InvestmentsTemplateParser {

    private val amountRegex = Regex(
        """(?:rs\.?|inr|₹)\s*([0-9][0-9,]*(?:\.[0-9]{1,2})?)""",
        RegexOption.IGNORE_CASE,
    )

    private val accountTailRegex = Regex(
        """(?:a/?c|acct?|account|card)\b.{0,20}?(\d{3,6})\b""",
        RegexOption.IGNORE_CASE,
    )

    private val availableBalanceRegex = Regex(
        """(?:avl\.?\s*bal|available\s*balance)\.?:?\s*(?:rs\.?|inr|₹)?\s*([0-9][0-9,]*(?:\.[0-9]{1,2})?)""",
        RegexOption.IGNORE_CASE,
    )

    /** Deliberately targets "total (amount) due"/"outstanding" - not "minimum due", which understates the real balance. */
    private val outstandingBalanceRegex = Regex(
        """(?:total\s*(?:amount\s*)?due|outstanding(?:\s*balance)?)\.?:?\s*(?:rs\.?|inr|₹)?\s*([0-9][0-9,]*(?:\.[0-9]{1,2})?)""",
        RegexOption.IGNORE_CASE,
    )

    private val unitsRegex = Regex(
        """units?\s*allotted\.?:?\s*([0-9][0-9,]*(?:\.[0-9]{1,4})?)""",
        RegexOption.IGNORE_CASE,
    )

    /** "purchase in HDFC Flexicap Fund is successful" -> "HDFC Flexicap Fund". */
    private val schemeNameRegex = Regex(
        """\bin\s+([a-zA-Z0-9@._&\- ]{2,60}?)(?=[.,]|\s+is\b|\s+units\b|\s+folio\b|$)""",
        RegexOption.IGNORE_CASE,
    )

    /** "BUY 10 TCS @ ..." -> "TCS". */
    private val tickerRegex = Regex(
        """\b(?:buy|sell)\s+[0-9,]+\s+([A-Za-z]{2,10})\b""",
        RegexOption.IGNORE_CASE,
    )

    fun parse(message: RawMessage, templates: List<InvestmentSmsTemplate> = InvestmentSmsTemplates.templates): ParsedInvestmentMessage? {
        val body = message.body
        val template = templates.firstOrNull { t -> t.requiredKeywords.all { body.contains(it, ignoreCase = true) } } ?: return null

        return when (template.kind) {
            InvestmentMessageKind.BANK_BALANCE -> {
                val tail = accountTailRegex.find(body)?.groupValues?.get(1) ?: return null
                val balanceMinor = availableBalanceRegex.find(body)?.groupValues?.get(1)?.let(::parseAmountToMinor) ?: return null
                ParsedInvestmentMessage.BankBalanceUpdate(accountTail = tail, balanceMinor = balanceMinor, confidence = ParseConfidence.HIGH)
            }

            InvestmentMessageKind.LIABILITY_BALANCE -> {
                val tail = accountTailRegex.find(body)?.groupValues?.get(1) ?: return null
                val outstandingMinor = outstandingBalanceRegex.find(body)?.groupValues?.get(1)?.let(::parseAmountToMinor) ?: return null
                ParsedInvestmentMessage.LiabilityBalanceUpdate(
                    accountTail = tail,
                    outstandingBalanceMinor = outstandingMinor,
                    liabilityTypeHint = template.liabilityTypeHint,
                    confidence = ParseConfidence.HIGH,
                )
            }

            InvestmentMessageKind.INSTRUMENT_PURCHASE -> {
                val amountMinor = amountRegex.find(body)?.groupValues?.get(1)?.let(::parseAmountToMinor) ?: return null
                val identifier = schemeNameRegex.find(body)?.groupValues?.get(1)?.trim()?.takeIf { it.isNotEmpty() }
                    ?: tickerRegex.find(body)?.groupValues?.get(1)
                val unitsMicro = unitsRegex.find(body)?.groupValues?.get(1)?.let(::parseUnitsToMicro)
                ParsedInvestmentMessage.InstrumentPurchase(
                    instrumentTypeHint = template.instrumentTypeHint ?: InstrumentType.MUTUAL_FUND,
                    identifierRaw = identifier,
                    amountMinor = amountMinor,
                    unitsMicro = unitsMicro,
                    confidence = if (identifier != null) ParseConfidence.HIGH else ParseConfidence.MEDIUM,
                )
            }
        }
    }

    /** "1,234.50" -> 123450 (paise). Null for unparsable amount text. */
    internal fun parseAmountToMinor(amountText: String): Long? {
        val value = amountText.replace(",", "").trim().toDoubleOrNull() ?: return null
        return Math.round(value * 100)
    }

    /** "123.456" -> 123456000 (units x 1,000,000, the Instrument.unitsMicro convention). */
    internal fun parseUnitsToMicro(unitsText: String): Long? {
        val value = unitsText.replace(",", "").trim().toDoubleOrNull() ?: return null
        return Math.round(value * 1_000_000)
    }
}
