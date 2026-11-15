package com.mrperfectlyfine.petu.feature.nutrition.ui.settings

import android.os.Looper
import androidx.lifecycle.ViewModelStore
import com.mrperfectlyfine.petu.core.backup.BackupEngine
import com.mrperfectlyfine.petu.core.backup.BackupStateGate
import com.mrperfectlyfine.petu.core.common.AppResult
import com.mrperfectlyfine.petu.core.miniapp.BackupContributor
import com.mrperfectlyfine.petu.core.miniapp.BackupReadContext
import com.mrperfectlyfine.petu.core.miniapp.BackupWriteContext
import com.mrperfectlyfine.petu.feature.nutrition.data.model.NutritionTarget
import com.mrperfectlyfine.petu.feature.nutrition.domain.repository.NutritionTargetRepository
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import org.junit.After
import org.junit.Assert.*
import org.mockito.kotlin.mock
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], manifest = Config.NONE)
class NutritionBackupCommandTest {
    private val store = ViewModelStore()
    private val gate = BackupStateGate(RuntimeEnvironment.getApplication())
    private val allowWrites = CompletableDeferred<Unit>()
    private val rows = MutableStateFlow(listOf(NutritionTarget("Calories", 2400.0)))
    private val repository = object : NutritionTargetRepository {
        override fun getAllTargets() = rows
        override suspend fun saveTargets(targets: List<NutritionTarget>) = gate.withStableState {
            rows.value = (rows.value + targets).associateBy { it.name }.values.toList()
        }
        override suspend fun replaceAll(targets: List<NutritionTarget>) {
            allowWrites.await()
            gate.withStableState { rows.value = targets }
        }
    }
    private val model = NutritionTargetsViewModel(repository, mock(), mock(), mock(), gate).also {
        store.put("targets", it)
        shadowOf(Looper.getMainLooper()).idle()
    }

    @After fun close() = store.clear()

    private suspend fun restore(fail: Boolean) {
        val engine = BackupEngine(RuntimeEnvironment.getApplication(), gate)
        val contributor = object : BackupContributor {
            override val domain = "fixture"
            override val version = 1
            override suspend fun export(ctx: BackupWriteContext): JsonElement = JsonPrimitive("before")
            override suspend fun import(payload: JsonElement, payloadVersion: Int, ctx: BackupReadContext) {
                if (fail) error("synthetic restore and rollback failure")
            }
        }
        val archive = ByteArrayOutputStream().also {
            assertTrue(engine.export(it, listOf(contributor), 1) is AppResult.Success)
        }.toByteArray()
        val result = engine.import(ByteArrayInputStream(archive), listOf(contributor))
        assertEquals(fail, result is AppResult.Failure)
    }

    @Test fun queuedManualSaveCannotOverwriteNewlyRestoredGoals() = runBlocking {
        model.saveAllTargets(mapOf("Calories" to "2500"))
        restore(fail = false)
        rows.value = listOf(NutritionTarget("Calories", 2100.0), NutritionTarget("Protein", 80.0))
        allowWrites.complete(Unit)
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(mapOf("Calories" to 2100.0, "Protein" to 80.0), rows.value.associate { it.name to it.targetAmount })
        assertTrue(model.error.value.orEmpty().contains("Review"))
    }

    @Test fun failedRecoveryBlocksQueuedSaveAndLaterExplicitSaveWithoutErasingDraft() = runBlocking {
        val draft = mapOf("Calories" to "2500")
        model.saveAllTargets(draft)
        restore(fail = true)
        allowWrites.complete(Unit)
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue(gate.state.value.recoveryRequired)
        assertEquals(listOf(NutritionTarget("Calories", 2400.0)), rows.value)
        assertNotNull(model.error.value)
        model.saveAllTargets(draft)
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals("2500", draft.getValue("Calories"))
        assertEquals(listOf(NutritionTarget("Calories", 2400.0)), rows.value)
        assertNotNull(model.error.value)
    }
}
