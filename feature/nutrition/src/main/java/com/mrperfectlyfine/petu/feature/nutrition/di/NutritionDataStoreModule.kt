package com.mrperfectlyfine.petu.feature.nutrition.di

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import com.mrperfectlyfine.petu.core.backup.AutoBackupScheduler
import com.mrperfectlyfine.petu.core.backup.BackupStateGate
import com.mrperfectlyfine.petu.core.datastore.DataStoreFactory
import com.mrperfectlyfine.petu.feature.nutrition.data.repository.DataStorePreferencesRepositoryImpl
import com.mrperfectlyfine.petu.feature.nutrition.domain.repository.UserPreferencesRepository
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object NutritionDataStoreModule {

    @Provides
    @Singleton
    fun provideDataStore(factory: DataStoreFactory): DataStore<Preferences> =
        factory.forFeature("settings")

    @Provides
    @Singleton
    fun provideUserPreferencesRepository(
        dataStore: DataStore<Preferences>,
        autoBackupScheduler: AutoBackupScheduler,
        backupStateGate: BackupStateGate,
    ): UserPreferencesRepository =
        DataStorePreferencesRepositoryImpl(dataStore, autoBackupScheduler, backupStateGate)
}
