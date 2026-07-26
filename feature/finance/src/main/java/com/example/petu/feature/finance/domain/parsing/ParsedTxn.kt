package com.example.petu.feature.finance.domain.parsing

import com.example.petu.feature.finance.data.model.Direction

enum class ParseConfidence { HIGH, MEDIUM }

/**
 * Structured fields extracted from a [com.example.petu.feature.finance.domain.ingestion.RawMessage]
 * body by [TemplateParser]. [merchantRaw] is null when it couldn't be confidently
 * determined - callers still create a transaction from the fields that *were* found
 * (amount is the one field [TemplateParser] never guesses at) rather than discarding
 * the whole message, flagging it for the user to fill in instead.
 */
data class ParsedTxn(
    val amountMinor: Long,
    val direction: Direction,
    val merchantRaw: String?,
    val accountTail: String? = null,
    val balanceMinor: Long? = null,
    val confidence: ParseConfidence = ParseConfidence.HIGH,
)
