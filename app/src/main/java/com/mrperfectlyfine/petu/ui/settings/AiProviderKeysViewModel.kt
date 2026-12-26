package com.mrperfectlyfine.petu.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mrperfectlyfine.petu.core.ai.keys.ApiKeyStore
import com.mrperfectlyfine.petu.core.ai.provider.ProviderId
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AiProviderKeysUiState(
    val geminiKey: String = "",
    val openAiKey: String = "",
    val anthropicKey: String = "",
    val openAiCompatBaseUrl: String = "",
    val openAiCompatKey: String = "",
    val geminiHasOverride: Boolean = false,
    val openAiHasOverride: Boolean = false,
    val anthropicHasOverride: Boolean = false,
    val openAiCompatHasOverride: Boolean = false,
)

@HiltViewModel
class AiProviderKeysViewModel @Inject constructor(
    private val apiKeyStore: ApiKeyStore,
) : ViewModel() {

    private val _uiState = MutableStateFlow(readState())
    val uiState = _uiState.asStateFlow()

    private val _messageEvent = Channel<String>(Channel.BUFFERED)
    val messageEvent = _messageEvent.receiveAsFlow()

    fun onGeminiKeyChange(value: String) = _uiState.update { it.copy(geminiKey = value) }
    fun onOpenAiKeyChange(value: String) = _uiState.update { it.copy(openAiKey = value) }
    fun onAnthropicKeyChange(value: String) = _uiState.update { it.copy(anthropicKey = value) }
    fun onOpenAiCompatBaseUrlChange(value: String) = _uiState.update { it.copy(openAiCompatBaseUrl = value) }
    fun onOpenAiCompatKeyChange(value: String) = _uiState.update { it.copy(openAiCompatKey = value) }

    private var savedState = _uiState.value

    /** Only edited nonblank keys replace the user's saved credentials. */
    fun save() {
        val state = _uiState.value
        val compatibleBaseUrl = state.openAiCompatBaseUrl.trim()
        if (compatibleBaseUrl.isNotEmpty() && compatibleBaseUrl != savedState.openAiCompatBaseUrl &&
            !apiKeyStore.setOpenAiCompatBaseUrl(compatibleBaseUrl)
        ) {
            message("Enter an HTTPS base URL without a username, password, query or fragment.")
            return
        }
        state.geminiKey.trim().takeIf { it.isNotEmpty() && it != savedState.geminiKey.trim() }?.let { apiKeyStore.setKey(ProviderId.GEMINI, it) }
        state.openAiKey.trim().takeIf { it.isNotEmpty() && it != savedState.openAiKey.trim() }?.let { apiKeyStore.setKey(ProviderId.OPENAI, it) }
        state.anthropicKey.trim().takeIf { it.isNotEmpty() && it != savedState.anthropicKey.trim() }?.let { apiKeyStore.setKey(ProviderId.ANTHROPIC, it) }
        state.openAiCompatKey.trim().takeIf { it.isNotEmpty() && it != savedState.openAiCompatKey.trim() }?.let { apiKeyStore.setKey(ProviderId.OPENAI_COMPAT, it) }
        refresh()
        message("Saved")
    }

    fun clearGeminiOverride() = clearProvider(ProviderId.GEMINI, "Gemini key removed")
    fun clearOpenAiOverride() = clearProvider(ProviderId.OPENAI, "OpenAI key removed")
    fun clearAnthropicOverride() = clearProvider(ProviderId.ANTHROPIC, "Anthropic key removed")

    fun clearOpenAiCompatible() {
        apiKeyStore.clearUserOverride(ProviderId.OPENAI_COMPAT)
        apiKeyStore.clearOpenAiCompatBaseUrl()
        refresh()
        message("OpenAI-compatible settings cleared")
    }

    private fun clearProvider(provider: ProviderId, message: String) {
        apiKeyStore.clearUserOverride(provider)
        refresh()
        message(message)
    }

    private fun refresh() {
        savedState = readState()
        _uiState.value = savedState
    }

    private fun readState() = AiProviderKeysUiState(
        geminiKey = apiKeyStore.getKey(ProviderId.GEMINI) ?: "",
        openAiKey = apiKeyStore.getKey(ProviderId.OPENAI) ?: "",
        anthropicKey = apiKeyStore.getKey(ProviderId.ANTHROPIC) ?: "",
        openAiCompatBaseUrl = apiKeyStore.getOpenAiCompatBaseUrl() ?: "",
        openAiCompatKey = apiKeyStore.getKey(ProviderId.OPENAI_COMPAT) ?: "",
        geminiHasOverride = apiKeyStore.hasUserOverride(ProviderId.GEMINI),
        openAiHasOverride = apiKeyStore.hasUserOverride(ProviderId.OPENAI),
        anthropicHasOverride = apiKeyStore.hasUserOverride(ProviderId.ANTHROPIC),
        openAiCompatHasOverride = apiKeyStore.hasUserOverride(ProviderId.OPENAI_COMPAT),
    )

    private fun message(value: String) {
        viewModelScope.launch { _messageEvent.send(value) }
    }
}
