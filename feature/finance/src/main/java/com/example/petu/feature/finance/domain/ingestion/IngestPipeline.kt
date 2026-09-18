package com.example.petu.feature.finance.domain.ingestion

import com.example.petu.feature.finance.data.model.Account
import com.example.petu.feature.finance.data.model.AccountType
import com.example.petu.feature.finance.data.model.Category
import com.example.petu.feature.finance.data.model.CategoryRule
import com.example.petu.feature.finance.data.model.CategorySource
import com.example.petu.feature.finance.data.model.Direction
import com.example.petu.feature.finance.data.model.RawMessageRecord
import com.example.petu.feature.finance.data.model.RawMessageStatus
import com.example.petu.feature.finance.data.model.Txn
import com.example.petu.feature.finance.data.model.TxnSource
import com.example.petu.feature.finance.domain.ai.FinanceCategorizer
import com.example.petu.feature.finance.domain.ai.FinanceTitleExtractor
import com.example.petu.feature.finance.domain.parsing.MerchantNormalizer
import com.example.petu.feature.finance.domain.parsing.ParseConfidence
import com.example.petu.feature.finance.domain.parsing.ParsedTxn
import com.example.petu.feature.finance.domain.parsing.RelevanceFilter
import com.example.petu.feature.finance.domain.parsing.TemplateParser
import com.example.petu.feature.finance.domain.repository.FinanceRepository
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import javax.inject.Inject

/** Outcome of running one [RawMessage] through the pipeline - mainly for logging/tests. */
sealed interface IngestOutcome {
    data object NotRelevant : IngestOutcome
    data object Duplicate : IngestOutcome
    data class Created(val txnId: Long) : IngestOutcome
    data class MatchedExisting(val existingTxnId: Long) : IngestOutcome
}

private data class Categorization(val category: Category, val source: CategorySource)

/**
 * Orchestrates one [RawMessage] through relevance filtering, dedupe, template parsing,
 * account resolution (matching an existing account by tail, or auto-creating one - see
 * [resolveAccount]), title extraction ([FinanceTitleExtractor]), and categorization
 * (merchant-rule dictionary first, [FinanceCategorizer] LLM fallback for an unseen
 * merchant) - creating (or matching to an existing) [Txn]. There's no separate review
 * queue: a message that doesn't parse at all still becomes a `needsReview` [Txn] (see
 * [ingestUnparsed]) rather than a dead-end [RawMessageRecord] with nowhere to act on
 * it - the transaction editor *is* the review surface, for both this case and a
 * partially-parsed one. Amount/direction/account-tail stay deterministic regex
 * (`TemplateParser`) - only the title and category go through `:core:ai`.
 */
class IngestPipeline @Inject constructor(
    private val repository: FinanceRepository,
    private val categorizer: FinanceCategorizer,
    private val titleExtractor: FinanceTitleExtractor,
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
                status = RawMessageStatus.AUTO_MATCHED,
            ),
        ) ?: return IngestOutcome.Duplicate

        if (parsed == null) return ingestUnparsed(recordId, hash, message)

        return ingestParsed(recordId, hash, message, parsed)
    }

    /**
     * Nothing could be confidently extracted at all - not even an amount. Still creates
     * a `needsReview` transaction (amount 0, direction defaulted to DEBIT) rather than
     * leaving the message as an invisible dead-end record, with the raw text attached
     * ([Txn.sourceMessageBody]) so the user has something to read off while fixing it up.
     * Deliberately skipped from [ingestParsed]'s cross-source dedupe/nearby-match check -
     * every message that lands here shares the exact same placeholder (amount 0, DEBIT,
     * no account) signature, so matching on those fields would incorrectly collapse two
     * genuinely different unparseable messages arriving close together into one.
     */
    private suspend fun ingestUnparsed(recordId: Long, hash: String, message: RawMessage): IngestOutcome {
        val title = titleExtractor.extractTitle(message.body, null).orEmpty()
        val txnId = repository.upsertTxn(
            Txn(
                amountMinor = 0,
                direction = Direction.DEBIT,
                merchant = title,
                category = Category.OTHER,
                occurredAt = message.postedAt,
                source = TxnSource.NOTIFICATION,
                sourceApp = message.sourceLabel,
                needsReview = true,
                rawMessageHash = hash,
                sourceMessageBody = message.body,
            ),
        )
        repository.updateRawMessageResult(recordId, RawMessageStatus.AUTO_MATCHED, txnId)
        return IngestOutcome.Created(txnId)
    }

    private suspend fun ingestParsed(
        recordId: Long,
        hash: String,
        message: RawMessage,
        parsed: ParsedTxn,
    ): IngestOutcome {
        val accountId = resolveAccount(parsed)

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
        val categorization = inferPurposeCategory(message.body)
            ?: if (merchantRaw != null) {
                categorize(merchantRaw, merchantNormalized, message.body)
            } else {
                Categorization(Category.OTHER, CategorySource.RULE)
            }

        // The regex merchant (if any) is still the categorization key above - it's a
        // stable literal token real merchants normalize consistently, unlike a title
        // whose phrasing can vary transaction to transaction. The title itself is a
        // separate, always-attempted AI call over the full message so it can name a
        // salary/refund/self-transfer sensibly even when there's no regex merchant at
        // all - falling back to the (possibly empty or wrong) regex guess on failure.
        val title = titleExtractor.extractTitle(message.body, merchantRaw) ?: merchantRaw.orEmpty()

        val txnId = repository.upsertTxn(
            Txn(
                accountId = accountId,
                amountMinor = parsed.amountMinor,
                direction = parsed.direction,
                merchant = title,
                merchantNormalized = merchantNormalized,
                category = categorization.category,
                categorySource = categorization.source,
                occurredAt = resolveOccurredAt(message, parsed),
                source = TxnSource.NOTIFICATION,
                sourceApp = message.sourceLabel,
                needsReview = parsed.confidence != ParseConfidence.HIGH,
                rawMessageHash = hash,
                sourceMessageBody = message.body,
            ),
        )
        repository.updateRawMessageResult(recordId, RawMessageStatus.AUTO_MATCHED, txnId)
        return IngestOutcome.Created(txnId)
    }

    /**
     * [ParsedTxn.statedDate], when the message wrote one out explicitly (e.g. "on
     * 14-07-2025"), combined with the notification's own time-of-day - most bank/UPI
     * messages state a date but not a time, so the notification's arrival time is the
     * best available stand-in for "what time that day". Falls back to the notification's
     * own timestamp untouched when no date was found in the text, which is correct for
     * the overwhelming majority of real (same-day) notifications - this mostly matters
     * for a backdated/delayed message. The dedupe window below intentionally keeps using
     * [RawMessage.postedAt] regardless - that's about two notifications arriving close
     * together in real wall-clock time, not about what date either one claims.
     */
    private fun resolveOccurredAt(message: RawMessage, parsed: ParsedTxn): Instant {
        val statedDate = parsed.statedDate ?: return message.postedAt
        val zone = ZoneId.systemDefault()
        val postedAtZoned = message.postedAt.atZone(zone)
        return statedDate.atTime(postedAtZoned.toLocalTime()).atZone(zone).toInstant()
    }

    /**
     * Matches [ParsedTxn.accountTail] to an existing [Account], auto-creating one when
     * no account with that tail exists yet - manual account management is gone (see
     * `FinanceHomeScreen`), so this is now the only way an account comes into being.
     * Opportunistically writes [ParsedTxn.balanceMinor] (when the message included one)
     * onto the account, since that's otherwise the only source of a non-zero balance
     * now that there's no manual balance field either.
     */
    private suspend fun resolveAccount(parsed: ParsedTxn): Long? {
        val tail = parsed.accountTail ?: return null
        val existing = repository.findAccountByTail(tail)
        if (existing != null) {
            if (parsed.balanceMinor != null && parsed.balanceMinor != existing.balanceMinor) {
                repository.upsertAccount(existing.copy(balanceMinor = parsed.balanceMinor, balanceSetAt = Instant.now()))
            }
            return existing.id
        }
        return repository.upsertAccount(
            Account(
                name = "Account •$tail",
                type = AccountType.BANK,
                balanceMinor = parsed.balanceMinor ?: 0,
                // Only "confirmed" if this message actually stated a balance - an account
                // auto-created without one starts unset (see Account.balanceSetAt), not
                // fabricated-zero.
                balanceSetAt = parsed.balanceMinor?.let { Instant.now() },
                accountTail = tail,
            ),
        )
    }

    private fun inferPurposeCategory(messageBody: String): Categorization? {
        val upper = messageBody.uppercase()
        val utilitySignals = listOf(
            "ELECTRICITY", "ELECTRIC BILL", "POWER BILL", "WATER BILL", "GAS BILL",
            "BROADBAND", "WI-FI", "WIFI", "POSTPAID", "MOBILE BILL", "PHONE BILL",
            "LANDLINE", "DTH", "AIRTEL BLACK", "JIOFIBER", "JIO FIBER",
        )
        return if (utilitySignals.any { upper.contains(it) }) {
            Categorization(Category.UTILITIES, CategorySource.RULE)
        } else {
            null
        }
    }

    /**
     * Exact dictionary match first, then a contains-fallback for messy suffixes/prefixes
     * real bank text rarely normalizes away cleanly, then - only for a genuinely unseen
     * merchant - one LLM call (given the full message too, since the regex merchant
     * alone is sometimes just an uninformative wallet/account descriptor) whose result
     * is written back as a new rule, so it's a one-time cost per merchant rather than
     * per transaction.
     */
    private suspend fun categorize(merchantRaw: String, merchantNormalized: String, messageBody: String): Categorization {
        repository.getCategoryRule(merchantNormalized)?.let { return Categorization(it.category, it.source) }
        repository.getAllCategoryRulesSnapshot()
            .firstOrNull { rule -> merchantNormalized.contains(rule.merchantNormalized) }
            ?.let { return Categorization(it.category, it.source) }

        val llmCategory = categorizer.categorize(merchantRaw, messageBody)
        if (llmCategory != null) {
            repository.upsertCategoryRule(CategoryRule(merchantNormalized, llmCategory, CategorySource.LLM))
            return Categorization(llmCategory, CategorySource.LLM)
        }
        return Categorization(Category.OTHER, CategorySource.RULE)
    }
}
