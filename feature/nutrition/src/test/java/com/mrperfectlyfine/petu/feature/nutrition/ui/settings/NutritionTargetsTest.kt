package com.mrperfectlyfine.petu.feature.nutrition.ui.settings

import com.mrperfectlyfine.petu.core.backup.BackupStateGate
import android.os.Looper
import androidx.lifecycle.ViewModelStore
import com.mrperfectlyfine.petu.core.miniapp.BackupReadContext
import com.mrperfectlyfine.petu.core.miniapp.BackupWriteContext
import com.mrperfectlyfine.petu.feature.nutrition.data.model.NutritionTarget
import com.mrperfectlyfine.petu.feature.nutrition.domain.repository.MealLogger
import com.mrperfectlyfine.petu.feature.nutrition.domain.repository.NutritionTargetRepository
import com.mrperfectlyfine.petu.feature.nutrition.domain.repository.UserPreferences
import com.mrperfectlyfine.petu.feature.nutrition.domain.repository.UserPreferencesRepository
import com.mrperfectlyfine.petu.feature.nutrition.domain.service.NutritionBackupContributor
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], manifest = Config.NONE)
class NutritionTargetsTest {
    private val store = ViewModelStore()
    private val initial = listOf(NutritionTarget("Calories", 2400.0), NutritionTarget("Protein", 50.0))
    private val targets = InMemoryTargets(initial)
    private val model = NutritionTargetsViewModel(targets, mock(), mock(), mock(), BackupStateGate(RuntimeEnvironment.getApplication())).also {
        store.put("targets", it)
        shadowOf(Looper.getMainLooper()).idle()
    }

    @After fun close() = store.clear()

    @Test fun malformedAmountCannotPartiallySaveOtherEdits() {
        model.saveAllTargets(mapOf("Calories" to "2500", "Protein" to "1..2"))
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(initial, targets.rows.value)
        assertNotNull(model.error.value)
    }

    @Test fun clearedCustomTargetStaysClearedAfterBackupRestore() = runBlocking {
        model.saveAllTargets(mapOf("Calories" to "", "Protein" to "75.5"))
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(listOf(NutritionTarget("Protein", 75.5)), targets.rows.value)

        val meals = mock<MealLogger>()
        whenever(meals.getAllMeals()).thenReturn(flowOf(emptyList()))
        whenever(meals.getAllSavedMeals()).thenReturn(flowOf(emptyList()))
        val preferences = mock<UserPreferencesRepository>()
        whenever(preferences.userPreferences).thenReturn(flowOf(UserPreferences()))
        val contributor = NutritionBackupContributor(meals, targets, preferences, mock(), mock(), mock(), RuntimeEnvironment.getApplication())
        val payload = contributor.export(object : BackupWriteContext {
            override suspend fun putFile(relativePath: String, source: File) = Unit
        })
        targets.replaceAll(initial)
        contributor.import(payload, contributor.version, object : BackupReadContext {
            override suspend fun getFile(relativePath: String): File? = null
        })
        assertEquals(listOf(NutritionTarget("Protein", 75.5)), targets.rows.value)
    }

    @Test fun clearingEveryTargetRemovesEveryCustomGoal() {
        model.saveAllTargets(mapOf("Calories" to " ", "Protein" to ""))
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue(targets.rows.value.isEmpty())
        assertNull(model.error.value)
    }

    @Test fun delayedTargetLoadCannotReplaceUnseenSavedGoals() {
        val emission = MutableStateFlow<List<NutritionTarget>?>(null)
        val delayed = object : NutritionTargetRepository {
            var replaced = false
            override fun getAllTargets() = emission.filterNotNull()
            override suspend fun saveTargets(targets: List<NutritionTarget>) = Unit
            override suspend fun replaceAll(targets: List<NutritionTarget>) { replaced = true }
        }
        val loadingModel = NutritionTargetsViewModel(delayed, mock(), mock(), mock(), BackupStateGate(RuntimeEnvironment.getApplication())).also { store.put("loading", it) }
        shadowOf(Looper.getMainLooper()).idle()
        assertNull(loadingModel.targets.value)
        loadingModel.saveAllTargets(emptyMap())
        shadowOf(Looper.getMainLooper()).idle()
        assertFalse(delayed.replaced)
        emission.value = initial
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(mapOf("Calories" to "2400", "Protein" to "50"), loadingModel.targets.value)
        loadingModel.saveAllTargets(mapOf("Calories" to "2400", "Protein" to "50"))
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue(delayed.replaced)
    }

    @Test fun returningFromAiSourceEmissionReplacesItsGoalsAndPreservesOtherUnsavedFields() = runBlocking {
        val source = model.targets.value!!
        val draft = source + mapOf("Calories" to "2500", "Protein" to "75", "Sugar" to "1..2")
        // Targets remains in the navigation back stack while TargetSetting saves a partial result.
        targets.saveTargets(listOf(NutritionTarget("Calories", 2100.0), NutritionTarget("Fat", 80.0)))
        shadowOf(Looper.getMainLooper()).idle()
        val merged = mergeNutritionTargetsDraft(draft, source, model.targets.value!!)
        assertEquals("2100", merged["Calories"])
        assertEquals("75", merged["Protein"])
        assertEquals("1..2", merged["Sugar"])
        assertEquals("80", merged["Fat"])
        assertEquals(merged, mergeNutritionTargetsDraft(merged, model.targets.value!!, model.targets.value!!))
        model.saveAllTargets(merged)
        shadowOf(Looper.getMainLooper()).idle()
        assertNotNull(model.error.value) // The unrelated invalid draft survives and still blocks Save.
        assertEquals(2100.0, targets.rows.value.single { it.name == "Calories" }.targetAmount, 0.0)
        assertEquals(50.0, targets.rows.value.single { it.name == "Protein" }.targetAmount, 0.0)
    }

    @Test fun returnedAiGoalReplacesItsDraftEvenWhenSavedAmountDidNotChange() {
        val draft = mapOf("Calories" to "2500", "Protein" to "75", "Sugar" to "1..2")
        val result = applyReturnedTargetsDraft(draft, mapOf("Calories" to "2400", "Fat" to "80"))
        assertEquals(mapOf("Calories" to "2400", "Protein" to "75", "Sugar" to "1..2", "Fat" to "80"), result)
    }

    private class InMemoryTargets(initial: List<NutritionTarget>) : NutritionTargetRepository {
        val rows = MutableStateFlow(initial)
        override fun getAllTargets() = rows
        override suspend fun saveTargets(targets: List<NutritionTarget>) {
            rows.value = (rows.value + targets).associateBy { it.name }.values.toList()
        }
        override suspend fun replaceAll(targets: List<NutritionTarget>) { rows.value = targets }
    }
}
