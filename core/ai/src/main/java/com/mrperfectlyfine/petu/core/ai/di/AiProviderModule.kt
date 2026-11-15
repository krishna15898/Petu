package com.mrperfectlyfine.petu.core.ai.di

import com.mrperfectlyfine.petu.core.ai.provider.LlmProvider
import com.mrperfectlyfine.petu.core.ai.provider.ProviderId
import com.mrperfectlyfine.petu.core.ai.provider.anthropic.AnthropicProvider
import com.mrperfectlyfine.petu.core.ai.provider.gemini.GeminiProvider
import com.mrperfectlyfine.petu.core.ai.provider.local.LocalLlmProvider
import com.mrperfectlyfine.petu.core.ai.provider.openai.OpenAiProvider
import com.mrperfectlyfine.petu.core.ai.provider.chatgpt.ChatGptProvider
import com.mrperfectlyfine.petu.core.ai.provider.openaicompat.OpenAiCompatProvider
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoMap

@Module
@InstallIn(SingletonComponent::class)
abstract class AiProviderModule {

    @Binds
    @IntoMap
    @LlmProviderKey(ProviderId.GEMINI)
    abstract fun bindGeminiProvider(impl: GeminiProvider): LlmProvider

    @Binds
    @IntoMap
    @LlmProviderKey(ProviderId.OPENAI)
    abstract fun bindOpenAiProvider(impl: OpenAiProvider): LlmProvider

    @Binds
    @IntoMap
    @LlmProviderKey(ProviderId.CHATGPT)
    abstract fun bindChatGptProvider(impl: ChatGptProvider): LlmProvider

    @Binds
    @IntoMap
    @LlmProviderKey(ProviderId.ANTHROPIC)
    abstract fun bindAnthropicProvider(impl: AnthropicProvider): LlmProvider

    @Binds
    @IntoMap
    @LlmProviderKey(ProviderId.OPENAI_COMPAT)
    abstract fun bindOpenAiCompatProvider(impl: OpenAiCompatProvider): LlmProvider

    @Binds
    @IntoMap
    @LlmProviderKey(ProviderId.LOCAL)
    abstract fun bindLocalLlmProvider(impl: LocalLlmProvider): LlmProvider
}
