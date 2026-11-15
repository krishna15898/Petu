package com.mrperfectlyfine.petu.core.di

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import com.mrperfectlyfine.petu.data.preferences.ThemeSettings
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object ThemeModule {

    @Provides
    @Singleton
    fun provideThemeSettings(dataStore: DataStore<Preferences>): ThemeSettings {
        return ThemeSettings(dataStore)
    }
}
