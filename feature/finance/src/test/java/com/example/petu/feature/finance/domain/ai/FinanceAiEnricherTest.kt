package com.example.petu.feature.finance.domain.ai

import com.example.petu.feature.finance.data.model.Category
import com.example.petu.feature.finance.data.model.CategorySource
import com.example.petu.feature.finance.data.model.Direction
import com.example.petu.feature.finance.data.model.RawMessageRecord
import com.example.petu.feature.finance.data.model.RawMessageStatus
import com.example.petu.feature.finance.data.model.Txn
import com.example.petu.feature.finance.data.model.TxnSource
import com.example.petu.feature.finance.domain.ingestion.FakeFinanceRepository
import java.time.Instant
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FinanceAiEnricherTest {

    @Test
    fun `enrichment receives full message and updates title category and cached rule`() = runBlocking {
        val repo = pendingRepo()
        val categorizer = RecordingCategorizer(Category.CABS_TRANSPORT)
        val titleExtractor = RecordingTitleExtractor("IRCTC Train Booking")
        val enricher = FinanceAiEnricher(repo, categorizer, titleExtractor)

        assertTrue(enricher.enrich(10L))

        val body = repo.rawMessages.single().body
        assertEquals(body, categorizer.messageBody)
        assertEquals(body, titleExtractor.messageBody)
        val txn = repo.txns.single()
        assertEquals("IRCTC Train Booking", txn.merchant)
        assertEquals(Category.CABS_TRANSPORT, txn.category)
        assertEquals(CategorySource.LLM, txn.categorySource)
        assertEquals(RawMessageStatus.AUTO_MATCHED, repo.rawMessages.single().status)
        assertEquals(Category.CABS_TRANSPORT, repo.categoryRules.single().category)
    }

    @Test
    fun `enrichment keeps deterministic fallback when local AI returns no result`() = runBlocking {
        val repo = pendingRepo()
        val enricher = FinanceAiEnricher(
            repo,
            RecordingCategorizer(null),
            RecordingTitleExtractor(null),
        )

        assertTrue(enricher.enrich(10L))

        val txn = repo.txns.single()
        assertEquals("your paytm wallet", txn.merchant)
        assertEquals(Category.OTHER, txn.category)
        assertEquals(CategorySource.RULE, txn.categorySource)
        assertEquals(RawMessageStatus.AUTO_MATCHED, repo.rawMessages.single().status)
    }

    @Test
    fun `already completed record is ignored without invoking AI`() = runBlocking {
        val repo = pendingRepo()
        repo.rawMessages[0] = repo.rawMessages[0].copy(status = RawMessageStatus.AUTO_MATCHED)
        val categorizer = RecordingCategorizer(Category.SHOPPING)
        val titleExtractor = RecordingTitleExtractor("Changed")
        val enricher = FinanceAiEnricher(repo, categorizer, titleExtractor)

        assertTrue(!enricher.enrich(10L))
        assertEquals(0, categorizer.calls)
        assertEquals(0, titleExtractor.calls)
    }

    private fun pendingRepo(): FakeFinanceRepository {
        val repo = FakeFinanceRepository()
        val body = "Rs. 56 debited from your paytm wallet on 14-07-2025 for irctc train booking"
        repo.txns += Txn(
            id = 7L,
            amountMinor = 5_600L,
            direction = Direction.DEBIT,
            merchant = "your paytm wallet",
            merchantNormalized = "YOUR PAYTM WALLET",
            category = Category.OTHER,
            categorySource = CategorySource.RULE,
            occurredAt = Instant.parse("2025-07-14T10:00:00Z"),
            source = TxnSource.NOTIFICATION,
            rawMessageHash = "hash",
            sourceMessageBody = body,
        )
        repo.rawMessages += RawMessageRecord(
            id = 10L,
            sourceId = "notification",
            sender = "sms",
            body = body,
            postedAt = Instant.parse("2025-07-14T10:00:00Z"),
            contentHash = "hash",
            resultingTxnId = 7L,
            status = RawMessageStatus.AI_PENDING,
        )
        return repo
    }
}

private class RecordingCategorizer(
    private val result: Category?,
) : FinanceCategorizer {
    var calls = 0
    var messageBody: String? = null

    override suspend fun categorize(merchantRaw: String, messageBody: String): Category? {
        calls++
        this.messageBody = messageBody
        return result
    }
}

private class RecordingTitleExtractor(
    private val result: String?,
) : FinanceTitleExtractor {
    var calls = 0
    var messageBody: String? = null

    override suspend fun extractTitle(messageBody: String, merchantHint: String?): String? {
        calls++
        this.messageBody = messageBody
        return result
    }
}
