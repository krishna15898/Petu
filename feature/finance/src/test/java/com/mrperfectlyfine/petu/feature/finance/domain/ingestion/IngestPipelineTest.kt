package com.mrperfectlyfine.petu.feature.finance.domain.ingestion

import com.mrperfectlyfine.petu.feature.finance.data.db.CategoryTotal
import com.mrperfectlyfine.petu.feature.finance.data.model.Account
import com.mrperfectlyfine.petu.feature.finance.data.model.AccountType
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
import com.mrperfectlyfine.petu.core.ai.task.InvalidModelSelectionException
import com.mrperfectlyfine.petu.core.backup.BackupStaleCommandException
import kotlinx.coroutines.CancellationException
import com.mrperfectlyfine.petu.feature.finance.domain.ai.FinanceTitleExtractor
import com.mrperfectlyfine.petu.feature.finance.domain.async.FinanceLocalAiScheduler
import com.mrperfectlyfine.petu.feature.finance.domain.currency.CurrencyConverter
import com.mrperfectlyfine.petu.feature.finance.domain.repository.FinanceRepository
import com.mrperfectlyfine.petu.feature.finance.data.model.AnalysisRule
import com.mrperfectlyfine.petu.feature.finance.domain.rules.AnalysisRuleRepository
import com.mrperfectlyfine.petu.feature.finance.domain.rules.AnalysisRules
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertNull
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever
import org.mockito.kotlin.verify
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** A minimal in-memory [FinanceRepository] fake - just enough surface for [IngestPipeline]. */
private class FakeFinanceRepository : FinanceRepository {
    val accounts = mutableListOf<Account>()
    val txns = mutableListOf<Txn>()
    val rawMessages = mutableListOf<RawMessageRecord>()
    val categoryRules = mutableListOf<CategoryRule>()
    private var nextTxnId = 1L
    private var nextRawMessageId = 1L
    private var nextAccountId = 1L

    override fun getActiveAccounts(): Flow<List<Account>> = flowOf(accounts.filter { !it.isArchived })
    override fun getAllAccounts(): Flow<List<Account>> = flowOf(accounts.toList())
    override suspend fun upsertAccount(account: Account): Long {
        val id = if (account.id != 0L) account.id else nextAccountId++
        val stored = account.copy(id = id)
        accounts.removeAll { it.id == id }
        accounts.add(stored)
        return id
    }
    override suspend fun archiveAccount(id: Long) {
        val index = accounts.indexOfFirst { it.id == id }
        if (index >= 0) accounts[index] = accounts[index].copy(isArchived = true)
    }
    override suspend fun findAccountByTail(tail: String): Account? =
        accounts.firstOrNull { it.accountTail == tail && !it.isArchived }

    override fun getAllTxns(): Flow<List<Txn>> = flowOf(txns)
    override fun getTxnsForRange(start: Instant, end: Instant): Flow<List<Txn>> = flowOf(emptyList())
    override fun getCategoryTotalsForRange(start: Instant, end: Instant): Flow<List<CategoryTotal>> = flowOf(emptyList())
    override suspend fun getTxnById(id: Long): Txn? = txns.firstOrNull { it.id == id }
    override suspend fun upsertTxn(txn: Txn): Long {
        val id = if (txn.id != 0L) txn.id else nextTxnId++
        val stored = txn.copy(id = id)
        txns.removeAll { it.id == id }
        txns.add(stored)
        return id
    }
    override suspend fun deleteTxn(id: Long) { txns.removeAll { it.id == id } }

    override suspend fun findNearbyTxn(
        direction: Direction,
        amountMinor: Long,
        accountId: Long?,
        merchantNormalized: String,
        start: Instant,
        end: Instant,
    ): Txn? = txns.firstOrNull {
        val identityMatches = if (accountId != null) {
            it.accountId == accountId
        } else {
            merchantNormalized.isNotBlank() && it.merchantNormalized.isNotBlank() &&
                (it.merchantNormalized.contains(merchantNormalized) || merchantNormalized.contains(it.merchantNormalized))
        }
        it.source != TxnSource.NEARBY_SPLIT && it.direction == direction &&
            (it.originalAmountMinor ?: it.amountMinor) == amountMinor && identityMatches &&
            !it.occurredAt.isBefore(start) && !it.occurredAt.isAfter(end)
    }

    override suspend fun getCategoryRule(merchantNormalized: String): CategoryRule? =
        categoryRules.firstOrNull { it.merchantNormalized == merchantNormalized }
    override suspend fun upsertCategoryRule(rule: CategoryRule) {
        categoryRules.removeAll { it.merchantNormalized == rule.merchantNormalized }
        categoryRules.add(rule)
    }
    override fun getAllCategoryRules(): Flow<List<CategoryRule>> = flowOf(categoryRules)

    override suspend fun insertRawMessageIfNew(record: RawMessageRecord): Long? {
        if (rawMessages.any { it.contentHash == record.contentHash }) return null
        val id = nextRawMessageId++
        rawMessages.add(record.copy(id = id))
        return id
    }
    override suspend fun getRawMessageByHash(contentHash: String): RawMessageRecord? =
        rawMessages.firstOrNull { it.contentHash == contentHash }
    override suspend fun getRawMessageById(id: Long): RawMessageRecord? =
        rawMessages.firstOrNull { it.id == id }
    override fun getAllRawMessages(): Flow<List<RawMessageRecord>> = flowOf(rawMessages)

    override suspend fun updateRawMessageResult(id: Long, status: RawMessageStatus, resultingTxnId: Long?) {
        val index = rawMessages.indexOfFirst { it.id == id }
        if (index >= 0) rawMessages[index] = rawMessages[index].copy(status = status, resultingTxnId = resultingTxnId)
    }

    override suspend fun getAllAccountsSnapshot(): List<Account> = accounts.toList()
    override suspend fun getAllTxnsSnapshot(): List<Txn> = txns.toList()
    override suspend fun getPendingAiTxnsSnapshot(): List<Txn> = txns.filter { it.aiAnalysisStatus != null }
    override suspend fun getAllRawMessagesSnapshot(): List<RawMessageRecord> = rawMessages.toList()
    override suspend fun getAllCategoryRulesSnapshot(): List<CategoryRule> = categoryRules.toList()

    override suspend fun replaceAllAccounts(accounts: List<Account>) { this.accounts.apply { clear(); addAll(accounts) } }
    override suspend fun replaceAllTxns(txns: List<Txn>) { this.txns.apply { clear(); addAll(txns) } }
    override suspend fun replaceAllRawMessages(records: List<RawMessageRecord>) { this.rawMessages.apply { clear(); addAll(records) } }
    override suspend fun replaceAllCategoryRules(rules: List<CategoryRule>) { this.categoryRules.apply { clear(); addAll(rules) } }
}

/** Never calls a real LLM - just returns whatever [result] is configured, and counts calls. */
private class FakeFinanceCategorizer(private val result: Category? = null) : FinanceCategorizer {
    var callCount = 0
        private set
    var lastMessageBody: String? = null
        private set

    override suspend fun categorize(merchantRaw: String, messageBody: String): Category? {
        callCount++
        lastMessageBody = messageBody
        return result
    }
}

/** Never calls a real LLM - defaults to null (simulating an unavailable model), which exercises the regex-merchant fallback in most tests. */
private class FakeFinanceTitleExtractor(
    private val result: String? = null,
    private var failuresRemaining: Int = 0,
) : FinanceTitleExtractor {
    var callCount = 0
        private set
    var lastMessageBody: String? = null
        private set

    override suspend fun extractTitle(messageBody: String, merchantHint: String?): String? {
        callCount++
        if (failuresRemaining > 0) {
            failuresRemaining--
            error("simulated title extraction failure")
        }
        lastMessageBody = messageBody
        return result
    }
}

class IngestPipelineTest {

    @Test fun bodylessNotificationEventsRemainDistinctWhileReconnectDoesNotAddHistoryOrSpends() = runBlocking {
        val repo = FakeFinanceRepository()
        val category = FakeFinanceCategorizer()
        val title = FakeFinanceTitleExtractor()
        val ingest = pipeline(repo, category, title)
        val first = RawMessage("notification", "dev.synthetic.chat", "Notification text is unavailable.",
            Instant.parse("2026-10-14T10:00:00Z"), "Synthetic Chat", "first-key")
        val messages = listOf(first, first.copy(notificationKey = "second-key"), first.copy(postedAt = first.postedAt.plusMillis(1)))
        messages.forEach { assertEquals(IngestOutcome.NotRelevant, ingest.process(it, automaticTracking = false)) }
        messages.reversed().forEach { assertEquals(IngestOutcome.Duplicate, ingest.process(it, automaticTracking = false)) }
        assertEquals(3, repo.rawMessages.size)
        assertEquals(3, repo.rawMessages.map { it.contentHash }.toSet().size)
        assertTrue(repo.rawMessages.all { it.body == first.body && it.sourceLabel == "Synthetic Chat" &&
            it.status == RawMessageStatus.IGNORED_APP_NOT_TRACKED && it.resultingTxnId == null })
        assertTrue(repo.txns.isEmpty())
        assertEquals(0, category.callCount)
        assertEquals(0, title.callCount)
    }

    @Test fun unselectedAppIsCapturedLocallyWithoutAiOrTransactionCreationAndCanBeTrackedExplicitly() = runBlocking {
        val repo = FakeFinanceRepository()
        val category = FakeFinanceCategorizer()
        val title = FakeFinanceTitleExtractor()
        val ingest = pipeline(repo, category, title)
        val input = sms("INR 420 debited from A/c XX1234 to SWIGGY. Ref 121212.", sender = "dev.synthetic.chat")
            .copy(sourceLabel = "Synthetic Chat")
        assertEquals(IngestOutcome.NotRelevant, ingest.process(input, automaticTracking = false))
        val captured = repo.rawMessages.single()
        assertEquals("Synthetic Chat", captured.sourceLabel)
        assertEquals(RawMessageStatus.IGNORED_APP_NOT_TRACKED, captured.status)
        assertTrue(repo.txns.isEmpty())
        assertEquals(0, category.callCount)
        assertEquals(0, title.callCount)
        // Enabling the source does not replay already captured history automatically.
        assertEquals(IngestOutcome.Duplicate, ingest.process(input, automaticTracking = true))
        assertTrue(repo.txns.isEmpty())
        assertTrue(ingest.trackCaptured(captured.id) is IngestOutcome.Created)
        assertEquals(1, repo.txns.size)
    }

    private fun pipeline(
        repo: FinanceRepository,
        categorizer: FinanceCategorizer = FakeFinanceCategorizer(),
        titleExtractor: FinanceTitleExtractor = FakeFinanceTitleExtractor(),
        localModelId: String? = null,
        scheduler: FinanceLocalAiScheduler = mock(),
        currencyConverter: CurrencyConverter = mock(),
        rules: List<AnalysisRule> = emptyList(),
        policyFailure: Exception? = null,
    ): IngestPipeline {
        val policy = mock<LocalAiExecutionPolicy>()
        runBlocking {
            if (policyFailure != null) whenever(policy.readyModelId(any())).thenThrow(policyFailure)
            else whenever(policy.readyModelId(any())).thenReturn(localModelId)
        }
        if (localModelId != null) whenever(scheduler.newJobId()).thenReturn("job-1")
        val ruleRepository = mock<AnalysisRuleRepository>()
        runBlocking { whenever(ruleRepository.snapshot()).thenReturn(rules) }
        return IngestPipeline(repo, categorizer, titleExtractor, policy, scheduler, currencyConverter, ruleRepository)
    }

    private fun sms(body: String, postedAt: Instant = Instant.parse("2026-07-22T10:00:00Z"), sender: String = "VM-HDFCBK") =
        RawMessage(sourceId = "notification", sender = sender, body = body, postedAt = postedAt)

    @Test fun explicitFutureFormatBypassesOnlyAppAndRelevanceGatesButKeepsDedupe() = runBlocking {
        val repo = FakeFinanceRepository()
        val ingest = pipeline(repo)
        val input = sms("Wallet movement Rs.55.00 from A/c XX1234 to QA TRANSFER TEST.")
        // Use text the static heuristic does not recognise.
        val message = input.copy(body = "Wallet movement Rs.55.00 from A/c XX1234 to QA PERSON.")
        assertEquals(IngestOutcome.NotRelevant, ingest.process(message, automaticTracking = false))
        // Explicit current-message Track still handles already captured history.
        assertTrue(ingest.trackCaptured(repo.rawMessages.single().id) is IngestOutcome.Created)
        val future = message.copy(body = message.body.replace("55.00", "75.00"), postedAt = message.postedAt.plusSeconds(30))
        assertTrue(ingest.process(future, automaticTracking = false, forceTracking = true) is IngestOutcome.Created)
        assertEquals(7500L, repo.txns.last().amountMinor)
        assertEquals(IngestOutcome.Duplicate, ingest.process(future, automaticTracking = false, forceTracking = true))
        assertEquals(2, repo.txns.size)
    }

    @Test fun deletedCaptureSuppressesAutomaticReplayAndExplicitTrackPinsCurrentRuleToFreshRow() = runBlocking {
        val repo = FakeFinanceRepository()
        val body = "Rs.4.12 debited from A/c XX8888 to QA DELETE TEST. Available balance Rs.817.99."
        val input = sms(body)
        val originalRule = AnalysisRule(id = "remembered", name = "Remembered title", revision = 1,
            matchText = AnalysisRules.fingerprint(body), fields = "title",
            prompt = "Title: Original saved title", exampleMessage = body)
        val originalPipeline = pipeline(repo, localModelId = "selected-model", rules = listOf(originalRule))
        val originalId = (originalPipeline.process(input) as IngestOutcome.Created).txnId
        val originalTxn = repo.txns.single()
        val originalAudit = repo.rawMessages.single()
        repo.deleteTxn(originalId)
        val currentRule = originalRule.copy(revision = 2, prompt = "Title: Current remembered title")
        val currentPipeline = pipeline(repo, localModelId = "selected-model", rules = listOf(currentRule))

        // Legacy AUTO_MATCHED dangling links and projected DELETED tombstones both
        // keep automatic redeliveries from recreating an intentionally deleted row.
        assertEquals(IngestOutcome.Duplicate, currentPipeline.process(input))
        assertTrue(repo.txns.isEmpty())
        repo.rawMessages[0] = originalAudit.copy(status = RawMessageStatus.DELETED)
        assertEquals(IngestOutcome.Duplicate, currentPipeline.process(input))
        assertTrue(repo.txns.isEmpty())

        val freshId = (currentPipeline.trackCaptured(originalAudit.id) as IngestOutcome.Created).txnId
        assertTrue(freshId != originalId)
        val fresh = repo.txns.single()
        assertEquals(412L, fresh.amountMinor)
        assertEquals("Current remembered title", fresh.merchant)
        assertEquals(body, fresh.sourceMessageBody)
        assertEquals(originalAudit.contentHash, fresh.rawMessageHash)
        assertEquals(currentRule, AnalysisRules.decode(fresh.analysisRuleJson))
        assertEquals(originalRule, AnalysisRules.decode(originalTxn.analysisRuleJson))
        assertEquals(body, originalTxn.sourceMessageBody)
        assertEquals(originalAudit.copy(status = RawMessageStatus.AUTO_MATCHED, resultingTxnId = freshId),
            repo.rawMessages.single())
        assertEquals(IngestOutcome.MatchedExisting(freshId), currentPipeline.trackCaptured(originalAudit.id))
        assertEquals(IngestOutcome.Duplicate, currentPipeline.process(input))
        assertEquals(1, repo.txns.size)
    }

    @Test fun legacyDanglingCaptureCanBeExplicitlyTrackedWithoutFirstReceivingAnotherNotification() = runBlocking {
        val repo = FakeFinanceRepository()
        val input = sms("INR 420 debited from A/c XX1234 to SWIGGY.")
        val ingest = pipeline(repo)
        val originalId = (ingest.process(input) as IngestOutcome.Created).txnId
        val audit = repo.rawMessages.single()
        repo.deleteTxn(originalId)
        assertEquals(RawMessageStatus.AUTO_MATCHED, audit.status)
        val newId = (ingest.trackCaptured(audit.id) as IngestOutcome.Created).txnId
        assertTrue(newId != originalId)
        assertEquals(newId, repo.rawMessages.single().resultingTxnId)
        assertEquals(1, repo.txns.size)
    }

    @Test fun cancellationDoesNotBecomeRetryableDomainFailure() = runBlocking {
        val repo = FakeFinanceRepository()
        val cancelled = CancellationException("Stopped")
        val error = runCatching { pipeline(repo, policyFailure = cancelled).process(sms("INR 420 debited from A/c XX1234 to SWIGGY.")) }.exceptionOrNull()
        assertEquals(cancelled, error)
        assertEquals(RawMessageStatus.PROCESSING, repo.rawMessages.single().status)
        assertTrue(repo.txns.isEmpty())
    }

    @Test fun staleRestoreCommandDoesNotWriteRetryableStatus() = runBlocking {
        val repo = FakeFinanceRepository()
        val stale = BackupStaleCommandException()
        val error = runCatching { pipeline(repo, policyFailure = stale).process(sms("INR 420 debited from A/c XX1234 to SWIGGY.")) }.exceptionOrNull()
        assertEquals(stale, error)
        assertEquals(RawMessageStatus.PROCESSING, repo.rawMessages.single().status)
        assertTrue(repo.txns.isEmpty())
    }

    @Test fun invalidSelectedModelKeepsAuditWithoutCallingAlternateEnrichment() = runBlocking {
        val repo = FakeFinanceRepository()
        val title = FakeFinanceTitleExtractor()
        val category = FakeFinanceCategorizer()
        val invalid = InvalidModelSelectionException()
        val error = runCatching { pipeline(repo, category, title, policyFailure = invalid).process(sms("INR 420 debited from A/c XX1234 to SWIGGY.")) }.exceptionOrNull()
        assertEquals(invalid, error)
        assertEquals(RawMessageStatus.FAILED_RETRYABLE, repo.rawMessages.single().status)
        assertTrue(repo.txns.isEmpty())
        assertEquals(0, title.callCount)
        assertEquals(0, category.callCount)
    }

    @Test fun smsNotificationPrefixDoesNotReuseExampleAmountInTitleCorrectionRule() = runBlocking {
        val example = "+15550101001: Rs.37.43 debited from A/c XX8888 to QA LIVE STORE. Available balance Rs.900.00."
        val rule = AnalysisRule(id = "live", name = "QA Live Purchases messages",
            matchText = AnalysisRules.fingerprint(example), fields = AnalysisRules.availableFields.joinToString(","),
            prompt = "When the message matches this format:\nTitle: QA Live Purchases\nCategory: Other\nDirection: DEBIT",
            exampleMessage = example, revision = 1)
        val next = "+15550101001: Rs.38.44 debited from A/c XX8888 to QA LIVE STORE. Available balance Rs.861.56."
        val repo = FakeFinanceRepository()
        pipeline(repo, localModelId = "selected-model", rules = listOf(rule)).process(sms(next, sender = "com.example.sms"))
        val stored = repo.txns.single()
        assertEquals(3844L, stored.amountMinor)
        assertEquals("QA Live Purchases", stored.merchant)
        assertEquals("8888", repo.accounts.single().accountTail)
        assertEquals(86156L, repo.accounts.single().balanceMinor)
        assertEquals(rule, AnalysisRules.decode(stored.analysisRuleJson))
        assertEquals(RawMessageStatus.AUTO_MATCHED, repo.rawMessages.single().status)
    }

    @Test
    fun rememberedFormatUsesEachNewPaymentAmountAndCustomCategory() = runBlocking {
        val body = "Available balance INR 9000. Paid INR 420 to SWIGGY on 22-Jul-26. Ref AB123456."
        val rule = AnalysisRule(
            id = "swiggy", name = "Swiggy purchases", sourceId = "notification", sender = "VM-HDFCBK",
            matchText = AnalysisRules.fingerprint(body), fields = "title,category,amount",
            prompt = "Title: Swiggy order\nCategory: Office lunches\nAmount field: 2\nDirection: DEBIT",
            exampleMessage = body, revision = 3,
        )
        val repo = FakeFinanceRepository()
        val input = sms("Available balance INR 7000. Paid INR 680 to SWIGGY on 23-Jul-26. Ref CD987654.")
        pipeline(repo, rules = listOf(rule)).process(input)
        val txn = repo.txns.single()
        assertEquals(68_000L, txn.amountMinor)
        assertEquals("Swiggy order", txn.merchant)
        assertEquals("Office lunches", txn.customCategory)
        assertEquals(CategorySource.USER, txn.categorySource)
        assertEquals("notification", txn.sourceId)
        assertEquals("VM-HDFCBK", txn.sourceSender)
        assertEquals(rule, AnalysisRules.decode(txn.analysisRuleJson))
    }

    @Test
    fun savedRuleCannotTurnOtpAuthorizationIntoSpend() = runBlocking {
        val body = "OTP 123456 for a purchase of INR 420 at SWIGGY."
        val rule = AnalysisRule(id = "otp", name = "Example", matchText = AnalysisRules.fingerprint(body),
            fields = "title", prompt = "Title: Swiggy", exampleMessage = body)
        val repo = FakeFinanceRepository()
        assertEquals(IngestOutcome.NotRelevant, pipeline(repo, rules = listOf(rule)).process(sms(body)))
        assertEquals(RawMessageStatus.IGNORED_NOT_TRANSACTION, repo.rawMessages.single().status)
        assertTrue(repo.txns.isEmpty())
    }

    @Test
    fun mixedOtpCompletedCreditPinsFullSourceAndDoesNotReplayFailedEnrichment() = runBlocking {
        val body = "OTP 864219 to authorize INR900 purchase from A/c XX1111 at REQUEST STORE. " +
            "INR61.83 credited to A/c XX8888 from QA REFUND STORE. Never share OTP."
        val rule = AnalysisRule(id = "mixed-otp", name = "Completed credit", revision = 2,
            matchText = AnalysisRules.fingerprint(body), fields = "title",
            prompt = "Title: Completed refund", exampleMessage = body)
        val repo = FakeFinanceRepository()
        val scheduler = mock<FinanceLocalAiScheduler>()
        val ingest = pipeline(repo, localModelId = "selected-model", scheduler = scheduler, rules = listOf(rule))
        val input = sms(body)

        assertTrue(ingest.process(input) is IngestOutcome.Created)
        val txn = repo.txns.single()
        assertEquals(6_183L, txn.amountMinor)
        assertEquals(Direction.CREDIT, txn.direction)
        assertEquals("Completed refund", txn.merchant)
        assertEquals("8888", repo.accounts.single().accountTail)
        assertEquals(body, txn.sourceMessageBody)
        assertEquals(body, repo.rawMessages.single().body)
        assertEquals(MessageHasher.hash(input), txn.rawMessageHash)
        assertEquals(rule, AnalysisRules.decode(txn.analysisRuleJson))
        assertEquals(txn.id, repo.rawMessages.single().resultingTxnId)
        assertEquals(RawMessageStatus.AUTO_MATCHED, repo.rawMessages.single().status)

        val failed = txn.copy(aiAnalysisStatus = "FAILED", aiAnalysisError = "Provider unavailable")
        repo.txns[0] = failed
        assertEquals(IngestOutcome.Duplicate, ingest.process(input))
        assertEquals(listOf(failed), repo.txns)
        assertEquals(1, repo.rawMessages.size)
        verify(scheduler).enqueue(txn.id, "job-1")
    }

    @Test
    fun mixedOtpCompletedDebitUsesItsAmountInsteadOfAuthorizationAmount() = runBlocking {
        val repo = FakeFinanceRepository()
        val body = "OTP 864219 for INR900 purchase. Rs. 61.83 debited from A/c XX8888 to QA STORE. Do not share OTP."

        assertTrue(pipeline(repo).process(sms(body)) is IngestOutcome.Created)
        assertEquals(6_183L, repo.txns.single().amountMinor)
        assertEquals(Direction.DEBIT, repo.txns.single().direction)
        assertEquals(body, repo.txns.single().sourceMessageBody)
        assertEquals(RawMessageStatus.AUTO_MATCHED, repo.rawMessages.single().status)
    }

    @Test
    fun multipleCompletedOtpEventsStayInCapturedAuditWithoutGuessingTransaction() = runBlocking {
        val repo = FakeFinanceRepository()
        val ingest = pipeline(repo)
        val input = sms("OTP 864219. INR61.83 debited from A/c XX8888. INR62.84 credited to A/c XX8888.")

        assertEquals(IngestOutcome.NotRelevant, ingest.process(input))
        assertTrue(repo.txns.isEmpty())
        assertEquals(input.body, repo.rawMessages.single().body)
        assertEquals(RawMessageStatus.IGNORED_NOT_TRANSACTION, repo.rawMessages.single().status)
        assertEquals(IngestOutcome.Duplicate, ingest.process(input))
        assertEquals(1, repo.rawMessages.size)
    }

    @Test
    fun ignoredOtpAuthorizationStillAllowsExplicitManualTrack() = runBlocking {
        val repo = FakeFinanceRepository()
        val ingest = pipeline(repo)
        val input = sms("OTP 864219 for a purchase of INR900 at REQUEST STORE.")
        assertEquals(IngestOutcome.NotRelevant, ingest.process(input))

        assertTrue(ingest.trackCaptured(repo.rawMessages.single().id) is IngestOutcome.Created)
        assertEquals(90_000L, repo.txns.single().amountMinor)
        assertEquals(input.body, repo.txns.single().sourceMessageBody)
        assertEquals(repo.txns.single().id, repo.rawMessages.single().resultingTxnId)
    }

    @Test
    fun queuedSpendPinsExactRulePromptInsteadOfMutableReference() = runBlocking {
        val body = "INR 420 debited from A/c XX1234 to SWIGGY on 22-Jul-26."
        val rule = AnalysisRule(id = "rule", name = "Swiggy", matchText = AnalysisRules.fingerprint(body),
            fields = "title", prompt = "Title: Swiggy order", exampleMessage = body, revision = 2)
        val repo = FakeFinanceRepository()
        pipeline(repo, localModelId = "gemini-2.5-flash", rules = listOf(rule)).process(sms(body))
        val queued = repo.txns.single()
        assertEquals("gemini-2.5-flash", queued.aiModelId)
        assertEquals(2, AnalysisRules.decode(queued.analysisRuleJson)?.revision)
        assertEquals("Title: Swiggy order", AnalysisRules.decode(queued.analysisRuleJson)?.prompt)
        assertEquals("PENDING", queued.aiAnalysisStatus)
    }

    @Test
    fun `an irrelevant message is kept for captured-notification review`() = runBlocking {
        val repo = FakeFinanceRepository()
        val outcome = pipeline(repo).process(sms("445566 is your OTP. Do not share it with anyone."))

        assertEquals(IngestOutcome.NotRelevant, outcome)
        assertEquals(RawMessageStatus.IGNORED_NOT_TRANSACTION, repo.rawMessages.single().status)
        assertTrue(repo.txns.isEmpty())
    }

    @Test
    fun `a generated Airtel bill is not treated as a completed transaction`() = runBlocking {
        val repo = FakeFinanceRepository()
        val body =
            "Hi Sri Krishna Sahoo, Bill for your Airtel Black plan has been generated. " +
                "Current Month Payable Amount: Rs. 2567.72 (Inclusive of tax) Due By: 28-Sep-26 " +
                "Bill Summary This month Plan Rental: Rs. 2176.04 Tax: Rs. 391.68"

        val outcome = pipeline(repo).process(sms(body))

        assertEquals(IngestOutcome.NotRelevant, outcome)
        assertEquals(RawMessageStatus.IGNORED_NOT_TRANSACTION, repo.rawMessages.single().status)
        assertTrue(repo.txns.isEmpty())
    }

    @Test
    fun `ignored captured notification can be explicitly tracked`() = runBlocking {
        val repo = FakeFinanceRepository()
        val pipeline = pipeline(repo)
        pipeline.process(sms("Dinner with friends at Cafe Aurora"))

        val captured = repo.rawMessages.single()
        val outcome = pipeline.trackCaptured(captured.id)

        assertTrue(outcome is IngestOutcome.Created)
        assertEquals(1, repo.txns.size)
        assertEquals(repo.txns.single().id, repo.rawMessages.single().resultingTxnId)
    }

    @Test
    fun `downloaded local model creates transaction immediately and queues enrichment`() = runBlocking {
        val repo = FakeFinanceRepository()
        val categorizer = FakeFinanceCategorizer(Category.FOOD_DELIVERY)
        val titleExtractor = FakeFinanceTitleExtractor("IRCTC Train Booking")
        val scheduler = mock<FinanceLocalAiScheduler>()

        val outcome = pipeline(
            repo = repo,
            categorizer = categorizer,
            titleExtractor = titleExtractor,
            localModelId = "local-qwen3-0.6b-direct",
            scheduler = scheduler,
        ).process(
            sms("Rs. 56 debited from your paytm wallet on 14-07-2025 for irctc train booking"),
        )

        assertTrue(outcome is IngestOutcome.Created)
        val txn = repo.txns.single()
        assertEquals(FinanceLocalAiScheduler.STATUS_PENDING, txn.aiAnalysisStatus)
        assertEquals("local-qwen3-0.6b-direct", txn.aiModelId)
        assertEquals("job-1", txn.aiJobId)
        assertEquals(0, categorizer.callCount)
        assertEquals(0, titleExtractor.callCount)
        verify(scheduler).enqueue(txn.id, "job-1")
    }

    @Test
    fun `selected online model creates a durable job without using a local model`() = runBlocking {
        val repo = FakeFinanceRepository()
        val scheduler = mock<FinanceLocalAiScheduler>()
        pipeline(repo, localModelId = "gemini-3.8-flash", scheduler = scheduler)
            .process(sms("Rs. 56 debited from your paytm wallet on 14-07-2025 for irctc train booking"))
        val txn = repo.txns.single()
        assertEquals("gemini-3.8-flash", txn.aiModelId)
        assertEquals(FinanceLocalAiScheduler.STATUS_PENDING, txn.aiAnalysisStatus)
        verify(scheduler).enqueue(txn.id, "job-1")
    }

    @Test
    fun `a completed utility bill payment is categorized as utilities`() = runBlocking {
        val repo = FakeFinanceRepository()

        val outcome = pipeline(repo).process(
            sms("Paid INR 2567.72 for Airtel Black broadband bill from account 7096"),
        )

        assertTrue(outcome is IngestOutcome.Created)
        assertEquals(Category.UTILITIES, repo.txns.single().category)
    }

    @Test
    fun `credit-card balance-transfer marketing is not treated as a transaction`() = runBlocking {
        val repo = FakeFinanceRepository()
        val body =
            "Dear Cardholder, with the Balance Transfer on EMI facility on your credit card, " +
                "you can avoid high interest rates. Simply transfer your other bank credit card's outstanding."

        val outcome = pipeline(repo).process(sms(body))

        assertEquals(IngestOutcome.NotRelevant, outcome)
        assertEquals(RawMessageStatus.IGNORED_NOT_TRANSACTION, repo.rawMessages.single().status)
        assertTrue(repo.txns.isEmpty())
    }

    @Test
    fun `a weak financial word with a concrete amount can still be transactional`() = runBlocking {
        val repo = FakeFinanceRepository()
        val outcome = pipeline(repo).process(sms("INR 250 transfer from account 1234 to SHOP ABC"))

        assertTrue(outcome is IngestOutcome.Created)
        assertEquals(1, repo.txns.size)
    }

    @Test
    fun `a parseable message with an unseen merchant creates a transaction categorized via the contains fallback`() = runBlocking {
        val repo = FakeFinanceRepository()
        repo.categoryRules.add(CategoryRule("SWIGGY", Category.FOOD_DELIVERY, CategorySource.RULE))

        val outcome = pipeline(repo).process(
            sms("Rs.500.00 debited from A/c XX1234 on 22-Jul-26 to swiggy@ybl. Ref No 123456789012 -HDFC Bank"),
        )

        assertTrue(outcome is IngestOutcome.Created)
        assertEquals(1, repo.txns.size)
        val txn = repo.txns.single()
        assertEquals(50_000L, txn.amountMinor)
        assertEquals(Direction.DEBIT, txn.direction)
        // "swiggy@ybl" normalizes to "SWIGGY YBL", not exactly "SWIGGY" - the contains
        // fallback is what makes this categorize correctly, not an exact dictionary hit.
        assertEquals(Category.FOOD_DELIVERY, txn.category)
        assertEquals(CategorySource.RULE, txn.categorySource)
        assertEquals(TxnSource.NOTIFICATION, txn.source)
    }

    @Test
    fun `an exact normalized-merchant match uses the dictionary directly`() = runBlocking {
        val repo = FakeFinanceRepository()
        repo.categoryRules.add(CategoryRule("UBER", Category.CABS_TRANSPORT, CategorySource.RULE))

        pipeline(repo).process(sms("Rs.150.00 debited from A/c XX9999 to UBER. Ref No 111222333"))

        assertEquals(Category.CABS_TRANSPORT, repo.txns.single().category)
    }

    @Test
    fun `an unrecognized merchant is sent to the LLM, tried before defaulting to OTHER`() = runBlocking {
        val repo = FakeFinanceRepository()
        val categorizer = FakeFinanceCategorizer(result = null) // simulates the LLM also finding nothing useful

        val outcome = pipeline(repo, categorizer).process(sms("Rs.75.00 debited from A/c XX1234 to RANDOMSHOP123. Ref No 555"))

        assertTrue(outcome is IngestOutcome.Created)
        assertEquals(Category.OTHER, repo.txns.single().category)
        assertEquals(1, categorizer.callCount)
    }

    @Test
    fun `the categorizer receives the full message body, not just the regex-guessed merchant`() = runBlocking {
        // The regex merchant alone ("your paytm wallet") has no signal about what the
        // spend was actually for - the categorizer needs the full text to have any
        // chance of inferring something better than OTHER.
        val repo = FakeFinanceRepository()
        val categorizer = FakeFinanceCategorizer(result = Category.CABS_TRANSPORT)
        val body = "Rs. 56 debited from your paytm wallet on 14-07-2025 for irctc train booking"

        pipeline(repo, categorizer).process(sms(body))

        assertEquals(body, categorizer.lastMessageBody)
        assertEquals(Category.CABS_TRANSPORT, repo.txns.single().category)
    }

    @Test
    fun `an unrecognized merchant categorized by the LLM gets that category and caches a new rule`() = runBlocking {
        val repo = FakeFinanceRepository()
        val categorizer = FakeFinanceCategorizer(result = Category.SUBSCRIPTIONS)

        val outcome = pipeline(repo, categorizer).process(sms("Rs.199.00 debited from A/c XX1234 to NEWSTREAMINGCO. Ref No 666"))

        assertTrue(outcome is IngestOutcome.Created)
        val txn = repo.txns.single()
        assertEquals(Category.SUBSCRIPTIONS, txn.category)
        assertEquals(CategorySource.LLM, txn.categorySource)
        val rule = repo.categoryRules.single()
        assertEquals(Category.SUBSCRIPTIONS, rule.category)
        assertEquals(CategorySource.LLM, rule.source)
    }

    @Test
    fun `a second transaction from a newly-learned merchant uses the cached rule instead of calling the LLM again`() = runBlocking {
        val repo = FakeFinanceRepository()
        val categorizer = FakeFinanceCategorizer(result = Category.SUBSCRIPTIONS)
        val ingest = pipeline(repo, categorizer)

        // A month apart, like a recurring subscription charge - well outside the fuzzy
        // dedupe window, so this must land as two distinct txns rather than being
        // collapsed the way "two differently-worded notifications..." below deliberately is.
        ingest.process(sms("Rs.199.00 debited from A/c XX1234 to NEWSTREAMINGCO. Ref No 777"))
        ingest.process(
            sms(
                "Rs.199.00 debited from A/c XX1234 to NEWSTREAMINGCO. Ref No 888",
                postedAt = Instant.parse("2026-08-22T10:00:00Z"),
            ),
        )

        assertEquals(1, categorizer.callCount)
        assertEquals(2, repo.txns.size)
        assertTrue(repo.txns.all { it.category == Category.SUBSCRIPTIONS && it.categorySource == CategorySource.LLM })
    }

    @Test
    fun `a merchant already covered by a rule never reaches the LLM`() = runBlocking {
        val repo = FakeFinanceRepository()
        repo.categoryRules.add(CategoryRule("UBER", Category.CABS_TRANSPORT, CategorySource.RULE))
        val categorizer = FakeFinanceCategorizer(result = Category.OTHER)

        pipeline(repo, categorizer).process(sms("Rs.150.00 debited from A/c XX9999 to UBER. Ref No 999"))

        assertEquals(0, categorizer.callCount)
    }

    @Test
    fun `a message with an amount but no determinable merchant still creates a partial transaction flagged for review`() = runBlocking {
        val repo = FakeFinanceRepository()
        val categorizer = FakeFinanceCategorizer(result = Category.SHOPPING)

        val outcome = pipeline(repo, categorizer).process(sms("Rs.200.00 debited. Ref No 998877."))

        assertTrue(outcome is IngestOutcome.Created)
        val txn = repo.txns.single()
        assertEquals(20_000L, txn.amountMinor)
        assertEquals(Direction.DEBIT, txn.direction)
        assertEquals("", txn.merchant)
        assertEquals(Category.OTHER, txn.category)
        assertTrue(txn.needsReview)
        // Nothing to categorize without a merchant - the LLM must not be called for it.
        assertEquals(0, categorizer.callCount)
    }

    @Test
    fun `a cleanly-parsed transaction is not flagged for review`() = runBlocking {
        val repo = FakeFinanceRepository()

        pipeline(repo).process(sms("Rs.500.00 debited from A/c XX1234 to swiggy@ybl. Ref No 444"))

        assertTrue(!repo.txns.single().needsReview)
    }

    @Test
    fun `the capture channel's human-readable label is stored on the transaction, not the merchant`() = runBlocking {
        val repo = FakeFinanceRepository()

        pipeline(repo).process(
            RawMessage(
                sourceId = "notification",
                sender = "com.google.android.apps.messaging",
                sourceLabel = "SMS",
                body = "Rs.500.00 debited from A/c XX1234 to swiggy@ybl. Ref No 555",
                postedAt = Instant.parse("2026-07-22T10:00:00Z"),
            ),
        )

        val txn = repo.txns.single()
        assertEquals("swiggy@ybl", txn.merchant)
        assertEquals("SMS", txn.sourceApp)
    }

    @Test
    fun `a relevant but totally unparseable message still creates a needsReview stub transaction, not a dead-end record`() = runBlocking {
        val repo = FakeFinanceRepository()
        val body = "Your account was debited successfully. Please check your statement for details."

        val outcome = pipeline(repo).process(sms(body))

        assertTrue(outcome is IngestOutcome.Created)
        val txn = repo.txns.single()
        assertEquals(0L, txn.amountMinor)
        assertEquals(Direction.DEBIT, txn.direction)
        assertEquals("", txn.merchant)
        assertTrue(txn.needsReview)
        assertEquals(body, txn.sourceMessageBody)
        assertEquals(1, repo.rawMessages.size)
        assertEquals(RawMessageStatus.AUTO_MATCHED, repo.rawMessages.single().status)
        assertEquals(txn.id, repo.rawMessages.single().resultingTxnId)
    }

    @Test
    fun `two different unparseable messages arriving close together each get their own stub transaction`() = runBlocking {
        // Every stub shares the same placeholder amount/direction/account signature - this
        // guards against ingestUnparsed() ever being routed through the cross-source
        // dedupe/nearby-match check, which would incorrectly collapse them into one.
        val repo = FakeFinanceRepository()
        val ingest = pipeline(repo)
        val t0 = Instant.parse("2026-07-22T10:00:00Z")

        ingest.process(sms("Your account was debited successfully. Check your statement.", postedAt = t0))
        ingest.process(
            sms("A payment was debited from your account. Please check your bank statement for the amount.", postedAt = t0.plusSeconds(30)),
        )

        assertEquals(2, repo.txns.size)
    }

    @Test
    fun `a normally-parsed transaction also keeps the original message text`() = runBlocking {
        val repo = FakeFinanceRepository()
        val body = "Rs.500.00 debited from A/c XX1234 to swiggy@ybl. Ref No 338"

        pipeline(repo).process(sms(body))

        assertEquals(body, repo.txns.single().sourceMessageBody)
    }

    @Test
    fun `rescanning the exact same message is a no-op duplicate`() = runBlocking {
        val repo = FakeFinanceRepository()
        val message = sms("Rs.500.00 debited from A/c XX1234 to swiggy@ybl. Ref No 111")
        val ingest = pipeline(repo)

        ingest.process(message)
        val secondOutcome = ingest.process(message)

        assertEquals(IngestOutcome.Duplicate, secondOutcome)
        assertEquals(1, repo.txns.size)
    }

    @Test
    fun `a failed ingest is marked retryable and the same captured message can succeed later`() = runBlocking {
        val repo = FakeFinanceRepository()
        val extractor = FakeFinanceTitleExtractor(result = "Recovered title", failuresRemaining = 1)
        val ingest = pipeline(repo, titleExtractor = extractor)
        val message = sms("Rs.500.00 debited from A/c XX1234 to swiggy@ybl. Ref No 515")

        runCatching { ingest.process(message) }
        assertEquals(RawMessageStatus.FAILED_RETRYABLE, repo.rawMessages.single().status)
        assertTrue(repo.txns.isEmpty())

        assertEquals(IngestOutcome.Duplicate, ingest.process(message))
        assertEquals(RawMessageStatus.FAILED_RETRYABLE, repo.rawMessages.single().status)
        val retry = ingest.trackCaptured(repo.rawMessages.single().id)
        assertTrue(retry is IngestOutcome.Created)
        assertEquals(RawMessageStatus.AUTO_MATCHED, repo.rawMessages.single().status)
        assertEquals("Recovered title", repo.txns.single().merchant)
    }

    @Test
    fun `same amount without account or matching merchant is not fuzzy-deduped`() = runBlocking {
        val repo = FakeFinanceRepository()
        val ingest = pipeline(repo)
        val t0 = Instant.parse("2026-07-22T10:00:00Z")

        ingest.process(sms("Rs.500.00 debited to UBER. Ref No 516", postedAt = t0))
        val second = ingest.process(sms("Rs.500.00 debited to SWIGGY. Ref No 517", postedAt = t0.plusSeconds(30)))

        assertTrue(second is IngestOutcome.Created)
        assertEquals(2, repo.txns.size)
    }

    @Test
    fun `two differently-worded notifications describing the same real transaction collapse into one txn`() = runBlocking {
        // e.g. the bank's own SMS-shaped notification and a UPI app's differently-worded
        // one for the same real transaction - both captured via the same notification
        // listener, from different sender packages.
        val repo = FakeFinanceRepository()
        val ingest = pipeline(repo)
        val t0 = Instant.parse("2026-07-22T10:00:00Z")

        val firstOutcome = ingest.process(
            sms("Rs.500.00 debited from A/c XX1234 on 22-Jul-26 to swiggy@ybl. Ref No 111", postedAt = t0),
        )
        val secondOutcome = ingest.process(
            RawMessage(
                sourceId = "notification",
                sender = "com.example.bank",
                body = "You have spent Rs 500.00 at SWIGGY on 22-Jul-26",
                postedAt = t0.plusSeconds(60),
            ),
        )

        assertTrue(firstOutcome is IngestOutcome.Created)
        assertTrue(secondOutcome is IngestOutcome.MatchedExisting)
        assertEquals(1, repo.txns.size)
    }

    @Test
    fun `a parsed account tail resolves to the matching existing account`() = runBlocking {
        val repo = FakeFinanceRepository()
        repo.accounts.add(Account(id = 7, name = "HDFC Savings", type = AccountType.BANK, accountTail = "1234"))

        pipeline(repo).process(sms("Rs.500.00 debited from A/c XX1234 to swiggy@ybl. Ref No 222"))

        assertEquals(7L, repo.txns.single().accountId)
    }

    @Test
    fun `a parsed account tail with no existing match auto-creates an account instead of leaving the txn unassigned`() = runBlocking {
        val repo = FakeFinanceRepository()

        pipeline(repo).process(sms("Rs.500.00 debited from A/c XX9999 to swiggy@ybl. Ref No 333"))

        val txn = repo.txns.single()
        assertEquals(1, repo.accounts.size)
        val created = repo.accounts.single()
        assertEquals(txn.accountId, created.id)
        assertEquals("9999", created.accountTail)
        assertEquals(AccountType.BANK, created.type)
    }

    @Test
    fun `a message with an available balance figure seeds the auto-created account's balance`() = runBlocking {
        val repo = FakeFinanceRepository()

        pipeline(repo).process(
            sms("Rs.500.00 debited from A/c XX8888 to swiggy@ybl. Avl Bal Rs.12,345.00. Ref No 334"),
        )

        assertEquals(1_234_500L, repo.accounts.single().balanceMinor)
    }

    @Test
    fun `a later message's balance figure updates an already-known account`() = runBlocking {
        val repo = FakeFinanceRepository()
        repo.accounts.add(Account(id = 5, name = "Existing", type = AccountType.BANK, balanceMinor = 100_00, accountTail = "7777"))

        pipeline(repo).process(
            sms("Rs.500.00 debited from A/c XX7777 to swiggy@ybl. Avl Bal Rs.50.00. Ref No 335"),
        )

        assertEquals(5_000L, repo.accounts.single { it.id == 5L }.balanceMinor)
    }

    @Test
    fun `the AI-extracted title is used as the transaction title when available`() = runBlocking {
        val repo = FakeFinanceRepository()
        val titleExtractor = FakeFinanceTitleExtractor(result = "Salary")

        pipeline(repo, titleExtractor = titleExtractor).process(
            sms("INR 50000 credited for salary to hdfc account 1234 on 22-Jul-26"),
        )

        val txn = repo.txns.single()
        assertEquals("Salary", txn.merchant)
        assertEquals(1, titleExtractor.callCount)
    }

    @Test
    fun `title extraction failure falls back to the regex-parsed merchant`() = runBlocking {
        val repo = FakeFinanceRepository()
        val titleExtractor = FakeFinanceTitleExtractor(result = null)

        pipeline(repo, titleExtractor = titleExtractor).process(
            sms("Rs.500.00 debited from A/c XX1234 to swiggy@ybl. Ref No 336"),
        )

        assertEquals("swiggy@ybl", repo.txns.single().merchant)
    }

    @Test
    fun `a stated date in the message is used for occurredAt, keeping the notification's time-of-day`() = runBlocking {
        val repo = FakeFinanceRepository()
        val postedAt = Instant.parse("2026-07-22T10:15:30Z")

        pipeline(repo).process(
            sms(
                "Rs. 56 debited from your paytm wallet on 14-07-2025 for irctc train booking",
                postedAt = postedAt,
            ),
        )

        val zone = ZoneId.systemDefault()
        val occurredAt = repo.txns.single().occurredAt
        assertEquals(LocalDate.of(2025, 7, 14), occurredAt.atZone(zone).toLocalDate())
        assertEquals(postedAt.atZone(zone).toLocalTime(), occurredAt.atZone(zone).toLocalTime())
    }

    @Test
    fun `a message with no stated date keeps the notification's own timestamp untouched`() = runBlocking {
        val repo = FakeFinanceRepository()
        val postedAt = Instant.parse("2026-07-22T10:15:30Z")

        pipeline(repo).process(
            sms("Rs.500.00 debited from A/c XX1234 to swiggy@ybl. Ref No 337", postedAt = postedAt),
        )

        assertEquals(postedAt, repo.txns.single().occurredAt)
    }

    @Test
    fun `foreign currency amount is converted to INR and source amount is retained`() = runBlocking {
        val repo = FakeFinanceRepository()
        val converter = mock<CurrencyConverter>()
        whenever(converter.toInr(138L, "SGD", LocalDate.of(2026, 9, 24))).thenReturn(9_000L)

        val outcome = pipeline(repo, currencyConverter = converter).process(
            sms("SGD1.38 spent on your SBI Credit Card ending 9317 at ORACLESINGAPORE on 24/09/2026."),
        )

        assertTrue(outcome is IngestOutcome.Created)
        val txn = repo.txns.single()
        assertEquals(9_000L, txn.amountMinor)
        assertEquals("INR", txn.currency)
        assertEquals("SGD", txn.sourceCurrency)
        assertEquals(138L, txn.sourceAmountMinor)
    }

    @Test fun `failed foreign conversions preserve each original without matching unknown INR amounts`() = runBlocking {
        val repo = FakeFinanceRepository()
        val converter = mock<CurrencyConverter>()
        whenever(converter.toInr(any(), any(), any())).thenReturn(null)
        val body = "USD92233720368547758.07 spent on your SBI Credit Card ending 9317 at CAFE on 24/09/2026."
        val postedAt = LocalDate.of(2026, 9, 24).atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant()
        val subject = pipeline(repo, currencyConverter = converter)
        val outcome = subject.process(sms(body, postedAt = postedAt))
        assertTrue(outcome is IngestOutcome.Created)
        val txn = repo.txns.single()
        assertEquals(0L, txn.amountMinor)
        assertEquals("INR", txn.currency)
        assertEquals("USD", txn.sourceCurrency)
        assertEquals(Long.MAX_VALUE, txn.sourceAmountMinor)
        assertEquals(body, txn.sourceMessageBody)
        assertTrue(txn.needsReview)
        val second = subject.process(sms(body.replace("758.07", "758.06"), postedAt = postedAt.plusSeconds(1)))
        assertTrue(second is IngestOutcome.Created)
        assertEquals(2, repo.txns.size)
        assertEquals(Long.MAX_VALUE - 1, repo.txns.last().sourceAmountMinor)
        assertTrue(repo.txns.last().needsReview)
        verify(converter).toInr(Long.MAX_VALUE, "USD", LocalDate.of(2026, 9, 24))
        verify(converter).toInr(Long.MAX_VALUE - 1, "USD", LocalDate.of(2026, 9, 24))
        Unit
    }

    @Test fun existingSwiggyPromptAssignsWalletOnTheNextAmountWithoutAnAccountNumber() = runBlocking {
        val repo = FakeFinanceRepository()
        val id = repo.upsertAccount(Account(name = "Swiggy Money", type = AccountType.WALLET))
        val example = "Rs. 244.00 debited from your Swiggy Money. View balance or get support at https://www.swiggy.com/my-account/swiggy-money"
        val rule = AnalysisRule(id = "swiggy", name = "Swiggy Money messages", matchText = AnalysisRules.fingerprint(example),
            fields = "title,category,amount,direction", prompt = "Category: FOOD_DELIVERY\nTitle: Swiggy\nDirection: DEBIT\nAccount: swiggy money", exampleMessage = example)
        val ingest = pipeline(repo, rules = listOf(rule))
        assertTrue(ingest.process(sms(example.replace("244.00", "1050.00"))) is IngestOutcome.Created)
        val txn = repo.txns.single()
        assertEquals(id, txn.accountId)
        assertEquals(105_000L, txn.amountMinor)
        assertEquals(id, AnalysisRules.decode(txn.analysisRuleJson)?.accountId)

        repo.upsertAccount(Account(name = "SWIGGY MONEY", type = AccountType.WALLET))
        assertTrue(ingest.process(sms(example.replace("244.00", "450.00"))) is IngestOutcome.Created)
        assertNull(repo.txns.last().accountId)
        assertEquals(id, repo.txns.first().accountId)
    }

    @Test fun unparsedCapturedMessageKeepsItsRuleAccountWhileAiIsQueued() = runBlocking {
        val repo = FakeFinanceRepository()
        val id = repo.upsertAccount(Account(name = "Swiggy money", type = AccountType.WALLET))
        val body = "Spent 703.00 INR from Swiggy Money."
        val input = sms(body)
        assertEquals(null, com.mrperfectlyfine.petu.feature.finance.domain.parsing.TemplateParser.parse(input))
        val rule = AnalysisRule(id = "wallet", name = "Swiggy", matchText = AnalysisRules.fingerprint(body),
            fields = "title", prompt = "Title: Swiggy\nAccount: Swiggy money", exampleMessage = body)
        val scheduler = mock<FinanceLocalAiScheduler>()
        val ingest = pipeline(repo, localModelId = "selected-local-model", scheduler = scheduler, rules = listOf(rule))
        assertEquals(IngestOutcome.NotRelevant, ingest.process(input, automaticTracking = false))
        assertTrue(ingest.trackCaptured(repo.rawMessages.single().id) is IngestOutcome.Created)
        val txn = repo.txns.single()
        assertEquals(id, txn.accountId)
        assertEquals(0L, txn.amountMinor)
        assertTrue(txn.needsReview)
        assertEquals(FinanceLocalAiScheduler.STATUS_PENDING, txn.aiAnalysisStatus)
        assertEquals(id, AnalysisRules.decodeAll(txn.analysisRuleJson).single().accountId)
        verify(scheduler).enqueue(txn.id, "job-1")
        repo.archiveAccount(id)
        assertTrue(ingest.process(input.copy(body = body.replace("703", "704"), postedAt = input.postedAt.plusSeconds(3600)), forceTracking = true) is IngestOutcome.Created)
        assertEquals(null, repo.txns.last().accountId)
    }

    @Test fun rememberedAccountUsesStableIdAcrossRenamesAndDoesNotGuessAnotherArchivedAccount() = runBlocking {
        val repo = FakeFinanceRepository()
        val id = repo.upsertAccount(Account(name = "Swiggy money", type = AccountType.WALLET))
        val body = "INR 420 debited from A/c XX1234 to SWIGGY on 22-Jul-26."
        val rule = AnalysisRule(id = "wallet", name = "Swiggy", matchText = AnalysisRules.fingerprint(body),
            fields = "title", prompt = "Title: Swiggy", exampleMessage = body, accountId = id)
        val ingest = pipeline(repo, rules = listOf(rule))
        assertTrue(ingest.process(sms(body)) is IngestOutcome.Created)
        assertEquals(id, repo.txns.last().accountId)
        repo.upsertAccount(repo.accounts.single().copy(name = "Swiggy wallet"))
        assertTrue(ingest.process(sms(body.replace("420", "500"), postedAt = Instant.parse("2026-07-22T11:00:00Z"))) is IngestOutcome.Created)
        assertEquals(id, repo.txns.last().accountId)
        repo.archiveAccount(id)
        assertTrue(ingest.process(sms(body.replace("420", "600"), postedAt = Instant.parse("2026-07-22T12:00:00Z"))) is IngestOutcome.Created)
        assertTrue(repo.txns.last().accountId != id)
    }

}
