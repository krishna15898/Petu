package com.example.petu.feature.investments.domain.parsing

import com.example.petu.feature.investments.data.model.InstrumentType
import com.example.petu.feature.investments.data.model.LiabilityType

enum class ParseConfidence { HIGH, MEDIUM }

/**
 * Structured fields extracted from a
 * [com.example.petu.feature.investments.domain.ingestion.RawMessage] body by
 * [InvestmentsTemplateParser] - sealed rather than one flat shape (unlike finance's
 * `ParsedTxn`) because investments messages produce three structurally different
 * kinds of result, not variations on one.
 */
sealed interface ParsedInvestmentMessage {
    val confidence: ParseConfidence

    /** A bank account's stated available balance - the asset side, matched/auto-created by [accountTail]. */
    data class BankBalanceUpdate(
        val accountTail: String,
        val balanceMinor: Long,
        override val confidence: ParseConfidence,
    ) : ParsedInvestmentMessage

    /** A loan/credit-card statement's stated outstanding balance - matched/auto-created by [accountTail]. */
    data class LiabilityBalanceUpdate(
        val accountTail: String,
        val outstandingBalanceMinor: Long,
        val liabilityTypeHint: LiabilityType?,
        override val confidence: ParseConfidence,
    ) : ParsedInvestmentMessage

    /**
     * A mutual fund/stock purchase confirmation. [identifierRaw] is null when it
     * couldn't be confidently determined - unlike the balance-update kinds (where a
     * missing account-tail anchor means there's nothing to build a result from at
     * all, so parsing fails outright), a purchase confirmation without an identifier
     * still parses (there's a real amount), it just can't be auto-matched to a
     * specific instrument - [ParseConfidence.MEDIUM] routes it to a pending-matches
     * list for the user to pick which instrument it belongs to, rather than
     * guessing or dropping it.
     */
    data class InstrumentPurchase(
        val instrumentTypeHint: InstrumentType,
        val identifierRaw: String?,
        val amountMinor: Long,
        val unitsMicro: Long?,
        override val confidence: ParseConfidence,
    ) : ParsedInvestmentMessage
}
