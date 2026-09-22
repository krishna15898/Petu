package com.example.petu.feature.finance.di

import com.example.petu.feature.finance.domain.ai.background.FinanceAiEnrichmentQueue
import com.example.petu.feature.finance.domain.ai.background.FinanceAiEnrichmentScheduler
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class FinanceAiBackgroundModule {
    @Binds
    @Singleton
    abstract fun bindFinanceAiEnrichmentQueue(
        impl: FinanceAiEnrichmentScheduler,
    ): FinanceAiEnrichmentQueue
}
