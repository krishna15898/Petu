package com.example.petu.feature.finance.di

import com.example.petu.feature.finance.domain.ai.FinanceAiEnrichmentQueue
import com.example.petu.feature.finance.domain.ai.FinanceAiEnrichmentScheduler
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class FinanceAiEnrichmentModule {
    @Binds
    @Singleton
    abstract fun bindFinanceAiEnrichmentQueue(
        implementation: FinanceAiEnrichmentScheduler,
    ): FinanceAiEnrichmentQueue
}
