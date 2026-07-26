package com.example.petu.feature.finance.domain.ingestion

import com.example.petu.feature.finance.data.model.Category
import com.example.petu.feature.finance.data.model.CategoryRule
import com.example.petu.feature.finance.data.model.CategorySource
import com.example.petu.feature.finance.data.model.RawMessageRecord
import com.example.petu.feature.finance.data.model.RawMessageStatus
import com.example.petu.feature.finance.data.model.Txn
import com.example.petu.feature.finance.data.model.TxnSource
import com.example.petu.feature.finance.domain.ai.FinanceCategorizer
import com.example.petu.feature.finance.domain.parsing.MerchantNormalizer
import com.example.petu.feature.finance.domain.parsing.ParseConfidence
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

private data class Categorization(val category: Category, val source: CategorySource)

/**
 * Orchestrates one [RawMessage] through relevance filtering, dedupe, template parsing,
 * account resolution, and categorization (merchant-rule dictionary first, [FinanceCategorizer]
 * LLM fallback for an unseen merchant) - creating (or matching to an existing) [Txn], or
 * filing a [RawMessageRecord] for the review queue when parsing doesn't succeed. LLM
 * extraction of amount/merchant/etc. itself (the other half of `finance.md`'s LLM step)
 * is still out of scope - only categorization is wired to `:core:ai` so far.
 */
class IngestPipeline @Inject constructor(
    private val repository: FinanceRepository,
    private val categorizer: FinanceCategorizer,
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

        val merchantRaw = parsed.merchantRaw
        val merchantNormalized = merchantRaw?.let { MerchantNormalizer.normalize(it) }.orEmpty()
        // Nothing meaningful to categorize without a merchant - skip the LLM call rather
        // than ask it to categorize an empty string, and leave the txn as OTHER/needsReview
        // for the user to both name and categorize when they fill it in.
        val categorization = if (merchantRaw != null) {
            categorize(merchantRaw, merchantNormalized)
        } else {
            Categorization(Category.OTHER, CategorySource.RULE)
        }

        val txnId = repository.upsertTxn(
            Txn(
                accountId = accountId,
                amountMinor = parsed.amountMinor,
                direction = parsed.direction,
                merchant = merchantRaw.orEmpty(),
                merchantNormalized = merchantNormalized,
                category = categorization.category,
                categorySource = categorization.source,
                occurredAt = message.postedAt,
                source = TxnSource.NOTIFICATION,
                sourceApp = message.sourceLabel,
                needsReview = parsed.confidence != ParseConfidence.HIGH,
                rawMessageHash = hash,
            ),
        )
        repository.updateRawMessageResult(recordId, RawMessageStatus.AUTO_MATCHED, txnId)
        return IngestOutcome.Created(txnId)
    }

    /**
     * Exact dictionary match first, then a contains-fallback for messy suffixes/prefixes
     * real bank text rarely normalizes away cleanly, then - only for a genuinely unseen
     * merchant - one LLM call whose result is written back as a new rule, so it's a
     * one-time cost per merchant rather than per transaction.
     */
    private suspend fun categorize(merchantRaw: String, merchantNormalized: String): Categorization {
        repository.getCategoryRule(merchantNormalized)?.let { return Categorization(it.category, it.source) }
        repository.getAllCategoryRulesSnapshot()
            .firstOrNull { rule -> merchantNormalized.contains(rule.merchantNormalized) }
            ?.let { return Categorization(it.category, it.source) }

        val llmCategory = categorizer.categorize(merchantRaw)
        if (llmCategory != null) {
            repository.upsertCategoryRule(CategoryRule(merchantNormalized, llmCategory, CategorySource.LLM))
            return Categorization(llmCategory, CategorySource.LLM)
        }
        return Categorization(Category.OTHER, CategorySource.RULE)
    }
}
