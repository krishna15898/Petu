package com.example.petu.ui.settings

import com.example.petu.core.ai.provider.ProviderId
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
}
