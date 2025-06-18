package com.example.petu.core.di

import android.content.Context
import com.example.petu.data.repository_impl.LocalLlmAnalyzerImpl
import com.example.petu.domain.repository.NutritionAnalyzer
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