package com.example.nutritrack.core.di

import android.content.Context
import com.example.nutritrack.data.repository_impl.LocalLlmAnalyzerImpl
import com.example.nutritrack.domain.repository.NutritionAnalyzer
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
class AnalyzerProviderModule {
    @Provides
    @Singleton
    @LocalAnalyzer
    fun provideLocalNutritionAnalyzer(@ApplicationContext context: Context): NutritionAnalyzer {
        return LocalLlmAnalyzerImpl(context)
    }
}