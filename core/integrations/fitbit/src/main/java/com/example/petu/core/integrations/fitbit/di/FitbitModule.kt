package com.example.petu.core.integrations.fitbit.di

import android.content.SharedPreferences
import com.example.petu.core.integrations.fitbit.FitbitAuthRepository
import com.example.petu.core.integrations.fitbit.FitbitAuthRepositoryImpl
import com.example.petu.core.integrations.fitbit.FitbitClient
import com.example.petu.core.network.HttpClientTimeouts
import com.example.petu.core.network.createHttpClient
import com.example.petu.core.security.KeyVault
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import io.ktor.client.HttpClient
import kotlinx.serialization.json.Json
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class FitbitBindsModule {

    @Binds
    @Singleton
    abstract fun bindFitbitAuthRepository(impl: FitbitAuthRepositoryImpl): FitbitAuthRepository
}

@Module
@InstallIn(SingletonComponent::class)
object FitbitProvidesModule {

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

    @Provides
    @Singleton
    fun provideFitbitEncryptedSharedPreferences(keyVault: KeyVault): SharedPreferences =
        keyVault.forNamespace("fitbit_secure_prefs")
}
