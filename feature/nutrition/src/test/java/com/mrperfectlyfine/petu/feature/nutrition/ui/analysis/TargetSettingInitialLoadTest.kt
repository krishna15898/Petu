package com.mrperfectlyfine.petu.feature.nutrition.ui.analysis

import android.os.Looper
import androidx.lifecycle.ViewModelStore
import com.mrperfectlyfine.petu.core.ai.task.LlmService
import com.mrperfectlyfine.petu.core.backup.BackupStateGate
import com.mrperfectlyfine.petu.core.common.AppError
import com.mrperfectlyfine.petu.core.common.AppResult
import com.mrperfectlyfine.petu.feature.nutrition.domain.ai.NutritionTasks
import com.mrperfectlyfine.petu.feature.nutrition.domain.repository.NutritionTargetRepository
import com.mrperfectlyfine.petu.feature.nutrition.domain.repository.UserPreferences
import com.mrperfectlyfine.petu.feature.nutrition.domain.repository.UserPreferencesRepository
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.flow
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], manifest = Config.NONE)
class TargetSettingInitialLoadTest {
    private val store = ViewModelStore()
    private val saved = UserPreferences("72", "170.5", "30", "Female", "Lightly active", "Lose weight")
    private val firstRead = CompletableDeferred<UserPreferences>()
    private val writes = mutableListOf<UserPreferences>()
    private var persisted = saved
    private var failInitialRead = false
    private var reads = 0
    private val preferences = object : UserPreferencesRepository {
        override val userPreferences = flow {
            reads++
            if (failInitialRead && reads == 1) throw IOException("Synthetic initial read failure")
            emit(firstRead.await())
        }
        override suspend fun updateTargetSettingInfo(weight: String, height: String, age: String,
            gender: String, activityLevel: String, goal: String) {
            persisted = UserPreferences(weight, height, age, gender, activityLevel, goal)
            writes.add(persisted)
        }
    }
    private val jobs = mock<com.mrperfectlyfine.petu.feature.nutrition.domain.async.NutritionTargetJobs>()
    private val scheduler = mock<com.mrperfectlyfine.petu.feature.nutrition.domain.async.NutritionTargetScheduler>()
    private val policy = mock<com.mrperfectlyfine.petu.core.ai.task.LocalAiExecutionPolicy>()

    private fun model() = TargetSettingViewModel(jobs, scheduler, policy, preferences,
        BackupStateGate(RuntimeEnvironment.getApplication())).also {
        store.put("delayed-profile", it)
        shadowOf(Looper.getMainLooper()).idle()
    }

    @After fun close() = store.clear()

    @Test fun `edits and calculation before initial preferences cannot overwrite unseen saved fields`() = runBlocking {
        val model = model()
        assertFalse(model.uiState.value.profileLoaded)
        assertTrue(model.uiState.value.isProfileLoading)
        model.onWeightChange("80.5")
        model.onHeightChange("180")
        model.onAgeChange("40")
        model.onGenderChange("Male")
        model.onActivityLevelChange("Extra active")
        model.onGoalChange("Gain weight")
        model.calculateTargets()
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue("No incomplete whole-profile write is allowed before the first read", writes.isEmpty())
        assertEquals(saved, persisted)
        assertEquals("", model.uiState.value.weight)
        verifyNoInteractions(jobs, scheduler, policy)

        firstRead.complete(saved)
        shadowOf(Looper.getMainLooper()).idle()
        assertLoaded(model.uiState.value)
        model.onWeightChange("80.5")
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(listOf(saved.copy(weight = "80.5")), writes)
        assertEquals(saved.copy(weight = "80.5"), persisted)
        verifyNoInteractions(jobs, scheduler, policy)
    }

    @Test fun `failed initial read retains profile and only explicit Retry starts another load`() {
        failInitialRead = true
        val model = model()
        assertFalse(model.uiState.value.profileLoaded)
        assertFalse(model.uiState.value.isProfileLoading)
        assertNotNull(model.uiState.value.error)
        assertEquals(1, reads)
        model.onWeightChange("80.5")
        model.onHeightChange("180")
        model.onAgeChange("40")
        model.calculateTargets()
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(1, reads)
        assertTrue(writes.isEmpty())
        assertEquals(saved, persisted)
        verifyNoInteractions(jobs, scheduler, policy)

        model.retryProfileLoad()
        model.retryProfileLoad()
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(2, reads)
        assertTrue(model.uiState.value.isProfileLoading)
        firstRead.complete(saved)
        shadowOf(Looper.getMainLooper()).idle()
        assertLoaded(model.uiState.value)
        assertTrue(writes.isEmpty())
        assertEquals(saved, persisted)
    }

    private fun assertLoaded(state: TargetSettingUiState) {
        assertTrue(state.profileLoaded)
        assertFalse(state.isProfileLoading)
        assertNull(state.error)
        assertEquals(saved.weight, state.weight)
        assertEquals(saved.height, state.height)
        assertEquals(saved.age, state.age)
        assertEquals(saved.gender, state.gender)
        assertEquals(saved.activityLevel, state.activityLevel)
        assertEquals(saved.goal, state.goal)
    }
}
