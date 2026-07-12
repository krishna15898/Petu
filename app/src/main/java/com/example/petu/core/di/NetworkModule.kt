package com.example.petu.core.di

import com.example.petu.BuildConfig
import com.example.petu.core.network.HttpClientTimeouts
import com.example.petu.core.network.createHttpClient
import com.example.petu.data.remote.openai_dto.OutputMessage
import com.example.petu.data.remote.openai_dto.OutputPart
import com.example.petu.data.remote.openai_dto.ReasoningOutput
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import io.ktor.client.HttpClient
import io.ktor.client.request.header
import io.ktor.http.ContentType
import io.ktor.http.contentType
import kotlinx.serialization.json.Json
import kotlinx.serialization.modules.SerializersModule
import kotlinx.serialization.modules.polymorphic
import kotlinx.serialization.modules.subclass
import javax.inject.Qualifier
import javax.inject.Singleton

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

    @Provides
    @Singleton
    @GeminiClient
    fun provideGeminiHttpClient(): HttpClient = createHttpClient(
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

    @Provides
    @Singleton
    @OpenAiClient
    fun provideOpenAiHttpClient(): HttpClient = createHttpClient(
        timeouts = HttpClientTimeouts(
            connectTimeoutMillis = 30000,
            requestTimeoutMillis = 60000,
            socketTimeoutMillis = 60000,
        ),
        json = Json {
            ignoreUnknownKeys = true
            prettyPrint = true
            serializersModule = SerializersModule {
                polymorphic(OutputPart::class) {
                    subclass(OutputMessage::class)
                    subclass(ReasoningOutput::class)
                }
            }
            classDiscriminator = "type"
        },
        configureRequest = {
            header("Authorization", "Bearer ${BuildConfig.OPENAI_API_KEY}")
            contentType(ContentType.Application.Json)
        },
    )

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
