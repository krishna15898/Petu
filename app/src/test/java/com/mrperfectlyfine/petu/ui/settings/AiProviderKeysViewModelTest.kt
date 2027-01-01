package com.mrperfectlyfine.petu.ui.settings

import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import com.mrperfectlyfine.petu.core.ai.keys.ApiKeyStore
import com.mrperfectlyfine.petu.core.ai.provider.ProviderId
import org.junit.Assert.assertEquals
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
        vm.geminiKey.setTextAndPlaceCursorAtEnd(" synthetic-new-gemini ")
        vm.save()
        verify(keys).setKey(ProviderId.GEMINI, "synthetic-new-gemini")
        verify(keys, never()).setKey(eq(ProviderId.OPENAI), any())
    }

    @Test fun repeatedSaveAndBlankInputPreserveTheExistingOverride() {
        val keys = mock<ApiKeyStore>()
        whenever(keys.getKey(ProviderId.OPENAI)).thenReturn("synthetic-old")
        val vm = AiProviderKeysViewModel(keys)
        vm.openAiKey.setTextAndPlaceCursorAtEnd(" synthetic-new ")
        whenever(keys.getKey(ProviderId.OPENAI)).thenReturn("synthetic-new")
        vm.save()
        vm.save()
        vm.openAiKey.setTextAndPlaceCursorAtEnd("  ")
        vm.save()
        verify(keys, times(1)).setKey(ProviderId.OPENAI, "synthetic-new")
        verify(keys, never()).clearUserOverride(any())
    }

    @Test fun removingTheKeyDiscardsUndoHistory() {
        val keys = mock<ApiKeyStore>()
        whenever(keys.getKey(ProviderId.OPENAI)).thenReturn("synthetic-saved", null)
        val vm = AiProviderKeysViewModel(keys)
        vm.openAiKey.setTextAndPlaceCursorAtEnd("synthetic-unsaved")

        vm.clearOpenAiOverride()
        vm.openAiKey.undoState.undo()

        verify(keys).clearUserOverride(ProviderId.OPENAI)
        assertEquals("", vm.openAiKey.text.toString())
    }

    @Test fun rejectedEndpointDoesNotWriteCredentialEdits() {
        val keys = mock<ApiKeyStore>()
        val invalidUrl = "http://model.example.test/v1"
        whenever(keys.getOpenAiCompatBaseUrl()).thenReturn("https://model.example.test/v1")
        whenever(keys.setOpenAiCompatBaseUrl(invalidUrl)).thenReturn(false)
        val vm = AiProviderKeysViewModel(keys)
        vm.onOpenAiCompatBaseUrlChange(invalidUrl)
        vm.onOpenAiCompatKeyChange("synthetic-compatible-key")
        vm.geminiKey.setTextAndPlaceCursorAtEnd("synthetic-gemini-key")

        vm.save()

        verify(keys).setOpenAiCompatBaseUrl(invalidUrl)
        verify(keys, never()).setKey(any(), any())
        verify(keys, never()).clearUserOverride(any())
    }
}
