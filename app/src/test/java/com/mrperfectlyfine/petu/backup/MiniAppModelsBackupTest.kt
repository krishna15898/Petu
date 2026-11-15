package com.mrperfectlyfine.petu.backup

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.mrperfectlyfine.petu.core.ai.settings.*
import com.mrperfectlyfine.petu.core.datastore.DataStoreFactory
import com.mrperfectlyfine.petu.core.datastore.profile.LocalProfile
import com.mrperfectlyfine.petu.core.datastore.profile.ProfileStore
import com.mrperfectlyfine.petu.core.designsystem.theme.AccentColor
import com.mrperfectlyfine.petu.data.preferences.ThemeSettings
import java.io.File
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.mockito.kotlin.*

class MiniAppModelsBackupTest {
    @get:Rule val files = TemporaryFolder()
    private val theme = mock<ThemeSettings> { on { accentColor } doReturn flowOf(AccentColor.entries.first()) }
    private val profile = mock<ProfileStore>()
    private val separate = AiModelSelection("gpt-6-sol", false,
        mapOf(AiMiniApp.NUTRITION to "gpt-6-sol", AiMiniApp.SPENDS to "local-gemma4-e2b", AiMiniApp.PERIOD to "future-period-model"))
    private suspend fun useSettings(block: suspend (AiSettings) -> Unit) {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        try {
            val factory = mock<DataStoreFactory>()
            for (name in listOf("ai", "settings")) {
                val data = PreferenceDataStoreFactory.create(scope = scope,
                    produceFile = { File(files.root, "$name.preferences_pb") })
                whenever(factory.forFeature(name)).thenReturn(data)
            }
            block(AiSettings(factory))
        } finally { scope.coroutineContext[Job]!!.cancelAndJoin() }
    }

    @Test fun separateModelsRoundTripThroughShellBackupAndReopenedPreferences() = runBlocking {
        whenever(profile.snapshot()).thenReturn(LocalProfile(name = "Synthetic user"))
        lateinit var payload: JsonElement
        useSettings { settings ->
            settings.restoreModelSelection(separate)
            val backup = ShellBackupContributor(theme, settings, profile)
            payload = Json.parseToJsonElement(backup.export(mock()).toString())
            settings.restoreModelSelection(AiModelSelection("gemini-3.8-flash"))
            backup.import(payload, backup.version, mock())
            assertEquals(separate, settings.modelSelection.first())
        }
        useSettings { settings -> assertEquals(separate, settings.modelSelection.first()) }
        assertFalse(payload.toString().contains("apiKey"))
    }

    @Test fun olderArchivesClearNewerMappingsAndMalformedMappingsWriteNothing() = runBlocking {
        useSettings { settings ->
            val backup = ShellBackupContributor(theme, settings, profile)
            for (version in 1..3) {
                settings.restoreModelSelection(separate)
                backup.import(Json.parseToJsonElement("""{"defaultModelId":"old-unavailable-model","accentColor":"${AccentColor.entries.first().name}"}"""), version, mock())
                assertEquals(AiModelSelection("old-unavailable-model"), settings.modelSelection.first())
            }
            settings.restoreModelSelection(separate)
            clearInvocations(theme, profile)
            for (mapping in listOf("\"unknown-app\":\"gpt-6-sol\"", "\"finance\":\" \"")) {
                val error = runCatching {
                    backup.import(Json.parseToJsonElement("""{"defaultModelId":"gpt-6-sol","accentColor":"${AccentColor.entries.first().name}","useSameModelForAll":false,"miniAppModelIds":{$mapping}}"""), 4, mock())
                }.exceptionOrNull()
                assertTrue(error is IllegalArgumentException)
                assertEquals(separate, settings.modelSelection.first())
            }
            verifyNoInteractions(theme, profile)
        }
    }
}
