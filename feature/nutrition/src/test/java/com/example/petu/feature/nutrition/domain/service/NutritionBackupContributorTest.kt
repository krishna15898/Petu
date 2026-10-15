package com.example.petu.feature.nutrition.domain.service

import com.example.petu.core.miniapp.BackupReadContext
import com.example.petu.core.miniapp.BackupWriteContext
import com.example.petu.feature.nutrition.data.model.LoggedMeal
import com.example.petu.feature.nutrition.domain.async.NutritionLocalAnalysisScheduler
import com.example.petu.feature.nutrition.domain.repository.MealLogger
import com.example.petu.feature.nutrition.domain.repository.NutritionTargetRepository
import com.example.petu.feature.nutrition.domain.repository.UserPreferences
import com.example.petu.feature.nutrition.domain.repository.UserPreferencesRepository
import java.io.File
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.mock
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], manifest = Config.NONE)
class NutritionBackupContributorTest {

    private val writeContext = object : BackupWriteContext {
        override suspend fun putFile(relativePath: String, source: File) = Unit
    }
    private val readContext = object : BackupReadContext {
        override suspend fun getFile(relativePath: String): File? = null
    }

    @Test
    fun `pending local meal survives export import and is requeued`() = runBlocking {
        val pending = LoggedMeal(
            id = 7,
            foodName = "two eggs",
            nutrients = emptyList(),
            imageFileName = null,
            timestamp = 1234,
            analysisStatus = NutritionLocalAnalysisScheduler.STATUS_PENDING,
            analysisInputText = "two eggs",
            analysisModelId = "local-qwen3-0.6b-direct",
            analysisJobId = "job-7",
        )
        val edit = pending.copy(id = 8, analysisEditInstruction = "Make this one egg",
            analysisInputText = "{\"foodName\":\"two eggs\",\"nutrients\":[]}")
        val mealLogger = mock<MealLogger>()
        whenever(mealLogger.getAllMeals()).thenReturn(flowOf(listOf(pending, edit, pending.copy(id = 9, analysisStatus = null, analysisJobId = null,
            fitbitSyncError = "Fitbit sync failed", fitbitSyncAttemptId = "old-sync"))))
        whenever(mealLogger.getAllSavedMeals()).thenReturn(flowOf(emptyList()))

        val targets = mock<NutritionTargetRepository>()
        whenever(targets.getAllTargets()).thenReturn(flowOf(emptyList()))

        val preferences = mock<UserPreferencesRepository>()
        whenever(preferences.userPreferences).thenReturn(flowOf(UserPreferences()))

        val scheduler = mock<NutritionLocalAnalysisScheduler>()
        val contributor = NutritionBackupContributor(
            mealLogger = mealLogger,
            targetRepository = targets,
            userPreferencesRepository = preferences,
            localAnalysisScheduler = scheduler,
            targetJobs = mock(),
            targetScheduler = mock(),
            context = RuntimeEnvironment.getApplication(),
        )

        val payload = contributor.export(writeContext)
        contributor.import(payload, contributor.version, readContext)

        val restored = org.mockito.kotlin.argumentCaptor<List<LoggedMeal>>()
        verify(mealLogger).replaceAll(restored.capture())
        org.junit.Assert.assertEquals(3, restored.firstValue.size)
        listOf(pending, edit).zip(restored.firstValue).forEach { (original, saved) ->
            org.junit.Assert.assertNotEquals(original.analysisJobId, saved.analysisJobId)
            org.junit.Assert.assertEquals(original.copy(analysisJobId = saved.analysisJobId), saved)
        }
        org.junit.Assert.assertEquals("Fitbit sync failed", restored.firstValue[2].fitbitSyncError)
        org.junit.Assert.assertNotEquals("old-sync", restored.firstValue[2].fitbitSyncAttemptId)
        org.junit.Assert.assertNull(restored.firstValue[2].analysisStatus)
        verify(scheduler).resumeRestoredPending()
    }
    @Test
    fun `failed meal keeps its error across import and is never converted to pending`() = runBlocking {
        val pending = LoggedMeal(
            id = 7,
            foodName = "two eggs",
            nutrients = emptyList(),
            imageFileName = null,
            timestamp = 1234,
            analysisStatus = NutritionLocalAnalysisScheduler.STATUS_FAILED,
            analysisError = "Temporary outage",
            analysisInputText = "two eggs",
            analysisModelId = "local-qwen3-0.6b-direct",
            analysisJobId = "job-7",
        )
        val mealLogger = mock<MealLogger>()
        whenever(mealLogger.getAllMeals()).thenReturn(flowOf(listOf(pending)))
        whenever(mealLogger.getAllSavedMeals()).thenReturn(flowOf(emptyList()))

        val targets = mock<NutritionTargetRepository>()
        whenever(targets.getAllTargets()).thenReturn(flowOf(emptyList()))

        val preferences = mock<UserPreferencesRepository>()
        whenever(preferences.userPreferences).thenReturn(flowOf(UserPreferences()))

        val scheduler = mock<NutritionLocalAnalysisScheduler>()
        val contributor = NutritionBackupContributor(
            mealLogger = mealLogger,
            targetRepository = targets,
            userPreferencesRepository = preferences,
            localAnalysisScheduler = scheduler,
            targetJobs = mock(),
            targetScheduler = mock(),
            context = RuntimeEnvironment.getApplication(),
        )

        val payload = contributor.export(writeContext)
        contributor.import(payload, contributor.version, readContext)

        val restored = org.mockito.kotlin.argumentCaptor<List<LoggedMeal>>()
        verify(mealLogger).replaceAll(restored.capture())
        org.junit.Assert.assertNotEquals(pending.analysisJobId, restored.firstValue.single().analysisJobId)
        org.junit.Assert.assertEquals(pending.copy(analysisJobId = restored.firstValue.single().analysisJobId), restored.firstValue.single())
        verify(scheduler).resumeRestoredPending()
    }
}
