package com.example.petu.feature.finance.domain.parsing

import com.example.petu.feature.finance.data.model.Direction

enum class ParseConfidence { HIGH, MEDIUM }

/** Structured fields extracted from a [com.example.petu.feature.finance.domain.ingestion.RawMessage] body by [TemplateParser]. */
data class ParsedTxn(
    val amountMinor: Long,
    val direction: Direction,
    val merchantRaw: String,
    val accountTail: String? = null,
    val balanceMinor: Long? = null,
    val confidence: ParseConfidence = ParseConfidence.HIGH,
)
