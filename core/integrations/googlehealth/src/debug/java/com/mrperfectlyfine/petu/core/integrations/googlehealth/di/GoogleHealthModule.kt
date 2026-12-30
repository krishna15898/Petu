package com.mrperfectlyfine.petu.core.integrations.googlehealth.di

import android.content.SharedPreferences
import com.mrperfectlyfine.petu.core.integrations.googlehealth.*
import com.mrperfectlyfine.petu.core.network.HttpClientTimeouts
import com.mrperfectlyfine.petu.core.network.createHttpClient
import com.mrperfectlyfine.petu.core.security.KeyVault
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import io.ktor.client.HttpClient
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class GoogleHealthBindsModule {
    @Binds @Singleton
    abstract fun bindTokens(impl: NativeGoogleHealthTokenProvider): GoogleHealthTokenProvider
}

@Module
@InstallIn(SingletonComponent::class)
object GoogleHealthProvidesModule {
    @Provides @Singleton
    fun provideRepository(impl: dagger.Lazy<GoogleHealthAuthRepositoryImpl>): GoogleHealthAuthRepository =
        if (GoogleHealthConfig.ENABLED) impl.get() else DisabledGoogleHealthAuthRepository()

    @Provides
    fun provideEnabledRepository(
        @GoogleHealthClient client: HttpClient,
        @GoogleHealthCredentials credentials: dagger.Lazy<SharedPreferences>,
        tokens: GoogleHealthTokenProvider,
    ): GoogleHealthAuthRepositoryImpl = GoogleHealthAuthRepositoryImpl(client, credentials, tokens)

    @Provides @Singleton @GoogleHealthClient
    fun provideClient(): HttpClient = createHttpClient(timeouts = HttpClientTimeouts(
        connectTimeoutMillis = 30_000, requestTimeoutMillis = 60_000,
    ))
    @Provides @Singleton @GoogleHealthCredentials
    fun provideCredentials(keyVault: KeyVault): SharedPreferences =
        keyVault.forSensitiveNamespace("google_health_credentials")
}
