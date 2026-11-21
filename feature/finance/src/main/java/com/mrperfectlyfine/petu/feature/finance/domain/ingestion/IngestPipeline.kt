package com.mrperfectlyfine.petu.feature.finance.domain.ingestion

import com.mrperfectlyfine.petu.feature.finance.data.model.Account
import com.mrperfectlyfine.petu.feature.finance.data.model.AccountType
import com.mrperfectlyfine.petu.feature.finance.data.model.AnalysisRule
import com.mrperfectlyfine.petu.feature.finance.data.model.Category
import com.mrperfectlyfine.petu.feature.finance.data.model.CategoryRule
import com.mrperfectlyfine.petu.feature.finance.data.model.CategorySource
import com.mrperfectlyfine.petu.feature.finance.data.model.Direction
import com.mrperfectlyfine.petu.feature.finance.data.model.RawMessageRecord
import com.mrperfectlyfine.petu.feature.finance.data.model.RawMessageStatus
import com.mrperfectlyfine.petu.feature.finance.data.model.Txn
import com.mrperfectlyfine.petu.feature.finance.data.model.TxnSource
import com.mrperfectlyfine.petu.feature.finance.domain.ai.FinanceCategorizer
import com.mrperfectlyfine.petu.core.ai.task.LocalAiExecutionPolicy
import com.mrperfectlyfine.petu.feature.finance.domain.ai.FinanceTasks
import com.mrperfectlyfine.petu.feature.finance.domain.ai.FinanceTitleExtractor
import com.mrperfectlyfine.petu.feature.finance.domain.async.FinanceLocalAiScheduler
import com.mrperfectlyfine.petu.feature.finance.domain.currency.CurrencyConverter
import com.mrperfectlyfine.petu.feature.finance.domain.parsing.MerchantNormalizer
import com.mrperfectlyfine.petu.feature.finance.domain.parsing.ParseConfidence
import com.mrperfectlyfine.petu.feature.finance.domain.parsing.ParsedTxn
import com.mrperfectlyfine.petu.feature.finance.domain.parsing.RelevanceFilter
import com.mrperfectlyfine.petu.feature.finance.domain.parsing.TemplateParser
import com.mrperfectlyfine.petu.feature.finance.domain.repository.FinanceRepository
import com.mrperfectlyfine.petu.feature.finance.domain.rules.AnalysisRuleRepository
import com.mrperfectlyfine.petu.feature.finance.domain.rules.AnalysisRules
import com.mrperfectlyfine.petu.core.backup.BackupStateException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton

sealed interface IngestOutcome {
    data object NotRelevant : IngestOutcome
    data object Duplicate : IngestOutcome
    data class Created(val txnId: Long) : IngestOutcome
    data class MatchedExisting(val existingTxnId: Long) : IngestOutcome
}

private data class Categorization(val category: Category, val source: CategorySource)

/**
 * One message at a time is claimed and processed. Serializing claims prevents two
 * concurrent notification callbacks for the same content from both treating a
 * PROCESSING row as abandoned. A caught failure is explicitly marked retryable for user-initiated Track, so
 * the next delivery of the same content resumes instead of being permanently
 * suppressed by the dedupe record.
 */
@Singleton
class IngestPipeline @Inject constructor(
    private val repository: FinanceRepository,
    private val categorizer: FinanceCategorizer,
    private val titleExtractor: FinanceTitleExtractor,
    private val localAiPolicy: LocalAiExecutionPolicy,
    private val localAiScheduler: FinanceLocalAiScheduler,
    private val currencyConverter: CurrencyConverter,
    private val analysisRules: AnalysisRuleRepository,
) {
    private val dedupeWindow: Duration = Duration.ofMinutes(3)
    private val processingMutex = Mutex()

    suspend fun process(message: RawMessage, automaticTracking: Boolean = true, forceTracking: Boolean = false): IngestOutcome = processingMutex.withLock {
        val hash = MessageHasher.hash(message)
        val relevant = forceTracking || RelevanceFilter.isLikelyTransactional(message.body)
        val insertedId = repository.insertRawMessageIfNew(
            RawMessageRecord(
                sourceId = message.sourceId,
                sender = message.sender,
                sourceLabel = message.sourceLabel,
                body = message.body,
                postedAt = message.postedAt,
                contentHash = hash,
                status = when {
                    !automaticTracking && !forceTracking -> RawMessageStatus.IGNORED_APP_NOT_TRACKED
                    relevant -> RawMessageStatus.PROCESSING
                    else -> RawMessageStatus.IGNORED_NOT_TRANSACTION
                },
            ),
        )

        // Keep every other app's notification in local history, even when that app
        // is not selected or the relevance heuristic rejects it. Explicit tracking
        // from captured history remains available without replaying old messages.
        if ((!automaticTracking && !forceTracking) || !relevant) {
            return@withLock if (insertedId != null) IngestOutcome.NotRelevant else IngestOutcome.Duplicate
        }

        val recordId = insertedId ?: run {
            val existing = repository.getRawMessageByHash(hash) ?: return@withLock IngestOutcome.Duplicate
            if (existing.resultingTxnId != null ||
                existing.status != RawMessageStatus.PROCESSING
            ) {
                return@withLock IngestOutcome.Duplicate
            }
            repository.updateRawMessageResult(existing.id, RawMessageStatus.PROCESSING, null)
            existing.id
        }

        processClaimed(
            recordId = recordId,
            hash = hash,
            message = message,
        )
    }

    /**
     * Explicit user override from the captured-notifications screen. This bypasses
     * the relevance heuristic but still runs the normal parser, cross-source dedupe,
     * local-AI scheduling and transaction creation path.
     */
    suspend fun trackCaptured(recordId: Long): IngestOutcome = processingMutex.withLock {
        val record = repository.getRawMessageById(recordId) ?: return@withLock IngestOutcome.Duplicate
        record.resultingTxnId?.let { linkedId ->
            if (repository.getTxnById(linkedId) != null) return@withLock IngestOutcome.MatchedExisting(linkedId)
            // A deleted capture retains its old link to suppress automatic replays.
            // Only this explicit action may replace it with a fresh transaction.
        }

        val message = RawMessage(
            sourceId = record.sourceId,
            sender = record.sender,
            sourceLabel = record.sourceLabel ?: record.sender,
            body = record.body,
            postedAt = record.postedAt,
        )
        repository.updateRawMessageResult(record.id, RawMessageStatus.PROCESSING, null)
        processClaimed(
            recordId = record.id,
            hash = record.contentHash,
            message = message,
        )
    }

    private suspend fun processClaimed(
        recordId: Long,
        hash: String,
        message: RawMessage,
    ): IngestOutcome {
        return try {
            val baseline = TemplateParser.parse(message)
            val savedRules = analysisRules.snapshot().filter { it.enabled }
            val accounts = if (savedRules.any { it.accountId != null || AnalysisRules.accountName(it) != null })
                repository.getAllAccountsSnapshot() else emptyList()
            val rules = AnalysisRules.findMatches(savedRules.map { AnalysisRules.resolveNamedAccount(it, accounts) }, message, baseline)
            val mappedId = AnalysisRules.effective(rules).firstNotNullOfOrNull { it.accountId }
            val ruleAccountId = mappedId?.takeIf { id -> accounts.any { it.id == id && !it.isArchived } }
            val parsed = AnalysisRules.effective(rules).fold(baseline) { result, rule ->
                AnalysisRules.applyParsing(rule, message, result) ?: result
            }
            val modelId = localAiPolicy.readyModelId(if (rules.isNotEmpty()) FinanceTasks.analyzeRule else FinanceTasks.extractTitle)
            if (parsed == null) ingestUnparsed(recordId, hash, message, modelId, rules, ruleAccountId)
            else ingestParsed(recordId, hash, message, parsed, modelId, rules, ruleAccountId)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (stateChanged: BackupStateException) {
            throw stateChanged
        } catch (e: Exception) {
            repository.updateRawMessageResult(recordId, RawMessageStatus.FAILED_RETRYABLE, null)
            throw e
        }
    }

    private suspend fun ingestUnparsed(
        recordId: Long,
        hash: String,
        message: RawMessage,
        modelId: String?,
        rules: List<AnalysisRule>,
        ruleAccountId: Long?,
    ): IngestOutcome {
        val jobId = modelId?.let { localAiScheduler.newJobId() }
        val title = if (modelId != null) "Analyzing transaction" else titleExtractor.extractTitle(message.body, null).orEmpty()
        val fixed = AnalysisRules.fixedResult(rules, message.body, null)
        val category = fixed.category?.let(AnalysisRules::category)
        val txnId = repository.upsertTxn(
            Txn(
                amountMinor = 0,
                direction = fixed.direction?.let { value -> Direction.entries.firstOrNull { it.name.equals(value, true) } } ?: Direction.DEBIT,
                merchant = fixed.title ?: title,
                category = category?.first ?: Category.OTHER,
                customCategory = category?.second,
                accountId = ruleAccountId,
                categorySource = if (category != null) CategorySource.USER else CategorySource.RULE,
                occurredAt = message.postedAt,
                originalOccurredAtEpochMs = message.postedAt.toEpochMilli(),
                currency = "INR",
                source = TxnSource.NOTIFICATION,
                sourceApp = message.sourceLabel,
                needsReview = true,
                rawMessageHash = hash,
                sourceMessageBody = message.body,
                sourceId = message.sourceId,
                sourceSender = message.sender,
                analysisRuleJson = AnalysisRules.encodeAll(rules),
                aiAnalysisStatus = modelId?.let { FinanceLocalAiScheduler.STATUS_PENDING },
                aiModelId = modelId,
                aiJobId = jobId,
            ),
        )
        repository.updateRawMessageResult(recordId, RawMessageStatus.AUTO_MATCHED, txnId)
        if (jobId != null) localAiScheduler.enqueue(txnId, jobId)
        return IngestOutcome.Created(txnId)
    }

    private suspend fun ingestParsed(
        recordId: Long,
        hash: String,
        message: RawMessage,
        parsed: ParsedTxn,
        modelId: String?,
        rules: List<AnalysisRule>,
        ruleAccountId: Long?,
    ): IngestOutcome {
        val jobId = modelId?.let { localAiScheduler.newJobId() }
        val sourceCurrency = parsed.currency.takeIf { it != "INR" }
        val conversionDate = parsed.statedDate
            ?: message.postedAt.atZone(ZoneId.systemDefault()).toLocalDate()
        val convertedAmountMinor = if (sourceCurrency != null) {
            currencyConverter.toInr(parsed.amountMinor, sourceCurrency, conversionDate)
        } else {
            parsed.amountMinor
        }
        val amountMinor = convertedAmountMinor ?: 0L
        val accountId = ruleAccountId ?: resolveAccount(parsed)
        val merchantRaw = parsed.merchantRaw
        val merchantNormalized = merchantRaw?.let { MerchantNormalizer.normalize(it) }.orEmpty()

        // A failed rate lookup has no comparable INR amount; zero is only a review placeholder.
        val existing = if (convertedAmountMinor != null) repository.findNearbyTxn(
            direction = parsed.direction,
            amountMinor = amountMinor,
            accountId = accountId,
            merchantNormalized = merchantNormalized,
            start = message.postedAt.minus(dedupeWindow),
            end = message.postedAt.plus(dedupeWindow),
        ) else null
        if (existing != null) {
            repository.updateRawMessageResult(recordId, RawMessageStatus.AUTO_MATCHED, existing.id)
            return IngestOutcome.MatchedExisting(existing.id)
        }

        val categorization = if (modelId != null) {
            inferPurposeCategory(message.body)
                ?: cachedCategory(merchantNormalized)
                ?: Categorization(Category.OTHER, CategorySource.RULE)
        } else {
            inferPurposeCategory(message.body)
                ?: if (merchantRaw != null) categorize(merchantRaw, merchantNormalized, message.body)
                else Categorization(Category.OTHER, CategorySource.RULE)
        }

        val title = if (modelId != null) {
            merchantRaw?.takeIf { it.isNotBlank() } ?: "Analyzing transaction"
        } else {
            titleExtractor.extractTitle(message.body, merchantRaw) ?: merchantRaw.orEmpty()
        }
        val fixed = AnalysisRules.fixedResult(rules, message.body, merchantRaw)
        val rememberedCategory = fixed.category?.let(AnalysisRules::category)
        val txnId = repository.upsertTxn(
            Txn(
                accountId = accountId,
                amountMinor = amountMinor,
                direction = parsed.direction,
                merchant = fixed.title ?: title,
                merchantNormalized = merchantNormalized,
                category = rememberedCategory?.first ?: categorization.category,
                customCategory = rememberedCategory?.second,
                categorySource = if (rememberedCategory != null) CategorySource.USER else categorization.source,
                occurredAt = resolveOccurredAt(message, parsed),
                originalOccurredAtEpochMs = message.postedAt.toEpochMilli(),
                currency = "INR",
                sourceCurrency = sourceCurrency,
                sourceAmountMinor = sourceCurrency?.let { parsed.amountMinor },
                source = TxnSource.NOTIFICATION,
                sourceApp = message.sourceLabel,
                needsReview = parsed.confidence != ParseConfidence.HIGH ||
                    (sourceCurrency != null && convertedAmountMinor == null),
                rawMessageHash = hash,
                sourceMessageBody = message.body,
                sourceId = message.sourceId,
                sourceSender = message.sender,
                analysisRuleJson = AnalysisRules.encodeAll(rules),
                aiAnalysisStatus = modelId?.let { FinanceLocalAiScheduler.STATUS_PENDING },
                aiModelId = modelId,
                aiJobId = jobId,
            ),
        )
        repository.updateRawMessageResult(recordId, RawMessageStatus.AUTO_MATCHED, txnId)
        if (jobId != null) localAiScheduler.enqueue(txnId, jobId)
        return IngestOutcome.Created(txnId)
    }

    private fun resolveOccurredAt(message: RawMessage, parsed: ParsedTxn): Instant {
        val statedDate = parsed.statedDate ?: return message.postedAt
        val zone = ZoneId.systemDefault()
        val postedAtZoned = message.postedAt.atZone(zone)
        return statedDate.atTime(postedAtZoned.toLocalTime()).atZone(zone).toInstant()
    }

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
        } else null
    }

    private suspend fun cachedCategory(merchantNormalized: String): Categorization? {
        if (merchantNormalized.isBlank()) return null
        repository.getCategoryRule(merchantNormalized)?.let { return Categorization(it.category, it.source) }
        return repository.getAllCategoryRulesSnapshot()
            .firstOrNull { rule -> merchantNormalized.contains(rule.merchantNormalized) }
            ?.let { Categorization(it.category, it.source) }
    }

    private suspend fun categorize(
        merchantRaw: String,
        merchantNormalized: String,
        messageBody: String,
    ): Categorization {
        cachedCategory(merchantNormalized)?.let { return it }

        val llmCategory = categorizer.categorize(merchantRaw, messageBody)
        if (llmCategory != null) {
            repository.upsertCategoryRule(CategoryRule(merchantNormalized, llmCategory, CategorySource.LLM))
            return Categorization(llmCategory, CategorySource.LLM)
        }
        return Categorization(Category.OTHER, CategorySource.RULE)
    }
}
