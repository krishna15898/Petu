package com.mrperfectlyfine.petu.ui.settings

import com.mrperfectlyfine.petu.core.ai.keys.ApiKeyStore
import com.mrperfectlyfine.petu.core.ai.provider.ProviderId
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.*
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], manifest = Config.NONE, application = android.app.Application::class)
class AiProviderKeysViewModelTest {
    @Test fun savingAnotherProviderDoesNotPinUnchangedBuiltInKeys() {
        val keys = mock<ApiKeyStore>()
        whenever(keys.getKey(ProviderId.OPENAI)).thenReturn("synthetic-build-openai")
        whenever(keys.getKey(ProviderId.GEMINI)).thenReturn("synthetic-build-gemini")
        val vm = AiProviderKeysViewModel(keys)
        vm.onGeminiKeyChange(" synthetic-new-gemini ")
        vm.save()
        verify(keys).setKey(ProviderId.GEMINI, "synthetic-new-gemini")
        verify(keys, never()).setKey(eq(ProviderId.OPENAI), any())
    }

    @Test fun repeatedSaveAndBlankInputPreserveTheExistingOverride() {
        val keys = mock<ApiKeyStore>()
        whenever(keys.getKey(ProviderId.OPENAI)).thenReturn("synthetic-old")
        val vm = AiProviderKeysViewModel(keys)
        vm.onOpenAiKeyChange(" synthetic-new ")
        whenever(keys.getKey(ProviderId.OPENAI)).thenReturn("synthetic-new")
        vm.save()
        vm.save()
        vm.onOpenAiKeyChange("  ")
        vm.save()
        verify(keys, times(1)).setKey(ProviderId.OPENAI, "synthetic-new")
        verify(keys, never()).clearUserOverride(any())
    }
}
