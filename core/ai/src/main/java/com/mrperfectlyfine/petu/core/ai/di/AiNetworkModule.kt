package com.mrperfectlyfine.petu.core.ai.di

import com.mrperfectlyfine.petu.core.network.HttpClientTimeouts
import com.mrperfectlyfine.petu.core.network.createHttpClient
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import io.ktor.client.HttpClient
import kotlinx.serialization.json.Json
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AiNetworkModule {

    @Provides
    @Singleton
    @AiHttpClient
    fun provideAiHttpClient(): HttpClient = createHttpClient(
        timeouts = HttpClientTimeouts(
            connectTimeoutMillis = 30000,
            requestTimeoutMillis = 60000,
            socketTimeoutMillis = 60000,
        ),
        json = Json {
            ignoreUnknownKeys = true
            prettyPrint = true
            // OpenAI/Anthropic/OpenAI-compat request DTOs (OpenAiResponseFormat.type,
            // AnthropicImageSource.type/mediaType, ChatJsonSchema.name, etc.) use default
            // values for fields their APIs require on every request, not fields that are
            // genuinely optional - kotlinx.serialization's encodeDefaults=false default
            // would silently drop them, producing e.g. OpenAI's 400
            // "Missing required parameter: 'text.format.type'".
            encodeDefaults = true
        },
    )

    // ModelDownloadWorker's local-model downloads are ~1.5GB and can run for minutes
    // on a slow connection - no overall request timeout (only connect/socket), unlike
    // the provider client above which talks to fast JSON APIs.
    @Provides
    @Singleton
    @ModelDownloadHttpClient
    fun provideModelDownloadHttpClient(): HttpClient = createHttpClient(
        timeouts = HttpClientTimeouts(
            connectTimeoutMillis = 30000,
            socketTimeoutMillis = 60000,
        ),
    )
}
