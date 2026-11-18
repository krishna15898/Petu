package com.mrperfectlyfine.petu.ui.settings

import com.mrperfectlyfine.petu.core.ai.provider.ProviderId
import com.mrperfectlyfine.petu.core.ai.catalog.ModelCatalog
import org.junit.Assert.*
import org.junit.Test

class ProviderDropdownTest {
    @Test fun accountSignInIsExcludedWithoutSynthesizingAnApiBillingChoice() {
        val choices = providerDropdownChoices(listOf(ProviderId.GEMINI, ProviderId.OPENAI, ProviderId.CHATGPT, ProviderId.ANTHROPIC, ProviderId.LOCAL))
        assertEquals(listOf(ProviderId.GEMINI, ProviderId.OPENAI, ProviderId.ANTHROPIC, ProviderId.LOCAL), choices)
        assertTrue(providerDropdownChoices(listOf(ProviderId.CHATGPT)).isEmpty())
        assertEquals("ChatGPT", providerDisplayName(ProviderId.OPENAI))
        assertEquals("ChatGPT", providerDisplayName(ProviderId.CHATGPT))
        assertEquals("Gemini", providerDisplayName(ProviderId.GEMINI))
        assertEquals("Claude", providerDisplayName(ProviderId.ANTHROPIC))
    }
    @Test fun localGroupsRetainEveryModelAndSeparatePhotoCapability() {
        val models = ModelCatalog.models.filter { it.provider == ProviderId.LOCAL }
        val groups = localModelGroups(models)
        assertEquals(listOf("Text and picture", "Text only"), groups.map { it.first })
        assertEquals(models.map { it.id }.toSet(), groups.flatMap { it.second }.map { it.id }.toSet())
        assertEquals(models.size, groups.sumOf { it.second.size })
        assertTrue(groups.last().second.none { it.supportsVision })
        assertEquals(listOf("local-gemma4-e2b"), groups.first().second.map { it.id })
        groups.forEach { (_, choices) ->
            assertEquals(choices.map { it.displayName }.sortedBy { it.lowercase() }, choices.map { it.displayName })
        }
        assertEquals(listOf("Text and picture"), localModelGroups(groups.first().second).map { it.first })
    }

}
