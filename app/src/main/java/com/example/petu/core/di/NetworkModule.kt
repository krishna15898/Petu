package com.example.petu.core.di

import com.example.petu.BuildConfig
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import io.ktor.client.*
import io.ktor.client.engine.cio.*
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.*
import io.ktor.client.plugins.defaultRequest
import io.ktor.client.request.header
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.serialization.kotlinx.json.*
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNamingStrategy
import javax.inject.Qualifier
import javax.inject.Singleton

// Define qualifiers here to avoid a separate file if you prefer
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class GeminiClient

@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class OpenAiClient

@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class FitbitClient

@Module
@InstallIn(SingletonComponent::class)
object NetworkModule {

    // This client is specifically for Gemini
    @Provides
    @Singleton
    @GeminiClient
    fun provideGeminiHttpClient(): HttpClient {
        return HttpClient(CIO) {
            install(HttpTimeout) {
                connectTimeoutMillis = 30000
                requestTimeoutMillis = 60000
                socketTimeoutMillis = 60000
            }
            install(ContentNegotiation) {
                json(Json {
                    ignoreUnknownKeys = true
                    prettyPrint = true
                })
            }
        }
    }

    // This new client is specifically for OpenAI
    @Provides
    @Singleton
    @OpenAiClient
    fun provideOpenAiHttpClient(): HttpClient {
        return HttpClient(CIO) {
            install(HttpTimeout) {
                connectTimeoutMillis = 30000
                requestTimeoutMillis = 60000
                socketTimeoutMillis = 60000
            }
            install(ContentNegotiation) {
                json(Json {
                    ignoreUnknownKeys = true
                    prettyPrint = true
                })
            }
            // This plugin adds the Authorization header to every request automatically
            defaultRequest {
                header("Authorization", "Bearer ${BuildConfig.OPENAI_API_KEY}")
                contentType(ContentType.Application.Json)
            }
        }
    }

    @OptIn(ExperimentalSerializationApi::class)
    @Provides
    @Singleton
    @FitbitClient
    fun provideFitbitHttpClient(): HttpClient {
        return HttpClient(CIO) {
            install(HttpTimeout) {
                connectTimeoutMillis = 30000
                requestTimeoutMillis = 60000
            }
            install(ContentNegotiation) {
                json(Json {
                    ignoreUnknownKeys = true
                    // Fitbit API uses snake_case, so we should configure our parser for it
                    namingStrategy = JsonNamingStrategy.SnakeCase
                })
            }
        }
    }
}
