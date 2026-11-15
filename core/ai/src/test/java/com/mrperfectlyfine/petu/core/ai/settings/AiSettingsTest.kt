package com.mrperfectlyfine.petu.core.ai.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.mutablePreferencesOf
import androidx.datastore.preferences.core.stringPreferencesKey
import com.mrperfectlyfine.petu.core.ai.catalog.ModelCatalog
import com.mrperfectlyfine.petu.core.datastore.DataStoreFactory
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.junit.Assert.assertEquals
import org.junit.Test
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever

internal class AtomicPreferencesStore(initial: Preferences = emptyPreferences()) : DataStore<Preferences> {
    private val lock = Mutex()
    private val state = MutableStateFlow(initial)
    override val data = state
    override suspend fun updateData(transform: suspend (Preferences) -> Preferences): Preferences = lock.withLock {
        transform(state.value).also { state.value = it }
    }
}

class AiSettingsTest {
    private fun settings(ai: DataStore<Preferences>, legacy: DataStore<Preferences>): AiSettings {
        val factory = mock<DataStoreFactory>()
        whenever(factory.forFeature("ai")).thenReturn(ai)
        whenever(factory.forFeature("settings")).thenReturn(legacy)
        return AiSettings(factory)
    }

    @Test fun `new install without an earlier choice seeds the catalog default`() = runBlocking {
        val settings = settings(AtomicPreferencesStore(), AtomicPreferencesStore())
        assertEquals(ModelCatalog.default.id, settings.defaultModelId.first())
    }

    @Test fun `unknown legacy selection remains available for explicit replacement`() = runBlocking {
        val unknown = "retired-provider-model"
        val legacy = AtomicPreferencesStore(mutablePreferencesOf(stringPreferencesKey("selected_model_id") to unknown))
        val settings = settings(AtomicPreferencesStore(), legacy)
        assertEquals(unknown, settings.defaultModelId.first())
        assertEquals(unknown, settings.defaultModelId.first())
    }

    @Test fun `initial seeding cannot overwrite an import that wins while legacy storage is read`() = runBlocking {
        val legacyReadStarted = CompletableDeferred<Unit>()
        val releaseLegacyRead = CompletableDeferred<Unit>()
        val legacy = mock<DataStore<Preferences>>()
        whenever(legacy.data).thenReturn(flow {
            legacyReadStarted.complete(Unit)
            releaseLegacyRead.await()
            emit(mutablePreferencesOf(stringPreferencesKey("selected_model_id") to "gemini-3.8-flash"))
        })
        val settings = settings(AtomicPreferencesStore(), legacy)
        val firstSelection = async { settings.defaultModelId.first() }
        legacyReadStarted.await()

        val importedId = "restored-retired-provider-model"
        settings.setDefaultModelId(importedId)
        releaseLegacyRead.complete(Unit)

        assertEquals(importedId, firstSelection.await())
        assertEquals(importedId, settings.defaultModelId.first())
    }
    @Test fun `separate models survive reopening and shared mode preserves individual choices`() = runBlocking {
        val ai = AtomicPreferencesStore()
        val legacy = AtomicPreferencesStore()
        var settings = settings(ai, legacy)
        settings.setDefaultModelId("gpt-6-sol")
        assertEquals(true, settings.modelSelection.first().useSameModelForAll)
        settings.setUseSameModelForAll(false, AiMiniApp.NUTRITION)
        settings.selectModel(AiMiniApp.SPENDS, "local-gemma4-e2b")
        settings.selectModel(AiMiniApp.PERIOD, "local-smollm2-360m")
        settings = settings(ai, legacy)
        assertEquals("gpt-6-sol", settings.modelIdFor(AiMiniApp.NUTRITION).first())
        assertEquals("local-gemma4-e2b", settings.modelIdFor(AiMiniApp.SPENDS).first())
        assertEquals("local-smollm2-360m", settings.modelIdFor(AiMiniApp.PERIOD).first())
        settings.setUseSameModelForAll(true, AiMiniApp.SPENDS)
        AiMiniApp.entries.forEach { assertEquals("local-gemma4-e2b", settings.modelIdFor(it).first()) }
        settings.selectModel(AiMiniApp.NUTRITION, "gemini-3.8-flash")
        AiMiniApp.entries.forEach { assertEquals("gemini-3.8-flash", settings.modelIdFor(it).first()) }
        settings.setUseSameModelForAll(false, AiMiniApp.PERIOD)
        assertEquals("gpt-6-sol", settings.modelIdFor(AiMiniApp.NUTRITION).first())
        assertEquals("local-gemma4-e2b", settings.modelIdFor(AiMiniApp.SPENDS).first())
    }

    @Test fun `restoring an older shared selection clears newer mappings and unknown models are retained`() = runBlocking {
        val settings = settings(AtomicPreferencesStore(), AtomicPreferencesStore())
        val separate = AiModelSelection("gpt-6-sol", false,
            mapOf(AiMiniApp.SPENDS to "retired-local-model"))
        settings.restoreModelSelection(separate)
        assertEquals(separate, settings.modelSelection.first())
        settings.restoreModelSelection(AiModelSelection("restored-retired-model"))
        assertEquals(AiModelSelection("restored-retired-model"), settings.modelSelection.first())
        AiMiniApp.entries.forEach { assertEquals("restored-retired-model", settings.modelIdFor(it).first()) }
    }

}
