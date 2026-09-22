package com.example.petu.feature.finance.di

import com.example.petu.feature.finance.domain.ai.FinanceAiEnrichmentScheduler
import com.example.petu.feature.finance.domain.ai.FinanceCategorizer
import com.example.petu.feature.finance.domain.ai.WorkManagerFinanceAiEnrichmentScheduler
import com.example.petu.feature.finance.domain.ai.LlmFinanceCategorizer
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class FinanceCategorizerModule {

    @Binds
    @Singleton
    abstract fun bindFinanceCategorizer(
        llmFinanceCategorizer: LlmFinanceCategorizer,
    ): FinanceCategorizer

    @Binds
    @Singleton
    abstract fun bindFinanceAiEnrichmentScheduler(
        scheduler: WorkManagerFinanceAiEnrichmentScheduler,
    ): FinanceAiEnrichmentScheduler
}
