package com.mrperfectlyfine.petu.feature.finance.domain.rules

import androidx.room.Room
import androidx.work.Data
import androidx.work.ForegroundUpdater
import androidx.work.ListenableWorker.Result
import androidx.work.WorkerParameters
import androidx.work.impl.utils.futures.SettableFuture
import com.mrperfectlyfine.petu.core.ai.task.LlmService
import com.mrperfectlyfine.petu.core.backup.BackupEngine
import com.mrperfectlyfine.petu.core.backup.BackupStateGate
import com.mrperfectlyfine.petu.core.common.AppError
import com.mrperfectlyfine.petu.core.common.AppResult
import com.mrperfectlyfine.petu.feature.finance.data.db.FinanceDatabase
import com.mrperfectlyfine.petu.feature.finance.data.model.AnalysisRule
import com.mrperfectlyfine.petu.feature.finance.data.model.AnalysisRulePreview
import com.mrperfectlyfine.petu.feature.finance.domain.ai.FinanceTasks
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.any
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], manifest = Config.NONE)
class AnalysisRulePreviewWorkerTest {
    private val context = RuntimeEnvironment.getApplication()
    private val gate = BackupStateGate(context)
    private val db = Room.inMemoryDatabaseBuilder(context, FinanceDatabase::class.java).allowMainThreadQueries().build()
    private val llm = mock<LlmService>()
    private val rule = AnalysisRule(id = "rule", name = "Lunch", matchText = "Paid INR {number} to SWIGGY.",
        fields = "title", prompt = "Extract a purchase title.", exampleMessage = "Paid INR 420 to SWIGGY.")
    private val preview = AnalysisRulePreview(id = "preview", ruleJson = AnalysisRules.encode(rule),
        modelId = "chatgpt/test-model", postedAtEpochMs = 0)
    @After fun close() = db.close()

    @Test fun selectedRuleResultCompletesOnlyItsCurrentPreview() = runBlocking {
        db.analysisRuleDao().upsertPreview(preview)
        whenever(llm.executeWithModelId(eq(preview.modelId), eq(FinanceTasks.analyzeRule), any(), any()))
            .thenReturn(AppResult.Success(RuleAnalysisResult(title = "Lunch")))
        assertEquals(Result.success(), worker().doWork())
        val result = db.analysisRuleDao().getPreview(preview.id)!!
        assertEquals("COMPLETE", result.status)
        assertTrue(result.resultJson.orEmpty().contains("Lunch"))
        assertNull(result.error)
    }

    @Test fun restoreDuringProviderCallDoesNotPublishOldPreviewFailure() = runBlocking {
        db.analysisRuleDao().upsertPreview(preview)
        val engine = BackupEngine(context, gate)
        val archive = ByteArrayOutputStream()
        assertEquals(AppResult.Success(Unit), engine.export(archive, emptyList(), 1))
        whenever(llm.executeWithModelId(eq(preview.modelId), eq(FinanceTasks.analyzeRule), any(), any()))
            .thenAnswer {
                runBlocking { assertEquals(AppResult.Success(Unit), engine.import(ByteArrayInputStream(archive.toByteArray()), emptyList())) }
                AppResult.Failure(AppError.Llm.AccountAccess("Usage limit"))
            }
        assertEquals(Result.failure(), worker().doWork())
        assertEquals(preview.copy(status = "RUNNING"), db.analysisRuleDao().getPreview(preview.id))
    }

    private fun worker(): AnalysisRulePreviewWorker {
        val foreground = mock<ForegroundUpdater>()
        whenever(foreground.setForegroundAsync(any(), any(), any())).thenReturn(SettableFuture.create<Void>().also { it.set(null) })
        val params = mock<WorkerParameters>()
        whenever(params.id).thenReturn(UUID.randomUUID())
        whenever(params.inputData).thenReturn(Data.Builder().putString("preview_id", preview.id).build())
        whenever(params.foregroundUpdater).thenReturn(foreground)
        return AnalysisRulePreviewWorker(context, params, db, RuleAnalysisService(llm), gate)
    }
}
