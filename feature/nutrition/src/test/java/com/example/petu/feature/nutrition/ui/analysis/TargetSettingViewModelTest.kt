package com.example.petu.feature.nutrition.ui.analysis

import com.example.petu.core.backup.BackupStateGate
import android.os.Looper
import androidx.lifecycle.ViewModelStore
import com.example.petu.core.ai.task.LlmService
import com.example.petu.core.common.AppError
import com.example.petu.core.common.AppResult
import com.example.petu.core.common.LocalExecutionStage
import com.example.petu.core.common.LocalRuntimeStatus
import com.example.petu.core.common.toUserMessage
import com.example.petu.core.miniapp.BackupWriteContext
import com.example.petu.feature.nutrition.data.model.NutritionTarget
import com.example.petu.feature.nutrition.domain.ai.NutritionTasks
import com.example.petu.feature.nutrition.domain.ai.NutritionTargetsResponse
import com.example.petu.feature.nutrition.domain.model.NutrientDetail
import com.example.petu.feature.nutrition.domain.repository.NutritionTargetRepository
import com.example.petu.feature.nutrition.domain.repository.MealLogger
import com.example.petu.feature.nutrition.domain.repository.UserPreferences
import com.example.petu.feature.nutrition.domain.repository.UserPreferencesRepository
import com.example.petu.feature.nutrition.domain.service.NutritionBackupContributor
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.*
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.double
import java.io.File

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

    private fun model(repository: NutritionTargetRepository = targets) = TargetSettingViewModel(llm, repository, preferences, BackupStateGate(RuntimeEnvironment.getApplication())).also {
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
        val failure = AppError.Llm.LocalExecutionFailure("Gemma 4 E2B", LocalExecutionStage.REQUEST, LocalRuntimeStatus.INTERNAL)
        whenever(llm.execute(eq(NutritionTasks.computeTargets), anyOrNull(), any()))
            .thenReturn(AppResult.Failure(failure))
        val model = model()
        model.onWeightChange("70.5")
        model.onHeightChange("170.5")
        model.onAgeChange("30")
        model.calculateTargets()
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals("70.5", model.uiState.value.weight)
        assertEquals("170.5", model.uiState.value.height)
        assertEquals("30", model.uiState.value.age)
        assertEquals(failure.toUserMessage(), model.uiState.value.error)
        assertFalse(model.uiState.value.isLoading)
        verify(llm, times(1)).execute(eq(NutritionTasks.computeTargets), anyOrNull(), any())
        verifyNoInteractions(targets)
        model.calculateTargets()
        shadowOf(Looper.getMainLooper()).idle()
        verify(llm, times(2)).execute(eq(NutritionTasks.computeTargets), anyOrNull(), any())
        Unit
    }

    @Test fun malformedAiResultsNeverReplaceExistingTargets() = runBlocking {
        val model = model()
        model.onWeightChange("70.5")
        model.onHeightChange("170.5")
        model.onAgeChange("30")
        val calories = NutrientDetail("Calories", 2200.0, "kcal")
        for (result in listOf(
            emptyList(),
            listOf(calories, calories),
            listOf(calories.copy(name = "Unknown nutrient")),
            listOf(calories.copy(amount = -1.0)),
            listOf(calories.copy(amount = Double.NaN)),
            listOf(calories.copy(amount = Double.POSITIVE_INFINITY)),
        )) {
            whenever(llm.execute(eq(NutritionTasks.computeTargets), anyOrNull(), any()))
                .thenReturn(AppResult.Success(NutritionTargetsResponse(result)))
            model.calculateTargets()
            shadowOf(Looper.getMainLooper()).idle()
            assertFalse(model.uiState.value.isLoading)
            assertTrue(model.uiState.value.error!!.contains("Your current targets were kept"))
        }
        verifyNoInteractions(targets)
        Unit
    }

    @Test fun partialResultMergesCurrentOverridesAndExportsThem() = runBlocking {
        val rows = MutableStateFlow(listOf(NutritionTarget("Calories", 2400.0), NutritionTarget("Protein", 75.0)))
        val repository = object : NutritionTargetRepository {
            override fun getAllTargets() = rows
            override suspend fun saveTargets(targets: List<NutritionTarget>) {
                rows.value = (rows.value + targets).associateBy { it.name }.values.toList()
            }
            override suspend fun replaceAll(targets: List<NutritionTarget>) { rows.value = targets }
        }
        val model = model(repository)
        model.onWeightChange("70.5")
        model.onHeightChange("170.5")
        model.onAgeChange("30")
        // A goal added after opening the profile must be kept at the successful commit.
        rows.value += NutritionTarget("Fat", 90.0)
        whenever(llm.execute(eq(NutritionTasks.computeTargets), anyOrNull(), any()))
            .thenReturn(AppResult.Success(NutritionTargetsResponse(listOf(
                NutrientDetail("Calories", 2100.0, "kcal"), NutrientDetail("Sugar", 0.0, "g"),
            ))))
        model.calculateTargets()
        shadowOf(Looper.getMainLooper()).idle()
        val expected = mapOf("Calories" to 2100.0, "Protein" to 75.0, "Fat" to 90.0, "Sugar" to 0.0)
        assertEquals(expected, rows.value.associate { it.name to it.targetAmount })
        assertNull(model.uiState.value.error)
        val navigationResult = withTimeout(1_000) { model.navigationEvent.first() }
        assertEquals(mapOf("Calories" to "2100", "Sugar" to "0"), Json.decodeFromString<Map<String, String>>(navigationResult.targetsJson))

        val meals = mock<MealLogger>()
        whenever(meals.getAllMeals()).thenReturn(flowOf(emptyList()))
        whenever(meals.getAllSavedMeals()).thenReturn(flowOf(emptyList()))
        val contributor = NutritionBackupContributor(meals, repository, preferences, mock(), RuntimeEnvironment.getApplication())
        val payload = contributor.export(object : BackupWriteContext {
            override suspend fun putFile(relativePath: String, source: File) = Unit
        })
        val exported = payload.jsonObject.getValue("targets").jsonArray.associate {
            it.jsonObject.getValue("name").jsonPrimitive.content to it.jsonObject.getValue("targetAmount").jsonPrimitive.double
        }
        assertEquals(expected, exported)
    }
}
