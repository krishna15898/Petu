package com.example.petu.feature.finance.di

import com.example.petu.feature.finance.domain.ai.FinanceTitleExtractor
import com.example.petu.feature.finance.domain.ai.LlmFinanceTitleExtractor
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class FinanceTitleExtractorModule {

    @Binds
    @Singleton
    abstract fun bindFinanceTitleExtractor(
        llmFinanceTitleExtractor: LlmFinanceTitleExtractor,
    ): FinanceTitleExtractor
}
