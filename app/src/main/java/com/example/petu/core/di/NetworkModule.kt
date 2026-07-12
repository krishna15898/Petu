package com.example.petu.core.di

import com.example.petu.core.network.HttpClientTimeouts
import com.example.petu.core.network.createHttpClient
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import io.ktor.client.HttpClient
import kotlinx.serialization.json.Json
import javax.inject.Qualifier
import javax.inject.Singleton

@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class FitbitClient

@Module
@InstallIn(SingletonComponent::class)
object NetworkModule {

    @Provides
    @Singleton
    @FitbitClient
    fun provideFitbitHttpClient(): HttpClient = createHttpClient(
        timeouts = HttpClientTimeouts(
            connectTimeoutMillis = 30000,
            requestTimeoutMillis = 60000,
        ),
        json = Json {
            ignoreUnknownKeys = true
        },
    )
}
