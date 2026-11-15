package com.mrperfectlyfine.petu.feature.nutrition.ui.analysis

import android.os.Looper
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModelStore
import com.mrperfectlyfine.petu.core.backup.BackupStateGate
import com.mrperfectlyfine.petu.feature.nutrition.data.model.LoggedMeal
import com.mrperfectlyfine.petu.feature.nutrition.domain.async.GoogleHealthMealDeletionScheduler
import com.mrperfectlyfine.petu.feature.nutrition.domain.async.NutritionLocalAnalysisScheduler
import com.mrperfectlyfine.petu.feature.nutrition.domain.model.NutrientDetail
import com.mrperfectlyfine.petu.feature.nutrition.domain.repository.MealLogger
import com.mrperfectlyfine.petu.feature.nutrition.domain.service.MealDeletionService
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.*
import org.robolectric.RuntimeEnvironment
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], manifest = Config.NONE)
class GoogleHealthMealDeletionTest {
    private val store = ViewModelStore()
    private val meals = mock<MealLogger>()
    private val analysis = mock<NutritionLocalAnalysisScheduler>()
    private val remote = mock<GoogleHealthMealDeletionScheduler>()
    private val gate = BackupStateGate(RuntimeEnvironment.getApplication())
    private val deletion = MealDeletionService(meals, gate, analysis, remote)
    private val meal = LoggedMeal(id = 9, foodName = "Eggs", imageFileName = null,
        timestamp = 0, nutrients = listOf(NutrientDetail("Calories", 140.0, "kcal")), googleHealthLogName = "users/test-user/dataTypes/nutrition-log/dataPoints/7")

    @After fun close() = store.clear()

    @Test fun editorDeletesAndNavigatesWithoutWaitingForRemoteCompletion() = runBlocking {
        whenever(meals.getMealById(9)).thenReturn(meal)
        val fitbit = mock<com.mrperfectlyfine.petu.feature.nutrition.domain.service.GoogleHealthLogService>()
        val model = AnalysisViewModel(mock(), meals, mock(), fitbit, gate, SavedStateHandle(), deletion, mock(), mock())
        store.put("analysis", model)
        model.loadLoggedMealById(9)
        shadowOf(Looper.getMainLooper()).idle()
        val message = async(start = CoroutineStart.UNDISPATCHED) { model.feedbackEvent.first() }
        val back = async(start = CoroutineStart.UNDISPATCHED) { model.navigateBackEvent.first() }
        model.deleteMeal()
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals("Meal deleted", message.await())
        back.await()
        assertNull(model.uiState.value.error)
        inOrder(meals, analysis, remote) {
            verify(meals).deleteMealById(9)
            verify(analysis).cancel(9, null)
            verify(remote).enqueue("users/test-user/dataTypes/nutrition-log/dataPoints/7")
        }
        verifyNoInteractions(fitbit)
    }

    @Test fun pendingMealInvalidatesRowAndCancelsAnalysisBeforeSchedulingRemoteCleanup() = runBlocking {
        whenever(meals.getMealById(9)).thenReturn(meal.copy(analysisJobId = "pending-job"))
        deletion.delete(9)
        inOrder(meals, analysis, remote) {
            verify(meals).deleteMealById(9)
            verify(analysis).cancel(9, "pending-job")
            verify(remote).enqueue("users/test-user/dataTypes/nutrition-log/dataPoints/7")
        }
    }

    @Test fun unlinkedMealDoesNotScheduleRemoteWork() = runBlocking {
        whenever(meals.getMealById(9)).thenReturn(meal.copy(googleHealthLogName = null))
        deletion.delete(9)
        verify(meals).deleteMealById(9)
        verifyNoInteractions(remote)
    }

    @Test fun failedLocalDeletionDoesNotCancelOrDeleteRemoteMeal() = runBlocking {
        whenever(meals.getMealById(9)).thenReturn(meal)
        whenever(meals.deleteMealById(9)).thenThrow(IllegalStateException("disk full"))
        try { deletion.delete(9); fail("Expected local failure") } catch (_: IllegalStateException) { }
        verifyNoInteractions(analysis, remote)
    }

    @Test fun repeatedDeleteOfAbsentRowDoesNotScheduleAgain() = runBlocking {
        whenever(meals.getMealById(9)).thenReturn(null)
        deletion.delete(9)
        verify(meals, never()).deleteMealById(any())
        verifyNoInteractions(analysis, remote)
    }
}
