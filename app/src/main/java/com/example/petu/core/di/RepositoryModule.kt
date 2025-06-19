package com.example.petu.core.di

import com.example.petu.data.repository_impl.RemoteLlmAnalyzerImpl
import com.example.petu.data.repository_impl.RoomMealLoggerImpl
import com.example.petu.data.repository_impl.InternalStorageImagePersistorImpl
import com.example.petu.data.repository_impl.RemoteTextAnalyzerImpl
import com.example.petu.data.repository_impl.RoomNutritionTargetRepositoryImpl
import com.example.petu.domain.repository.ImagePersistor
import com.example.petu.domain.repository.MealLogger
import com.example.petu.domain.repository.NutritionAnalyzer
import com.example.petu.domain.repository.NutritionTargetRepository
import com.example.petu.domain.repository.TextNutritionAnalyzer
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

    @Binds
    @Singleton
    abstract fun bindNutritionTargetRepository(
        roomNutritionTargetRepositoryImpl: RoomNutritionTargetRepositoryImpl
    ): NutritionTargetRepository

    @Binds
    @Singleton
    @TextAnalyzer
    abstract fun bindTextNutritionAnalyzer(
        remoteTextAnalyzerImpl: RemoteTextAnalyzerImpl
    ): TextNutritionAnalyzer
}