package com.mrperfectlyfine.petu.feature.finance.domain.parsing

import com.mrperfectlyfine.petu.feature.finance.data.model.Direction
import java.time.LocalDate

enum class ParseConfidence { HIGH, MEDIUM }

/**
 * Structured fields extracted from a [com.mrperfectlyfine.petu.feature.finance.domain.ingestion.RawMessage]
 * body by [TemplateParser]. [merchantRaw] is null when it couldn't be confidently
 * determined - callers still create a transaction from the fields that *were* found
 * (amount is the one field [TemplateParser] never guesses at) rather than discarding
 * the whole message, flagging it for the user to fill in instead.
 */
data class ParsedTxn(
    val amountMinor: Long,
    val currency: String = "INR",
    val direction: Direction,
    val merchantRaw: String?,
    val accountTail: String? = null,
    val balanceMinor: Long? = null,
    /** A date explicitly written in the message body (e.g. "on 14-07-2025"), when found - null otherwise. Callers combine this with the message's actual post time-of-day to get the transaction's real `occurredAt`, since most bank SMS state a date but not a time. */
    val statedDate: LocalDate? = null,
    val confidence: ParseConfidence = ParseConfidence.HIGH,
)
