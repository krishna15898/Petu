package com.mrperfectlyfine.petu.feature.nutrition.domain.service

import com.mrperfectlyfine.petu.core.miniapp.BackupReadContext
import com.mrperfectlyfine.petu.core.miniapp.BackupWriteContext
import com.mrperfectlyfine.petu.feature.nutrition.data.model.LoggedMeal
import com.mrperfectlyfine.petu.feature.nutrition.data.model.SavedMeal
import com.mrperfectlyfine.petu.feature.nutrition.data.model.inputContext
import com.mrperfectlyfine.petu.feature.nutrition.domain.async.NutritionLocalAnalysisScheduler
import com.mrperfectlyfine.petu.feature.nutrition.domain.repository.MealLogger
import com.mrperfectlyfine.petu.feature.nutrition.domain.repository.NutritionTargetRepository
import com.mrperfectlyfine.petu.feature.nutrition.domain.repository.UserPreferences
import com.mrperfectlyfine.petu.feature.nutrition.domain.repository.UserPreferencesRepository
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
        val favourite = SavedMeal(name = "Breakfast", imageUrl = null, nutrients = emptyList(),
            calories = 155.0, protein = 13.0, carbs = 1.0, fat = 11.0, originalDescription = "Two eggs poached in water")
        val edit = pending.copy(id = 8, analysisEditInstruction = "Make this one egg", originalContext = favourite.inputContext(),
            analysisInputText = "{\"foodName\":\"two eggs\",\"nutrients\":[]}")
        val mealLogger = mock<MealLogger>()
        whenever(mealLogger.getAllMeals()).thenReturn(flowOf(listOf(pending, edit, pending.copy(id = 9, analysisStatus = null, analysisJobId = null,
            fitbitSyncError = "GoogleHealth sync failed", fitbitSyncAttemptId = "old-sync"))))
        whenever(mealLogger.getAllSavedMeals()).thenReturn(flowOf(listOf(favourite)))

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
        verify(mealLogger).replaceAllSavedMeals(listOf(favourite))
        org.junit.Assert.assertEquals(3, restored.firstValue.size)
        listOf(pending, edit).zip(restored.firstValue).forEach { (original, saved) ->
            org.junit.Assert.assertNotEquals(original.analysisJobId, saved.analysisJobId)
            org.junit.Assert.assertEquals(original.copy(analysisJobId = saved.analysisJobId), saved)
        }
        org.junit.Assert.assertEquals("GoogleHealth sync failed", restored.firstValue[2].fitbitSyncError)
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
    @Test fun googleResourceAndUnknownWriteRoundTripWhileOldNumericLinksRemainCompatible() = runBlocking {
        val logger = mock<MealLogger>()
        val remoteName = "users/test-user/dataTypes/nutrition-log/dataPoints/one"
        val linked = LoggedMeal(7, "Linked meal", null, 1234, emptyList(), googleHealthLogName = remoteName)
        val uncertain = linked.copy(id = 8, googleHealthLogName = null, googleHealthWriteState = "original-attempt",
            googleHealthOperationName = "operations/pending", fitbitSyncError = "Check Google Health", fitbitSyncAttemptId = "original-attempt")
        val legacy = linked.copy(id = 9, googleHealthLogName = null, fitbitLogId = 77)
        whenever(logger.getAllMeals()).thenReturn(flowOf(listOf(linked, uncertain, legacy)))
        whenever(logger.getAllSavedMeals()).thenReturn(flowOf(emptyList()))
        val target = mock<NutritionTargetRepository>()
        whenever(target.getAllTargets()).thenReturn(flowOf(emptyList()))
        val preferences = mock<UserPreferencesRepository>()
        whenever(preferences.userPreferences).thenReturn(flowOf(UserPreferences()))
        val contributor = NutritionBackupContributor(logger, target, preferences, mock(), mock(), mock(), RuntimeEnvironment.getApplication())
        val payload = contributor.export(writeContext)
        contributor.import(payload, 6, readContext)
        val restored = org.mockito.kotlin.argumentCaptor<List<LoggedMeal>>()
        verify(logger).replaceAll(restored.capture())
        org.junit.Assert.assertEquals(linked, restored.firstValue[0])
        org.junit.Assert.assertEquals("original-attempt", restored.firstValue[1].googleHealthWriteState)
        org.junit.Assert.assertEquals("operations/pending", restored.firstValue[1].googleHealthOperationName)
        org.junit.Assert.assertNotEquals("original-attempt", restored.firstValue[1].fitbitSyncAttemptId)
        org.junit.Assert.assertEquals(legacy, restored.firstValue[2])
        org.junit.Assert.assertFalse(payload.toString().contains("google_account"))
        org.junit.Assert.assertFalse(payload.toString().contains("google_health_uploads"))
    }

    @Test fun malformedGoogleResourceRejectsBackupBeforeAnyFeatureMutation() = runBlocking {
        val logger = mock<MealLogger>()
        val target = mock<NutritionTargetRepository>()
        val preferences = mock<UserPreferencesRepository>()
        val contributor = NutritionBackupContributor(logger, target, preferences, mock(), mock(), mock(), RuntimeEnvironment.getApplication())
        val payload = kotlinx.serialization.json.Json.parseToJsonElement("""{
            "meals":[{"id":7,"foodName":"Meal","imageFileName":null,"timestamp":1234,"nutrients":[],
                "googleHealthLogName":"users/other/dataTypes/steps/dataPoints/one"}],
            "savedMeals":[],"targets":[],"profile":{"weight":"","height":"","age":"","gender":"","activityLevel":"","goal":""}
        }""")
        try { contributor.import(payload, 6, readContext); org.junit.Assert.fail("Invalid resource must reject import") }
        catch (_: IllegalArgumentException) { }
        org.mockito.kotlin.verifyNoInteractions(logger, target, preferences)
    }

}
