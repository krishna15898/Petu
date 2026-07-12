package com.example.petu.core.di

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import com.example.petu.core.datastore.DataStoreFactory
import com.example.petu.data.repository_impl.DataStorePreferencesRepositoryImpl
import com.example.petu.domain.repository.UserPreferencesRepository
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DataStoreModule {

    @Provides
    @Singleton
    fun provideDataStore(factory: DataStoreFactory): DataStore<Preferences> =
        factory.forFeature("settings")

    @Provides
    @Singleton
    fun provideUserPreferencesRepository(dataStore: DataStore<Preferences>): UserPreferencesRepository {
        return DataStorePreferencesRepositoryImpl(dataStore)
    }
}
