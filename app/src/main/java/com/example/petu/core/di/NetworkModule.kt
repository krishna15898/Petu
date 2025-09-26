package com.example.petu.core.di

import com.example.petu.BuildConfig
import com.example.petu.data.remote.openai_dto.OutputMessage
import com.example.petu.data.remote.openai_dto.OutputPart
import com.example.petu.data.remote.openai_dto.ReasoningOutput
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
import kotlinx.serialization.json.Json
import kotlinx.serialization.modules.SerializersModule
import kotlinx.serialization.modules.polymorphic
import kotlinx.serialization.modules.subclass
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
        val json = Json {
            ignoreUnknownKeys = true
            prettyPrint = true
            serializersModule = SerializersModule {
                polymorphic(OutputPart::class) {
                    subclass(OutputMessage::class)
                    subclass(ReasoningOutput::class)
                }
            }
            classDiscriminator = "type"
        }

        return HttpClient(CIO) {
            install(HttpTimeout) {
                connectTimeoutMillis = 30000
                requestTimeoutMillis = 60000
                socketTimeoutMillis = 60000
            }
            install(ContentNegotiation) {
                json(json)
            }
            // This plugin adds the Authorization header to every request automatically
            defaultRequest {
                header("Authorization", "Bearer ${BuildConfig.OPENAI_API_KEY}")
                contentType(ContentType.Application.Json)
            }
        }
    }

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
                })
            }
        }
    }
}
