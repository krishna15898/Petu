package com.example.petu.feature.nutrition.ui.settings

import android.os.Looper
import androidx.lifecycle.ViewModelStore
import com.example.petu.core.miniapp.BackupReadContext
import com.example.petu.core.miniapp.BackupWriteContext
import com.example.petu.feature.nutrition.data.model.NutritionTarget
import com.example.petu.feature.nutrition.domain.repository.MealLogger
import com.example.petu.feature.nutrition.domain.repository.NutritionTargetRepository
import com.example.petu.feature.nutrition.domain.repository.UserPreferences
import com.example.petu.feature.nutrition.domain.repository.UserPreferencesRepository
import com.example.petu.feature.nutrition.domain.service.NutritionBackupContributor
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
    private val model = NutritionTargetsViewModel(targets).also {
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
        val contributor = NutritionBackupContributor(meals, targets, preferences, mock(), RuntimeEnvironment.getApplication())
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
        val loadingModel = NutritionTargetsViewModel(delayed).also { store.put("loading", it) }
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

    private class InMemoryTargets(initial: List<NutritionTarget>) : NutritionTargetRepository {
        val rows = MutableStateFlow(initial)
        override fun getAllTargets() = rows
        override suspend fun saveTargets(targets: List<NutritionTarget>) {
            rows.value = (rows.value + targets).associateBy { it.name }.values.toList()
        }
        override suspend fun replaceAll(targets: List<NutritionTarget>) { rows.value = targets }
    }
}
