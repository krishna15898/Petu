package com.mrperfectlyfine.petu.feature.finance.domain.async

import androidx.room.Room
import androidx.work.Data
import androidx.work.ForegroundUpdater
import androidx.work.ListenableWorker.Result
import androidx.work.WorkerParameters
import androidx.work.impl.utils.futures.SettableFuture
import com.mrperfectlyfine.petu.core.backup.AutoBackupScheduler
import com.mrperfectlyfine.petu.core.backup.BackupStateGate
import com.mrperfectlyfine.petu.core.backup.BackupEngine
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import com.mrperfectlyfine.petu.core.ai.task.LlmService
import com.mrperfectlyfine.petu.core.common.AppError
import com.mrperfectlyfine.petu.core.common.AppResult
import com.mrperfectlyfine.petu.feature.finance.data.db.FinanceDatabase
import com.mrperfectlyfine.petu.feature.finance.data.model.AnalysisRule
import com.mrperfectlyfine.petu.feature.finance.data.model.Category
import com.mrperfectlyfine.petu.feature.finance.data.model.CategorySource
import com.mrperfectlyfine.petu.feature.finance.data.model.Direction
import com.mrperfectlyfine.petu.feature.finance.data.model.Txn
import com.mrperfectlyfine.petu.feature.finance.data.repository.RoomFinanceRepositoryImpl
import com.mrperfectlyfine.petu.feature.finance.domain.ai.ExtractTitleResponse
import com.mrperfectlyfine.petu.feature.finance.domain.ai.FinanceTasks
import com.mrperfectlyfine.petu.feature.finance.domain.rules.AnalysisRules
import com.mrperfectlyfine.petu.feature.finance.domain.rules.RuleAnalysisResult
import com.mrperfectlyfine.petu.feature.finance.domain.rules.RuleAnalysisService
import java.time.Instant
import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.any
import org.mockito.kotlin.isNull
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], manifest = Config.NONE)
class FinanceLocalAiWorkerTest {
    private val context = RuntimeEnvironment.getApplication()
    private val backupGate = BackupStateGate(context)
    private val db = Room.inMemoryDatabaseBuilder(context, FinanceDatabase::class.java)
        .allowMainThreadQueries().build()
    private val repository = RoomFinanceRepositoryImpl(
        db.accountDao(), db.txnDao(), db.rawMessageDao(), db.categoryRuleDao(), mock<AutoBackupScheduler>(), backupGate,
    )
    private val llm = mock<LlmService>()
    private val quota = AppError.Llm.AccountAccess("Your ChatGPT usage limit was reached.")
    private val modelId = "chatgpt/test-model"
    private val jobId = "captured-job"

    @After fun close() = db.close()

    @Test fun ordinaryEnrichmentStopsOnAccountLimitEvenWhenTitleSucceeds() = runBlocking {
        val txn = capture()
        whenever(llm.executeWithModelId(eq(modelId), eq(FinanceTasks.extractTitle), isNull(), any()))
            .thenReturn(AppResult.Success(ExtractTitleResponse("New title")))
        whenever(llm.executeWithModelId(eq(modelId), eq(FinanceTasks.categorize), isNull(), any()))
            .thenReturn(AppResult.Failure(quota))
        assertEquals(Result.failure(), worker(txn.id).doWork())
        assertFailedUnchanged(txn)
    }

    @Test fun rememberedRuleStopsOnAccountLimitWithoutAutomaticRetry() = runBlocking {
        val txn = capture(withRule = true)
        whenever(llm.executeWithModelId(eq(modelId), eq(FinanceTasks.analyzeRule), any(), any()))
            .thenReturn(AppResult.Failure(quota))
        assertEquals(Result.failure(), worker(txn.id).doWork())
        assertFailedUnchanged(txn)
    }

    @Test fun unselectedFieldEnrichmentCannotHideAccountFailureAfterRuleSucceeds() = runBlocking {
        val txn = capture(withRule = true)
        whenever(llm.executeWithModelId(eq(modelId), eq(FinanceTasks.analyzeRule), any(), any()))
            .thenReturn(AppResult.Success(RuleAnalysisResult(title = "Office meal")))
        whenever(llm.executeWithModelId(eq(modelId), eq(FinanceTasks.categorize), isNull(), any()))
            .thenReturn(AppResult.Failure(quota))
        assertEquals(Result.failure(), worker(txn.id).doWork())
        assertFailedUnchanged(txn)
        assertNull(repository.getCategoryRule("swiggy"))
    }

    @Test fun temporaryAccountOutageFailsImmediatelyAndKeepsPinnedRuleForManualRetry() = runBlocking {
        val txn = capture(withRule = true)
        val outage = AppError.Llm.AccountAccess("Try again shortly.", retryable = true)
        whenever(llm.executeWithModelId(eq(modelId), eq(FinanceTasks.analyzeRule), any(), any()))
            .thenReturn(AppResult.Failure(outage))
        assertEquals(Result.failure(), worker(txn.id).doWork())
        assertEquals(txn.copy(aiAnalysisStatus = FinanceLocalAiScheduler.STATUS_FAILED, aiAnalysisError = outage.message), repository.getTxnById(txn.id))
    }

    @Test fun exhaustedTemporaryAccountOutageFailsInsteadOfRetrying() = runBlocking {
        val txn = capture(withRule = true)
        val outage = AppError.Llm.AccountAccess("Try again shortly.", retryable = true)
        whenever(llm.executeWithModelId(eq(modelId), eq(FinanceTasks.analyzeRule), any(), any()))
            .thenReturn(AppResult.Failure(outage))
        assertEquals(Result.failure(), worker(txn.id, attempts = 2).doWork())
        assertEquals(FinanceLocalAiScheduler.STATUS_FAILED, repository.getTxnById(txn.id)?.aiAnalysisStatus)
    }

    @Test fun accountFailureCannotOverwriteEditThatClearsJobDuringInference() = runBlocking {
        val txn = capture(withRule = true)
        val corrected = txn.copy(merchant = "My correction", aiAnalysisStatus = null, aiJobId = null, aiModelId = null)
        whenever(llm.executeWithModelId(eq(modelId), eq(FinanceTasks.analyzeRule), any(), any()))
            .thenAnswer {
                runBlocking { repository.upsertTxn(corrected) }
                AppResult.Failure(quota)
            }
        assertEquals(Result.success(), worker(txn.id).doWork())
        assertEquals(corrected, repository.getTxnById(txn.id))
    }

    @Test fun restoreDuringInferenceRejectsOldResultWithoutFailureStatusWriteOrRetry() = runBlocking {
        val txn = capture(withRule = true)
        val engine = BackupEngine(context, backupGate)
        val archive = ByteArrayOutputStream()
        assertEquals(AppResult.Success(Unit), engine.export(archive, emptyList(), 1))
        whenever(llm.executeWithModelId(eq(modelId), eq(FinanceTasks.analyzeRule), any(), any()))
            .thenAnswer {
                runBlocking {
                    assertEquals(AppResult.Success(Unit), engine.import(ByteArrayInputStream(archive.toByteArray()), emptyList()))
                }
                AppResult.Failure(quota)
            }
        assertEquals(Result.failure(), worker(txn.id).doWork())
        assertEquals(txn.copy(aiAnalysisStatus = FinanceLocalAiScheduler.STATUS_RUNNING), repository.getTxnById(txn.id))
        assertNull(repository.getCategoryRule("swiggy"))
        org.mockito.kotlin.verify(llm, org.mockito.kotlin.times(1)).executeWithModelId(eq(modelId), eq(FinanceTasks.analyzeRule), any(), any())
        Unit
    }

    private suspend fun capture(withRule: Boolean = false): Txn {
        val rule = AnalysisRule(
            id = "rule", name = "Lunch", matchText = "Paid INR {number} to SWIGGY.",
            fields = "title", prompt = "Extract a purchase title.", exampleMessage = "Paid INR 680 to SWIGGY.",
        )
        val txn = Txn(
            amountMinor = 68_000, direction = Direction.DEBIT, merchant = "SWIGGY", category = Category.OTHER,
            categorySource = CategorySource.LLM, merchantNormalized = "swiggy", occurredAt = Instant.EPOCH,
            sourceMessageBody = rule.exampleMessage,
            analysisRuleJson = if (withRule) AnalysisRules.encode(rule) else null,
            aiAnalysisStatus = FinanceLocalAiScheduler.STATUS_PENDING, aiJobId = jobId, aiModelId = modelId,
        )
        return txn.copy(id = repository.upsertTxn(txn))
    }

    private suspend fun assertFailedUnchanged(txn: Txn) {
        assertEquals(
            txn.copy(aiAnalysisStatus = FinanceLocalAiScheduler.STATUS_FAILED, aiAnalysisError = quota.message),
            repository.getTxnById(txn.id),
        )
    }

    private fun worker(txnId: Long, attempts: Int = 0): FinanceLocalAiWorker {
        val foreground = mock<ForegroundUpdater>()
        whenever(foreground.setForegroundAsync(any(), any(), any())).thenReturn(
            SettableFuture.create<Void>().also { it.set(null) },
        )
        val params = mock<WorkerParameters>()
        whenever(params.id).thenReturn(UUID.randomUUID())
        whenever(params.inputData).thenReturn(Data.Builder()
            .putLong(FinanceLocalAiScheduler.KEY_TXN_ID, txnId)
            .putString(FinanceLocalAiScheduler.KEY_JOB_ID, jobId).build())
        whenever(params.runAttemptCount).thenReturn(attempts)
        whenever(params.foregroundUpdater).thenReturn(foreground)
        return FinanceLocalAiWorker(context, params, llm, repository, RuleAnalysisService(llm), mock(), db, backupGate)
    }
    @Test fun amountOnlyRuleDoesNotHideFallbackTitleFailureOrReexecuteFailedJob() = runBlocking {
        val base = capture()
        val rule = AnalysisRule(id = "amount", name = "Amount", matchText = "Paid INR {number} to SWIGGY.",
            fields = "amount", prompt = "Amount field: 1", exampleMessage = "Paid INR 680 to SWIGGY.")
        val txn = base.copy(category = Category.FOOD_DELIVERY, analysisRuleJson = AnalysisRules.encode(rule))
        repository.upsertTxn(txn)
        val outage = AppError.Network(null)
        whenever(llm.executeWithModelId(eq(modelId), eq(FinanceTasks.analyzeRule), any(), any()))
            .thenReturn(AppResult.Success(RuleAnalysisResult(amountMinor = 68_000)))
        whenever(llm.executeWithModelId(eq(modelId), eq(FinanceTasks.extractTitle), isNull(), any()))
            .thenReturn(AppResult.Failure(outage))
        assertEquals(Result.failure(), worker(txn.id).doWork())
        assertEquals(FinanceLocalAiScheduler.STATUS_FAILED, repository.getTxnById(txn.id)?.aiAnalysisStatus)
        assertEquals(Result.success(), worker(txn.id).doWork())
        org.mockito.kotlin.verify(llm, org.mockito.kotlin.times(1)).executeWithModelId(eq(modelId), eq(FinanceTasks.extractTitle), isNull(), any())
        Unit
    }

}
