package com.example.petu.core.di

import android.content.SharedPreferences
import com.example.petu.core.security.KeyVault
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object SecurityModule {

    @Provides
    @Singleton
    fun provideEncryptedSharedPreferences(keyVault: KeyVault): SharedPreferences =
        keyVault.forNamespace("fitbit_secure_prefs")
}
