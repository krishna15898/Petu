package com.example.petu.core.di

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import io.ktor.client.*
import io.ktor.client.engine.cio.*
import io.ktor.client.plugins.contentnegotiation.*
import io.ktor.serialization.kotlinx.json.*
import kotlinx.serialization.json.Json
import javax.inject.Singleton
// --- ADD THIS IMPORT ---
import io.ktor.client.plugins.HttpTimeout

@Module
@InstallIn(SingletonComponent::class)
object NetworkModule {

    @Provides
    @Singleton
    fun provideHttpClient(): HttpClient {
        return HttpClient(CIO) {
            // --- MODIFICATION START ---
            // Install and configure the HttpTimeout plugin
            install(HttpTimeout) {
                // Set a generous timeout for establishing a connection (e.g., 5 seconds)
                connectTimeoutMillis = 30000

                // Set a generous timeout for the entire request, including receiving the response
                // This is the most important one to increase for long-running AI tasks.
                requestTimeoutMillis = 60000 // 60 seconds

                // Set a timeout for individual socket read/write operations
                socketTimeoutMillis = 60000 // 60 seconds
            }
            // --- MODIFICATION END ---

            install(ContentNegotiation) {
                json(Json {
                    ignoreUnknownKeys = true
                    prettyPrint = true
                })
            }
        }
    }
}