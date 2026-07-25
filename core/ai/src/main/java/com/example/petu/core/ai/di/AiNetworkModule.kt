package com.example.petu.core.ai.di

import com.example.petu.core.network.HttpClientTimeouts
import com.example.petu.core.network.createHttpClient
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
