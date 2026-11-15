package com.mrperfectlyfine.petu.feature.nutrition.ui.analysis

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModelStore
import com.mrperfectlyfine.petu.core.backup.BackupStateGate
import com.mrperfectlyfine.petu.feature.nutrition.data.dto.ParsedNutritionResponse
import com.mrperfectlyfine.petu.feature.nutrition.data.model.LoggedMeal
import com.mrperfectlyfine.petu.feature.nutrition.domain.model.NutrientDetail
import com.mrperfectlyfine.petu.feature.nutrition.domain.repository.MealLogger
import com.mrperfectlyfine.petu.feature.nutrition.domain.service.GoogleHealthLogService
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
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
class MealSaveAdmissionTest {
    private val models = ViewModelStore()
    private val meals = mock<MealLogger>()
    private val fitbit = mock<GoogleHealthLogService>()
    private val response = ParsedNutritionResponse("Rice bowl", listOf(NutrientDetail("Calories", 420.0, "kcal")))
    private val existing = LoggedMeal(7, response.foodName, null, 1234, response.nutrients)

    @Before fun prepare() { Dispatchers.setMain(UnconfinedTestDispatcher()) }
    @After fun close() { models.clear(); Dispatchers.resetMain() }

    private fun model() = AnalysisViewModel(mock(), meals, mock(), fitbit,
        BackupStateGate(RuntimeEnvironment.getApplication()), SavedStateHandle(), mock(), mock(), mock())
        .also { models.put("analysis", it) }

    @Test fun repeatedSaveWhileGoogleHealthIsSlowCreatesOneMealAndOneUpload() = blockedSync(existingMeal = false)
    @Test fun repeatedUpdateWhileGoogleHealthIsSlowCommitsAndUploadsOnlyOnce() = blockedSync(existingMeal = true)

    private fun blockedSync(existingMeal: Boolean) = runTest {
        whenever(fitbit.isConnected()).thenReturn(true)
        whenever(meals.logMeal(any())).thenReturn(41L)
        whenever(meals.getMealById(7)).thenReturn(existing)
        val reachedSync = CompletableDeferred<Unit>()
        val releaseSync = CompletableDeferred<Unit>()
        doSuspendableAnswer {
            reachedSync.complete(Unit)
            releaseSync.await()
        }.whenever(fitbit).logMealToGoogleHealthIfConnected(any(), eq(false))
        val vm = model()
        if (existingMeal) vm.loadLoggedMealById(7)
        val messages = mutableListOf<String>()
        val navigations = mutableListOf<Unit>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.feedbackEvent.toList(messages) }
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.navigationEvent.toList(navigations) }

        fun save() { if (existingMeal) vm.updateMeal(response) else vm.saveMeal(response) }
        save()
        reachedSync.await()
        assertTrue(vm.uiState.value.isSavingMeal)
        save()
        verify(meals, times(if (existingMeal) 0 else 1)).logMeal(any())
        verify(meals, times(if (existingMeal) 1 else 0)).updateMeal(any())
        verify(fitbit, times(1)).logMealToGoogleHealthIfConnected(any(), eq(false))
        assertTrue(navigations.isEmpty())

        releaseSync.complete(Unit)
        assertFalse(vm.uiState.value.isSavingMeal)
        assertEquals(listOf(if (existingMeal) "Meal updated" else "Meal saved"), messages)
        assertEquals(1, navigations.size)
    }

    @Test fun failedLocalWriteRetainsErrorAndAllowsOneExplicitSaveAgain() = runTest {
        whenever(fitbit.isConnected()).thenReturn(false)
        var fail = true
        doSuspendableAnswer {
            if (fail) throw java.io.IOException("synthetic full storage")
            41L
        }.whenever(meals).logMeal(any())
        val vm = model()
        val navigations = mutableListOf<Unit>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.feedbackEvent.toList() }
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.navigationEvent.toList(navigations) }
        vm.saveMeal(response)
        assertFalse(vm.uiState.value.isSavingMeal)
        assertNotNull(vm.uiState.value.error)
        assertTrue(navigations.isEmpty())
        verify(fitbit, never()).logMealToGoogleHealthIfConnected(any(), eq(false))

        fail = false
        vm.saveMeal(response)
        assertFalse(vm.uiState.value.isSavingMeal)
        assertNull(vm.uiState.value.error)
        assertEquals(1, navigations.size)
        verify(meals, times(2)).logMeal(any())
    }
}
