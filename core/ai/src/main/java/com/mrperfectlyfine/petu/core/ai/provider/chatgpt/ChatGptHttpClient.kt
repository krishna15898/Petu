package com.mrperfectlyfine.petu.core.ai.provider.chatgpt

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import io.ktor.client.HttpClient
import io.ktor.client.engine.cio.CIO
import io.ktor.client.plugins.HttpTimeout
import javax.inject.Qualifier
import javax.inject.Singleton

@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class ChatGptHttpClient

@Module
@InstallIn(SingletonComponent::class)
object ChatGptNetworkModule {
    @Provides
    @Singleton
    @ChatGptHttpClient
    fun client(): HttpClient = HttpClient(CIO) {
        // Never forward credentials to a redirect destination or log OAuth bodies.
        followRedirects = false
        install(HttpTimeout) {
            connectTimeoutMillis = 30_000
            requestTimeoutMillis = 180_000
            socketTimeoutMillis = 60_000
        }
    }
}
