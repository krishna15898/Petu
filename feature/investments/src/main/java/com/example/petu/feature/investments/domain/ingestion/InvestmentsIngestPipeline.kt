package com.example.petu.feature.investments.domain.ingestion

import com.example.petu.feature.investments.data.model.CapturedMessageRecord
import com.example.petu.feature.investments.data.model.CapturedMessageStatus
import com.example.petu.feature.investments.data.model.Instrument
import com.example.petu.feature.investments.data.model.InstrumentType
import com.example.petu.feature.investments.data.model.Liability
import com.example.petu.feature.investments.data.model.LiabilityType
import com.example.petu.feature.investments.data.model.OwnerType
import com.example.petu.feature.investments.data.model.ValuationSnapshot
import com.example.petu.feature.investments.data.model.ValueSource
import com.example.petu.feature.investments.data.model.label
import com.example.petu.feature.investments.domain.parsing.InstrumentNameNormalizer
import com.example.petu.feature.investments.domain.parsing.InvestmentsRelevanceFilter
import com.example.petu.feature.investments.domain.parsing.InvestmentsTemplateParser
import com.example.petu.feature.investments.domain.parsing.ParsedInvestmentMessage
import com.example.petu.feature.investments.domain.repository.InvestmentsRepository
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import javax.inject.Inject

/** Outcome of running one [RawMessage] through the pipeline - mainly for logging/tests. */
sealed interface IngestOutcome {
    data object NotRelevant : IngestOutcome
    data object Duplicate : IngestOutcome
    data object PendingMatch : IngestOutcome
    data class AppliedToInstrument(val instrumentId: Long) : IngestOutcome
    data class AppliedToLiability(val liabilityId: Long) : IngestOutcome
}

/**
 * Orchestrates one [RawMessage] through relevance filtering, dedupe, template
 * parsing, and the matching policy from `investments.md` §3:
 * - Bank balance / liability balance: overwrite a matched owner, or **auto-create**
 *   one when the account tail has never been seen (symmetric across assets and
 *   liabilities - decision 9 chose this over a more conservative liabilities-are-
 *   manual-only policy).
 * - Instrument purchase: bump a matched instrument's `totalInvestedMinor` (after a
 *   ±3-minute cross-source dedupe check against [CapturedMessageRecord] - a broker
 *   sending both a push notification and an SMS for the same trade is real, and
 *   unlike an overwrite, an additive bump isn't naturally idempotent). Never
 *   auto-creates - an unrecognized fund/ticker name is genuinely ambiguous in a way
 *   an account-tail digit match isn't, so it always lands in Pending Matches (PR6).
 */
class InvestmentsIngestPipeline @Inject constructor(
    private val repository: InvestmentsRepository,
) {
    private val dedupeWindow: Duration = Duration.ofMinutes(3)

    suspend fun process(message: RawMessage): IngestOutcome {
        if (!InvestmentsRelevanceFilter.isLikelyInvestmentRelated(message.body)) {
            return IngestOutcome.NotRelevant
        }

        val hash = MessageHasher.hash(message)
        val parsed = InvestmentsTemplateParser.parse(message)

        val recordId = repository.insertCapturedMessageIfNew(
            CapturedMessageRecord(
                sourceId = message.sourceId,
                sender = message.sender,
                body = message.body,
                postedAt = message.postedAt,
                contentHash = hash,
            ),
        ) ?: return IngestOutcome.Duplicate

        if (parsed == null) return IngestOutcome.PendingMatch

        return when (parsed) {
            is ParsedInvestmentMessage.BankBalanceUpdate -> applyBankBalance(recordId, parsed)
            is ParsedInvestmentMessage.LiabilityBalanceUpdate -> applyLiabilityBalance(recordId, parsed)
            is ParsedInvestmentMessage.InstrumentPurchase -> applyInstrumentPurchase(recordId, message, parsed)
        }
    }

    private suspend fun applyBankBalance(recordId: Long, parsed: ParsedInvestmentMessage.BankBalanceUpdate): IngestOutcome {
        val existing = repository.findInstrumentByAccountTail(parsed.accountTail)
        val instrumentId = if (existing != null) {
            if (parsed.balanceMinor != existing.currentValueMinor) {
                repository.upsertInstrument(
                    existing.copy(currentValueMinor = parsed.balanceMinor, lastUpdatedAt = Instant.now(), lastUpdateSource = ValueSource.PARSED),
                )
            }
            existing.id
        } else {
            repository.upsertInstrument(
                Instrument(
                    type = InstrumentType.BANK_BALANCE,
                    name = "Account •${parsed.accountTail}",
                    currentValueMinor = parsed.balanceMinor,
                    lastUpdatedAt = Instant.now(),
                    lastUpdateSource = ValueSource.PARSED,
                    accountTail = parsed.accountTail,
                ),
            )
        }
        repository.appendSnapshot(
            ValuationSnapshot(
                ownerType = OwnerType.INSTRUMENT,
                ownerId = instrumentId,
                date = LocalDate.now(),
                valueMinor = parsed.balanceMinor,
                source = ValueSource.PARSED,
            ),
        )
        repository.updateCapturedMessageResult(recordId, CapturedMessageStatus.APPLIED, OwnerType.INSTRUMENT, instrumentId, null)
        return IngestOutcome.AppliedToInstrument(instrumentId)
    }

    private suspend fun applyLiabilityBalance(recordId: Long, parsed: ParsedInvestmentMessage.LiabilityBalanceUpdate): IngestOutcome {
        val existing = repository.findLiabilityByAccountTail(parsed.accountTail)
        val liabilityId = if (existing != null) {
            if (parsed.outstandingBalanceMinor != existing.outstandingBalanceMinor) {
                repository.upsertLiability(
                    existing.copy(outstandingBalanceMinor = parsed.outstandingBalanceMinor, lastUpdatedAt = Instant.now(), lastUpdateSource = ValueSource.PARSED),
                )
            }
            existing.id
        } else {
            val type = parsed.liabilityTypeHint ?: LiabilityType.LOAN
            repository.upsertLiability(
                Liability(
                    type = type,
                    name = "${type.label} •${parsed.accountTail}",
                    outstandingBalanceMinor = parsed.outstandingBalanceMinor,
                    lastUpdatedAt = Instant.now(),
                    lastUpdateSource = ValueSource.PARSED,
                    accountTail = parsed.accountTail,
                ),
            )
        }
        repository.appendSnapshot(
            ValuationSnapshot(
                ownerType = OwnerType.LIABILITY,
                ownerId = liabilityId,
                date = LocalDate.now(),
                valueMinor = parsed.outstandingBalanceMinor,
                source = ValueSource.PARSED,
            ),
        )
        repository.updateCapturedMessageResult(recordId, CapturedMessageStatus.APPLIED, OwnerType.LIABILITY, liabilityId, null)
        return IngestOutcome.AppliedToLiability(liabilityId)
    }

    private suspend fun applyInstrumentPurchase(
        recordId: Long,
        message: RawMessage,
        parsed: ParsedInvestmentMessage.InstrumentPurchase,
    ): IngestOutcome {
        // A null identifier (MEDIUM confidence in the parser) can never match anything -
        // there's no key to match by - so it's not worth even querying the DB for.
        val match = parsed.identifierRaw?.let { raw ->
            val normalized = InstrumentNameNormalizer.normalize(raw)
            repository.getActiveInstrumentsByType(parsed.instrumentTypeHint)
                .firstOrNull { candidate -> candidate.identifier?.let(InstrumentNameNormalizer::normalize) == normalized }
        }

        if (match == null) {
            repository.updateCapturedMessageResult(recordId, CapturedMessageStatus.PENDING_MATCH, null, null, null)
            return IngestOutcome.PendingMatch
        }

        val windowStart = message.postedAt.minus(dedupeWindow)
        val windowEnd = message.postedAt.plus(dedupeWindow)
        val alreadyApplied = repository.findRecentAppliedMessage(OwnerType.INSTRUMENT, match.id, parsed.amountMinor, windowStart, windowEnd)
        if (alreadyApplied != null) {
            // A second message (push + SMS) describing the same real purchase - record this
            // one as applied too (for its own dedupe/audit trail) without double-bumping the total.
            repository.updateCapturedMessageResult(recordId, CapturedMessageStatus.APPLIED, OwnerType.INSTRUMENT, match.id, parsed.amountMinor)
            return IngestOutcome.AppliedToInstrument(match.id)
        }

        repository.upsertInstrument(
            match.copy(totalInvestedMinor = match.totalInvestedMinor + parsed.amountMinor, lastUpdatedAt = Instant.now(), lastUpdateSource = ValueSource.PARSED),
        )
        repository.updateCapturedMessageResult(recordId, CapturedMessageStatus.APPLIED, OwnerType.INSTRUMENT, match.id, parsed.amountMinor)
        return IngestOutcome.AppliedToInstrument(match.id)
    }
}
