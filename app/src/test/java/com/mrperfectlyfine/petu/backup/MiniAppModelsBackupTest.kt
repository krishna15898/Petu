package com.mrperfectlyfine.petu.backup

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.mrperfectlyfine.petu.core.ai.prompt.AiPromptStore
import com.mrperfectlyfine.petu.core.ai.settings.*
import com.mrperfectlyfine.petu.core.datastore.DataStoreFactory
import com.mrperfectlyfine.petu.core.datastore.profile.LocalProfile
import com.mrperfectlyfine.petu.core.datastore.profile.ProfileStore
import com.mrperfectlyfine.petu.core.designsystem.theme.AccentColor
import com.mrperfectlyfine.petu.core.miniapp.DashboardWidgetSize
import com.mrperfectlyfine.petu.data.preferences.HomeLayout
import com.mrperfectlyfine.petu.data.preferences.HomeLayoutSettings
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
    private val prompts = mock<AiPromptStore> { on { observe() } doReturn flowOf(emptyList()) }
    private val separate = AiModelSelection("gpt-6-sol", false,
        mapOf(AiMiniApp.NUTRITION to "gpt-6-sol", AiMiniApp.SPENDS to "local-gemma4-e2b", AiMiniApp.PERIOD to "future-period-model"))
    private val customHome = HomeLayout(
        widgetOrder = listOf("finance", "nutrition", "period"),
        hiddenWidgets = setOf("period"),
        widgetSizes = mapOf("finance" to DashboardWidgetSize.EXPANDED),
        shortcutOrder = listOf("period", "finance", "nutrition"),
    )

    private suspend fun useSettings(block: suspend (AiSettings, HomeLayoutSettings) -> Unit) {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        try {
            val factory = mock<DataStoreFactory>()
            for (name in listOf("ai", "settings", "home")) {
                val data = PreferenceDataStoreFactory.create(scope = scope,
                    produceFile = { File(files.root, "$name.preferences_pb") })
                whenever(factory.forFeature(name)).thenReturn(data)
            }
            block(AiSettings(factory), HomeLayoutSettings(factory.forFeature("home")))
        } finally { scope.coroutineContext[Job]!!.cancelAndJoin() }
    }

    @Test fun separateModelsRoundTripThroughShellBackupAndReopenedPreferences() = runBlocking {
        whenever(profile.snapshot()).thenReturn(LocalProfile(name = "Synthetic user"))
        lateinit var payload: JsonElement
        useSettings { settings, home ->
            settings.restoreModelSelection(separate)
            val backup = ShellBackupContributor(theme, settings, profile, home, prompts)
            home.restore(customHome)
            payload = Json.parseToJsonElement(backup.export(mock()).toString())
            settings.restoreModelSelection(AiModelSelection("gemini-3.8-flash"))
            home.restore(HomeLayout())
            backup.import(payload, backup.version, mock())
            assertEquals(separate, settings.modelSelection.first())
        }
        useSettings { settings, home ->
            assertEquals(separate, settings.modelSelection.first())
            assertEquals(customHome, home.layout.first())
        }
        assertFalse(payload.toString().contains("apiKey"))
    }

    @Test fun olderArchivesClearNewerMappingsAndMalformedMappingsWriteNothing() = runBlocking {
        useSettings { settings, home ->
            val backup = ShellBackupContributor(theme, settings, profile, home, prompts)
            for (version in 1..5) {
                home.restore(customHome)
                settings.restoreModelSelection(separate)
                backup.import(Json.parseToJsonElement("""{"defaultModelId":"old-unavailable-model","accentColor":"${AccentColor.entries.first().name}"}"""), version, mock())
                assertEquals(AiModelSelection("old-unavailable-model"), settings.modelSelection.first())
                assertEquals(HomeLayout(), home.layout.first())
            }
            verify(prompts, times(5)).restore(emptyList())
            settings.restoreModelSelection(separate)
            clearInvocations(theme, profile, prompts)
            for (mapping in listOf("\"unknown-app\":\"gpt-6-sol\"", "\"finance\":\" \"")) {
                val error = runCatching {
                    backup.import(Json.parseToJsonElement("""{"defaultModelId":"gpt-6-sol","accentColor":"${AccentColor.entries.first().name}","useSameModelForAll":false,"miniAppModelIds":{$mapping}}"""), 4, mock())
                }.exceptionOrNull()
                assertTrue(error is IllegalArgumentException)
                assertEquals(separate, settings.modelSelection.first())
            }
            verifyNoInteractions(theme, profile, prompts)
        }
    }
}
