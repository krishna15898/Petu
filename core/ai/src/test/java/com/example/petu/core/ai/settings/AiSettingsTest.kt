package com.example.petu.core.ai.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.mutablePreferencesOf
import androidx.datastore.preferences.core.stringPreferencesKey
import com.example.petu.core.ai.catalog.ModelCatalog
import com.example.petu.core.datastore.DataStoreFactory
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

private class AtomicPreferencesStore(initial: Preferences = emptyPreferences()) : DataStore<Preferences> {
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
}
