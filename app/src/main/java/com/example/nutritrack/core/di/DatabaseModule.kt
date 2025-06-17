package com.example.nutritrack.core.di

import android.content.Context
import androidx.room.Room
import com.example.nutritrack.data.local.db.AppDatabase
import com.example.nutritrack.data.local.db.LoggedMealDao
import com.example.nutritrack.data.local.db.NutritionTargetDao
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
    fun provideAppDatabase(@ApplicationContext context: Context): AppDatabase {
        return Room.databaseBuilder(
            context,
            AppDatabase::class.java,
            "nutritrack_database"
        )
            // Add this line to handle the schema change without a formal migration.
            // This will clear the database, which is fine for development.
            .fallbackToDestructiveMigration()
            .build()
    }

    @Provides
    @Singleton
    fun provideLoggedMealDao(appDatabase: AppDatabase): LoggedMealDao {
        return appDatabase.loggedMealDao()
    }

    // Add this provider for the new DAO
    @Provides
    @Singleton
    fun provideNutritionTargetDao(appDatabase: AppDatabase): NutritionTargetDao {
        return appDatabase.nutritionTargetDao()
    }
}