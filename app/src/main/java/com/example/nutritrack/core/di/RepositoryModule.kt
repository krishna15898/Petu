package com.example.nutritrack.core.di

import com.example.nutritrack.data.repository_impl.RemoteLlmAnalyzerImpl
import com.example.nutritrack.data.repository_impl.RoomMealLoggerImpl
import com.example.nutritrack.data.repository_impl.InternalStorageImagePersistorImpl
import com.example.nutritrack.domain.repository.ImagePersistor
import com.example.nutritrack.domain.repository.MealLogger
import com.example.nutritrack.domain.repository.NutritionAnalyzer
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryModule {

    @Binds
    @Singleton
    @GeminiAnalyzer
    abstract fun bindNutritionAnalyzer(
        remoteLlmAnalyzerImpl: RemoteLlmAnalyzerImpl
    ): NutritionAnalyzer

    @Binds
    @Singleton
    abstract fun bindMealLogger(
        roomMealLoggerImpl: RoomMealLoggerImpl
    ): MealLogger

    @Binds
    @Singleton
    abstract fun bindImagePersistor(
        internalStorageImagePersistorImpl: InternalStorageImagePersistorImpl
    ): ImagePersistor
}