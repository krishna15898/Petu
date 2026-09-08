package com.example.petu.feature.investments.domain.parsing

import com.example.petu.feature.investments.data.model.InstrumentType
import com.example.petu.feature.investments.data.model.LiabilityType

enum class InvestmentMessageKind { BANK_BALANCE, LIABILITY_BALANCE, INSTRUMENT_PURCHASE }

/**
 * A "shape" of investment-related message (notification/SMS) text: fires when every one of
 * [requiredKeywords] is present (case-insensitively). Mirrors finance's
 * [com.example.petu.feature.finance.domain.parsing.MessageTemplate], but also declares
 * which [InvestmentMessageKind] it represents - unlike finance's single-shape
 * `ParsedTxn`, this parser produces three structurally different results, so the
 * template must say which one applies before extraction even starts.
 */
data class InvestmentMessageTemplate(
    val id: String,
    val kind: InvestmentMessageKind,
    val requiredKeywords: List<String>,
    /** Only meaningful when [kind] is [InvestmentMessageKind.LIABILITY_BALANCE]. */
    val liabilityTypeHint: LiabilityType? = null,
    /** Only meaningful when [kind] is [InvestmentMessageKind.INSTRUMENT_PURCHASE]. */
    val instrumentTypeHint: InstrumentType? = null,
)
