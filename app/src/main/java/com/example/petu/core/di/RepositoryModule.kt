package com.example.petu.core.di

import com.example.petu.data.repository_impl.FitbitAuthRepositoryImpl
import com.example.petu.data.repository_impl.GeminiAnalyzerImpl
import com.example.petu.data.repository_impl.RoomMealLoggerImpl
import com.example.petu.data.repository_impl.InternalStorageImagePersistorImpl
import com.example.petu.data.repository_impl.LocalLlmAnalyzerImpl
import com.example.petu.data.repository_impl.OpenAiAnalyzerImpl
import com.example.petu.data.repository_impl.RoomNutritionTargetRepositoryImpl
import com.example.petu.domain.repository.FitbitAuthRepository
import com.example.petu.domain.repository.ImagePersistor
import com.example.petu.domain.repository.MealLogger
import com.example.petu.domain.repository.NutritionAnalyzer
import com.example.petu.domain.repository.NutritionTargetRepository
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
    abstract fun bindGeminiNutritionAnalyzer(
        geminiAnalyzerImpl: GeminiAnalyzerImpl
    ): NutritionAnalyzer

    @Binds
    @Singleton
    @OpenAiAnalyzer
    abstract fun bindOpenAiNutritionAnalyzer(
        openAiAnalyzerImpl: OpenAiAnalyzerImpl
    ): NutritionAnalyzer

    @Binds
    @Singleton
    @LocalAnalyzer
    abstract fun bindLocalNutritionAnalyzer(
        localLlmAnalyzerImpl: LocalLlmAnalyzerImpl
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

    @Binds
    @Singleton
    abstract fun bindNutritionTargetRepository(
        roomNutritionTargetRepositoryImpl: RoomNutritionTargetRepositoryImpl
    ): NutritionTargetRepository

    @Binds
    @Singleton
    abstract fun bindFitbitAuthRepository(
        fitbitAuthRepositoryImpl: FitbitAuthRepositoryImpl
    ): FitbitAuthRepository
}