package com.example.petu.feature.finance.domain.ai

import com.example.petu.feature.finance.data.model.Category
import com.example.petu.feature.finance.data.model.CategoryRule
import com.example.petu.feature.finance.data.model.CategorySource
import com.example.petu.feature.finance.data.model.RawMessageStatus
import com.example.petu.feature.finance.domain.repository.FinanceRepository
import javax.inject.Inject

class FinanceAiEnricher @Inject constructor(
    private val repository: FinanceRepository,
    private val categorizer: FinanceCategorizer,
    private val titleExtractor: FinanceTitleExtractor,
) {
    /**
     * Enriches a transaction that was already committed deterministically.
     * Returns false when the raw record is no longer pending or the transaction vanished.
     */
    suspend fun enrich(rawMessageId: Long): Boolean {
        val record = repository.getRawMessageById(rawMessageId) ?: return false
        if (record.status != RawMessageStatus.AI_PENDING) return false
        val txnId = record.resultingTxnId ?: return false
        val txn = repository.getTxnById(txnId) ?: return false

        val title = titleExtractor.extractTitle(
            messageBody = record.body,
            merchantHint = txn.merchant.takeIf(String::isNotBlank),
        )

        var category = txn.category
        var categorySource = txn.categorySource
        if (
            category == Category.OTHER &&
            categorySource == CategorySource.RULE &&
            txn.merchantNormalized.isNotBlank()
        ) {
            val inferred = categorizer.categorize(
                merchantRaw = txn.merchant.ifBlank { txn.merchantNormalized },
                messageBody = record.body,
            )
            if (inferred != null) {
                category = inferred
                categorySource = CategorySource.LLM
                repository.upsertCategoryRule(
                    CategoryRule(txn.merchantNormalized, inferred, CategorySource.LLM),
                )
            }
        }

        repository.upsertTxn(
            txn.copy(
                merchant = title?.takeIf(String::isNotBlank) ?: txn.merchant,
                category = category,
                categorySource = categorySource,
            ),
        )
        repository.updateRawMessageResult(
            rawMessageId,
            RawMessageStatus.AUTO_MATCHED,
            txnId,
        )
        return true
    }
}
