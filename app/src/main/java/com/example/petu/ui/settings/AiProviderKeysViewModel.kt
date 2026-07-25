package com.example.petu.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.petu.core.ai.keys.ApiKeyStore
import com.example.petu.core.ai.provider.ProviderId
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class AiProviderKeysUiState(
    val geminiKey: String = "",
    val openAiKey: String = "",
    val anthropicKey: String = "",
    val openAiCompatBaseUrl: String = "",
    val openAiCompatKey: String = "",
)

@HiltViewModel
class AiProviderKeysViewModel @Inject constructor(
    private val apiKeyStore: ApiKeyStore,
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        AiProviderKeysUiState(
            geminiKey = apiKeyStore.getKey(ProviderId.GEMINI) ?: "",
            openAiKey = apiKeyStore.getKey(ProviderId.OPENAI) ?: "",
            anthropicKey = apiKeyStore.getKey(ProviderId.ANTHROPIC) ?: "",
            openAiCompatBaseUrl = apiKeyStore.getOpenAiCompatBaseUrl() ?: "",
            openAiCompatKey = apiKeyStore.getKey(ProviderId.OPENAI_COMPAT) ?: "",
        )
    )
    val uiState = _uiState.asStateFlow()

    private val _saveEvent = Channel<Unit>()
    val saveEvent = _saveEvent.receiveAsFlow()

    fun onGeminiKeyChange(value: String) = _uiState.update { it.copy(geminiKey = value) }
    fun onOpenAiKeyChange(value: String) = _uiState.update { it.copy(openAiKey = value) }
    fun onAnthropicKeyChange(value: String) = _uiState.update { it.copy(anthropicKey = value) }
    fun onOpenAiCompatBaseUrlChange(value: String) = _uiState.update { it.copy(openAiCompatBaseUrl = value) }
    fun onOpenAiCompatKeyChange(value: String) = _uiState.update { it.copy(openAiCompatKey = value) }

    /** Blank fields are left untouched - saving one key never clears another. Setting a key
     * here always marks it as a user override (see ApiKeyStore.setKey), so it persists across
     * app restarts and future builds even if the app also ships its own built-in key. */
    fun save() {
        val state = _uiState.value
        state.geminiKey.trim().takeIf { it.isNotEmpty() }?.let { apiKeyStore.setKey(ProviderId.GEMINI, it) }
        state.openAiKey.trim().takeIf { it.isNotEmpty() }?.let { apiKeyStore.setKey(ProviderId.OPENAI, it) }
        state.anthropicKey.trim().takeIf { it.isNotEmpty() }?.let { apiKeyStore.setKey(ProviderId.ANTHROPIC, it) }
        state.openAiCompatBaseUrl.trim().takeIf { it.isNotEmpty() }?.let { apiKeyStore.setOpenAiCompatBaseUrl(it) }
        state.openAiCompatKey.trim().takeIf { it.isNotEmpty() }?.let { apiKeyStore.setKey(ProviderId.OPENAI_COMPAT, it) }
        viewModelScope.launch { _saveEvent.send(Unit) }
    }
}
