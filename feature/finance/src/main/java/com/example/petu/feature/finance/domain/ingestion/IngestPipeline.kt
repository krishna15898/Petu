package com.example.petu.feature.finance.domain.ingestion

import com.example.petu.feature.finance.data.model.Category
import com.example.petu.feature.finance.data.model.CategorySource
import com.example.petu.feature.finance.data.model.RawMessageRecord
import com.example.petu.feature.finance.data.model.RawMessageStatus
import com.example.petu.feature.finance.data.model.Txn
import com.example.petu.feature.finance.data.model.TxnSource
import com.example.petu.feature.finance.domain.parsing.MerchantNormalizer
import com.example.petu.feature.finance.domain.parsing.ParsedTxn
import com.example.petu.feature.finance.domain.parsing.RelevanceFilter
import com.example.petu.feature.finance.domain.parsing.TemplateParser
import com.example.petu.feature.finance.domain.repository.FinanceRepository
import java.time.Duration
import javax.inject.Inject

/** Outcome of running one [RawMessage] through the pipeline - mainly for logging/tests. */
sealed interface IngestOutcome {
    data object NotRelevant : IngestOutcome
    data object Duplicate : IngestOutcome
    data object PendingReview : IngestOutcome
    data class Created(val txnId: Long) : IngestOutcome
    data class MatchedExisting(val existingTxnId: Long) : IngestOutcome
}

/**
 * Orchestrates one [RawMessage] through relevance filtering, dedupe, template parsing,
 * account resolution, and rule-based categorization - creating (or matching to an
 * existing) [Txn], or filing a [RawMessageRecord] for the review queue when parsing
 * doesn't succeed. Deliberately has zero dependency on `:core:ai` - see the
 * SMS-ingestion plan's "found issue" note on why LLM-assisted extraction/
 * categorization is out of scope for this baseline.
 */
class IngestPipeline @Inject constructor(
    private val repository: FinanceRepository,
) {
    private val dedupeWindow: Duration = Duration.ofMinutes(3)

    suspend fun process(message: RawMessage): IngestOutcome {
        if (!RelevanceFilter.isLikelyTransactional(message.body)) {
            return IngestOutcome.NotRelevant
        }

        val hash = MessageHasher.hash(message)
        val parsed = TemplateParser.parse(message)

        val recordId = repository.insertRawMessageIfNew(
            RawMessageRecord(
                sourceId = message.sourceId,
                sender = message.sender,
                body = message.body,
                postedAt = message.postedAt,
                contentHash = hash,
                status = if (parsed != null) RawMessageStatus.AUTO_MATCHED else RawMessageStatus.PENDING_REVIEW,
            ),
        ) ?: return IngestOutcome.Duplicate

        if (parsed == null) return IngestOutcome.PendingReview

        return ingestParsed(recordId, hash, message, parsed)
    }

    private suspend fun ingestParsed(
        recordId: Long,
        hash: String,
        message: RawMessage,
        parsed: ParsedTxn,
    ): IngestOutcome {
        val accountId = parsed.accountTail?.let { repository.findAccountByTail(it)?.id }

        val windowStart = message.postedAt.minus(dedupeWindow)
        val windowEnd = message.postedAt.plus(dedupeWindow)
        val existing = repository.findNearbyTxn(
            direction = parsed.direction,
            amountMinor = parsed.amountMinor,
            accountId = accountId,
            start = windowStart,
            end = windowEnd,
        )
        if (existing != null) {
            repository.updateRawMessageResult(recordId, RawMessageStatus.AUTO_MATCHED, existing.id)
            return IngestOutcome.MatchedExisting(existing.id)
        }

        val merchantNormalized = MerchantNormalizer.normalize(parsed.merchantRaw)
        val category = categorize(merchantNormalized)
        val source = if (message.sourceId == TransactionSourceIds.SMS_INBOX) TxnSource.SMS else TxnSource.NOTIFICATION

        val txnId = repository.upsertTxn(
            Txn(
                accountId = accountId,
                amountMinor = parsed.amountMinor,
                direction = parsed.direction,
                merchant = parsed.merchantRaw,
                merchantNormalized = merchantNormalized,
                category = category,
                categorySource = CategorySource.RULE,
                occurredAt = message.postedAt,
                source = source,
                rawMessageHash = hash,
            ),
        )
        repository.updateRawMessageResult(recordId, RawMessageStatus.AUTO_MATCHED, txnId)
        return IngestOutcome.Created(txnId)
    }

    /** Exact dictionary match first, then a contains-fallback for messy suffixes/prefixes real bank text rarely normalizes away cleanly. */
    private suspend fun categorize(merchantNormalized: String): Category {
        repository.getCategoryRule(merchantNormalized)?.let { return it.category }
        val fallback = repository.getAllCategoryRulesSnapshot()
            .firstOrNull { rule -> merchantNormalized.contains(rule.merchantNormalized) }
        return fallback?.category ?: Category.OTHER
    }
}
