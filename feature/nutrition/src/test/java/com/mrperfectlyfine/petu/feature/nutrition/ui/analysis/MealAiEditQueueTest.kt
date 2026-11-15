package com.mrperfectlyfine.petu.feature.nutrition.ui.analysis

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModelStore
import com.mrperfectlyfine.petu.core.ai.catalog.ModelCatalog
import com.mrperfectlyfine.petu.core.ai.task.LlmRouter
import com.mrperfectlyfine.petu.core.ai.task.LlmService
import com.mrperfectlyfine.petu.core.backup.BackupStateGate
import com.mrperfectlyfine.petu.feature.nutrition.data.dto.ParsedNutritionResponse
import com.mrperfectlyfine.petu.feature.nutrition.data.model.LoggedMeal
import com.mrperfectlyfine.petu.feature.nutrition.domain.ai.NutritionTasks
import com.mrperfectlyfine.petu.feature.nutrition.domain.async.NutritionLocalAnalysisScheduler
import com.mrperfectlyfine.petu.feature.nutrition.domain.model.NutrientDetail
import com.mrperfectlyfine.petu.feature.nutrition.domain.repository.MealLogger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.*
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], manifest = Config.NONE)
class MealAiEditQueueTest {
    private val models = ViewModelStore()
    @Before fun prepare() { Dispatchers.setMain(UnconfinedTestDispatcher()) }
    @After fun close() { models.clear(); Dispatchers.resetMain() }

    @Test fun instructionIsDurableBeforeReturningToDailyAndNeverRunsFromTheScreen() = runTest {
        val original = LoggedMeal(7, "Two eggs", "meal.jpg", 1234,
            listOf(NutrientDetail("Calories", 150.0, "kcal")), googleHealthLogName = "users/test-user/dataTypes/nutrition-log/dataPoints/88")
        var stored = original
        val meals = mock<MealLogger>()
        whenever(meals.getMealById(7)).thenAnswer { stored }
        whenever(meals.updateMeal(any())).thenAnswer { stored = it.getArgument(0); Unit }
        val queue = mock<NutritionLocalAnalysisScheduler>()
        whenever(queue.newJobId()).thenReturn("edit-job")
        val router = mock<LlmRouter>()
        whenever(router.resolve(NutritionTasks.editWithAi)).thenReturn(ModelCatalog.find("local-gemma4-e2b")!!)
        val service = mock<LlmService>()
        val vm = AnalysisViewModel(service, meals, mock(), mock(), BackupStateGate(RuntimeEnvironment.getApplication()),
            SavedStateHandle(), mock(), queue, router)
        models.put("editor", vm)
        vm.loadLoggedMealById(7)
        vm.editWithAi("Only one egg", ParsedNutritionResponse("Two eggs with toast", original.nutrients))
        assertEquals(Unit, vm.navigationEvent.first())
        assertEquals("PENDING", stored.analysisStatus)
        assertEquals("Only one egg", stored.analysisEditInstruction)
        assertTrue(stored.analysisInputText!!.contains("Two eggs with toast"))
        assertEquals(original.nutrients, stored.nutrients)
        assertEquals(original.timestamp, stored.timestamp)
        assertEquals(original.googleHealthLogName, stored.googleHealthLogName)
        assertEquals(original.imageFileName, stored.imageFileName)
        inOrder(meals, queue) { verify(meals).updateMeal(stored); verify(queue).enqueue(7, "edit-job") }
        verifyNoInteractions(service)
        models.clear()
        assertEquals("Only one egg", stored.analysisEditInstruction)
    }
    @Test fun manualEditPersistsItsSyncHandleBeforeCallingGoogleHealth() = runTest {
        val original = LoggedMeal(7, "One egg", null, 1234,
            listOf(NutrientDetail("Calories", 75.0, "kcal")), googleHealthLogName = "users/test-user/dataTypes/nutrition-log/dataPoints/88")
        var stored = original
        val meals = mock<MealLogger>()
        whenever(meals.getMealById(7)).thenAnswer { stored }
        whenever(meals.updateMeal(any())).thenAnswer { stored = it.getArgument(0); Unit }
        val fitbit = mock<com.mrperfectlyfine.petu.feature.nutrition.domain.service.GoogleHealthLogService>()
        val admitted = kotlinx.coroutines.CompletableDeferred<LoggedMeal>()
        doSuspendableAnswer { invocation ->
            admitted.complete(invocation.getArgument(0))
            kotlinx.coroutines.awaitCancellation()
        }.whenever(fitbit).logMealToGoogleHealthIfConnected(any(), eq(false))
        val llm = mock<LlmService>()
        val vm = AnalysisViewModel(llm, meals, mock(), fitbit, BackupStateGate(RuntimeEnvironment.getApplication()),
            SavedStateHandle(), mock(), mock(), mock())
        models.put("manual-editor", vm)
        vm.loadLoggedMealById(7)
        vm.updateMeal(ParsedNutritionResponse("Two eggs", listOf(NutrientDetail("Calories", 150.0, "kcal"))))
        val sent = admitted.await()
        assertEquals(stored, sent)
        assertEquals("Two eggs", stored.foodName)
        assertEquals(com.mrperfectlyfine.petu.feature.nutrition.domain.service.GoogleHealthLogService.PENDING_MESSAGE, stored.fitbitSyncError)
        assertNotNull(stored.fitbitSyncAttemptId)
        models.clear()
        assertEquals(sent, stored) // Cancellation does not lose the durable retry.
        verifyNoInteractions(llm)
    }

    @Test fun rejectedEditorSyncKeepsLocalSuccessAndSavedEditAndNavigation() = runTest {
        val original = LoggedMeal(7, "One egg", null, 1234,
            listOf(NutrientDetail("Calories", 75.0, "kcal")), googleHealthLogName = "users/test-user/dataTypes/nutrition-log/dataPoints/88")
        var stored = original
        val meals = mock<MealLogger>()
        whenever(meals.getMealById(7)).thenAnswer { stored }
        whenever(meals.updateMeal(any())).thenAnswer { stored = it.getArgument(0); Unit }
        val fitbit = mock<com.mrperfectlyfine.petu.feature.nutrition.domain.service.GoogleHealthLogService>()
        whenever(fitbit.activeAttempts).thenReturn(kotlinx.coroutines.flow.MutableStateFlow(emptySet()))
        doSuspendableAnswer { invocation ->
            meals.updateMeal(invocation.getArgument<LoggedMeal>(0).copy(
                fitbitSyncError = com.mrperfectlyfine.petu.feature.nutrition.domain.service.GoogleHealthLogService.FAILURE_MESSAGE))
            Unit
        }.whenever(fitbit).logMealToGoogleHealthIfConnected(any(), eq(false))
        val llm = mock<LlmService>()
        val vm = AnalysisViewModel(llm, meals, mock(), fitbit, BackupStateGate(RuntimeEnvironment.getApplication()),
            SavedStateHandle(), mock(), mock(), mock())
        models.put("editor-outcome", vm); vm.loadLoggedMealById(7)
        val feedback = kotlinx.coroutines.CoroutineScope(coroutineContext).async { vm.feedbackEvent.first() }
        val navigation = kotlinx.coroutines.CoroutineScope(coroutineContext).async { vm.navigationEvent.first() }
        vm.updateMeal(ParsedNutritionResponse("Two eggs", listOf(NutrientDetail("Calories", 150.0, "kcal"))))
        assertEquals("Meal updated", feedback.await())
        assertEquals(Unit, navigation.await())
        assertEquals("Two eggs", stored.foodName)
        assertEquals(150.0, stored.nutrients.single().amount, 0.0)
        assertEquals(com.mrperfectlyfine.petu.feature.nutrition.domain.service.GoogleHealthLogService.FAILURE_MESSAGE, stored.fitbitSyncError)
        assertNotNull(stored.fitbitSyncAttemptId)
        verifyNoInteractions(llm)
    }

}
