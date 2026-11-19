package com.mrperfectlyfine.petu.backup

import com.mrperfectlyfine.petu.core.ai.catalog.ModelCatalog
import com.mrperfectlyfine.petu.core.ai.prompt.AiPromptOverride
import com.mrperfectlyfine.petu.core.ai.prompt.AiPromptStore
import com.mrperfectlyfine.petu.core.ai.provider.ProviderId
import com.mrperfectlyfine.petu.core.ai.settings.AiSettings
import com.mrperfectlyfine.petu.core.ai.settings.AiModelSelection
import com.mrperfectlyfine.petu.core.datastore.profile.LocalProfile
import com.mrperfectlyfine.petu.core.datastore.profile.ProfileStore
import com.mrperfectlyfine.petu.core.designsystem.theme.AccentColor
import com.mrperfectlyfine.petu.data.preferences.ThemeSettings
import com.mrperfectlyfine.petu.data.preferences.HomeLayout
import com.mrperfectlyfine.petu.data.preferences.HomeLayoutSettings
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test
import org.mockito.kotlin.*

class ChatGptSelectionBackupTest {
    @Test fun `shell export import preserves a discovered ChatGPT model without credentials`() = runBlocking {
        val modelId = "chatgpt/future-account-model"
        val sourceAi = mock<AiSettings>()
        whenever(sourceAi.modelSelection).thenReturn(flowOf(AiModelSelection(modelId)))
        val theme = mock<ThemeSettings>()
        whenever(theme.accentColor).thenReturn(flowOf(AccentColor.entries.first()))
        val profile = mock<ProfileStore>()
        whenever(profile.snapshot()).thenReturn(LocalProfile(name = "Test user"))
        val home = mock<HomeLayoutSettings>()
        whenever(home.layout).thenReturn(flowOf(HomeLayout()))
        val customPrompt = AiPromptOverride("nutrition.analyze_text", "Use my serving sizes.", 1)
        val sourcePrompts = mock<AiPromptStore>()
        whenever(sourcePrompts.observe()).thenReturn(flowOf(listOf(customPrompt)))
        val source = ShellBackupContributor(theme, sourceAi, profile, home, sourcePrompts)
        val exported = source.export(mock())
        val archived = Json.parseToJsonElement(exported.toString())
        val restoredAi = mock<AiSettings>()
        val restoredPrompts = mock<AiPromptStore>()
        val restored = ShellBackupContributor(theme, restoredAi, profile, home, restoredPrompts)
        restored.import(archived, source.version, mock())
        verify(restoredAi).restoreModelSelection(AiModelSelection(modelId))
        assertEquals(ProviderId.CHATGPT, ModelCatalog.find(modelId)?.provider)
        val payload = Json.decodeFromString<ShellBackupPayload>(exported.toString())
        assertEquals(modelId, payload.defaultModelId)
        assertEquals(listOf(customPrompt), payload.aiPromptOverrides)
        verify(restoredPrompts).restore(listOf(customPrompt))
        assertFalse(exported.toString().contains("accessToken"))
        assertFalse(exported.toString().contains("refreshToken"))
        assertFalse(exported.toString().contains("backgroundConsent"))
    }
}
