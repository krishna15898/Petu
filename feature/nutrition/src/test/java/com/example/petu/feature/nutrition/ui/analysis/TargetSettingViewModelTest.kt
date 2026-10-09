package com.example.petu.feature.nutrition.ui.analysis

import android.os.Looper
import androidx.lifecycle.ViewModelStore
import com.example.petu.core.ai.task.LlmService
import com.example.petu.core.common.AppError
import com.example.petu.core.common.AppResult
import com.example.petu.feature.nutrition.domain.ai.NutritionTasks
import com.example.petu.feature.nutrition.domain.repository.NutritionTargetRepository
import com.example.petu.feature.nutrition.domain.repository.UserPreferences
import com.example.petu.feature.nutrition.domain.repository.UserPreferencesRepository
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.*
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], manifest = Config.NONE)
class TargetSettingViewModelTest {
    private val store = ViewModelStore()
    private val llm = mock<LlmService>()
    private val targets = mock<NutritionTargetRepository>()
    private val preferences = mock<UserPreferencesRepository> {
        on { userPreferences } doReturn flowOf(UserPreferences())
    }

    @After fun close() = store.clear()

    private fun model() = TargetSettingViewModel(llm, targets, preferences).also {
        store.put("profile", it)
        shadowOf(Looper.getMainLooper()).idle()
    }

    @Test fun incompleteOrInvalidProfileNeverCallsAiOrChangesTargets() {
        val model = model()
        model.calculateTargets()
        assertNotNull(model.uiState.value.error)
        model.onWeightChange("70.5")
        model.onHeightChange("170")
        for (age in listOf("", "0", "-1", "30.5", "abc")) {
            model.onAgeChange(age)
            model.calculateTargets()
            assertEquals(age, model.uiState.value.age)
            assertNotNull(model.uiState.value.error)
        }
        model.onAgeChange("30")
        for (weight in listOf("0", "-1", "NaN", "Infinity", "abc")) {
            model.onWeightChange(weight)
            model.calculateTargets()
            assertNotNull(model.uiState.value.error)
        }
        shadowOf(Looper.getMainLooper()).idle()
        verifyNoInteractions(llm, targets)
    }

    @Test fun failedValidRequestRetainsProfileAndRequiresAnotherExplicitAttempt() = runBlocking {
        whenever(llm.execute(eq(NutritionTasks.computeTargets), anyOrNull(), any()))
            .thenReturn(AppResult.Failure(AppError.Network(null)))
        val model = model()
        model.onWeightChange("70.5")
        model.onHeightChange("170.5")
        model.onAgeChange("30")
        model.calculateTargets()
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals("70.5", model.uiState.value.weight)
        assertEquals("170.5", model.uiState.value.height)
        assertEquals("30", model.uiState.value.age)
        assertNotNull(model.uiState.value.error)
        assertFalse(model.uiState.value.isLoading)
        verify(llm, times(1)).execute(eq(NutritionTasks.computeTargets), anyOrNull(), any())
        verifyNoInteractions(targets)
        model.calculateTargets()
        shadowOf(Looper.getMainLooper()).idle()
        verify(llm, times(2)).execute(eq(NutritionTasks.computeTargets), anyOrNull(), any())
        Unit
    }
}
