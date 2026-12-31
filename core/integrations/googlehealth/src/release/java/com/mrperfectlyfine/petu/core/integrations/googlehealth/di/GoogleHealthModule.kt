package com.mrperfectlyfine.petu.core.integrations.googlehealth.di

import com.mrperfectlyfine.petu.core.integrations.googlehealth.DisabledGoogleHealthAuthRepository
import com.mrperfectlyfine.petu.core.integrations.googlehealth.GoogleHealthAuthRepository
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object GoogleHealthProvidesModule {
    @Provides @Singleton
    fun provideRepository(): GoogleHealthAuthRepository = DisabledGoogleHealthAuthRepository()
}
