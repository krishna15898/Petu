package com.example.petu.feature.nutrition.di

import com.example.petu.feature.nutrition.data.repository.InternalStorageImagePersistorImpl
import com.example.petu.feature.nutrition.data.repository.RoomMealLoggerImpl
import com.example.petu.feature.nutrition.data.repository.RoomNutritionTargetRepositoryImpl
import com.example.petu.feature.nutrition.domain.repository.ImagePersistor
import com.example.petu.feature.nutrition.domain.repository.MealLogger
import com.example.petu.feature.nutrition.domain.repository.NutritionTargetRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class NutritionRepositoryModule {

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
}
