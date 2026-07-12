package com.example.petu.core.di

import android.content.Context
import com.example.petu.core.database.buildPetuDatabase
import com.example.petu.data.local.db.AppDatabase
import com.example.petu.data.local.db.LoggedMealDao
import com.example.petu.data.local.db.NutritionTargetDao
import com.example.petu.data.local.db.SavedMealDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideAppDatabase(@ApplicationContext context: Context): AppDatabase =
        context.buildPetuDatabase(
            name = "petu_database",
            fallbackToDestructiveMigration = true,
        )

    @Provides
    @Singleton
    fun provideLoggedMealDao(appDatabase: AppDatabase): LoggedMealDao {
        return appDatabase.loggedMealDao()
    }

    @Provides
    @Singleton
    fun provideSavedMealDao(appDatabase: AppDatabase): SavedMealDao {
        return appDatabase.savedMealDao()
    }

    @Provides
    @Singleton
    fun provideNutritionTargetDao(appDatabase: AppDatabase): NutritionTargetDao {
        return appDatabase.nutritionTargetDao()
    }
}
