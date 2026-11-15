package com.mrperfectlyfine.petu.feature.finance.di

import com.mrperfectlyfine.petu.feature.finance.domain.ai.FinanceCategorizer
import com.mrperfectlyfine.petu.feature.finance.domain.ai.LlmFinanceCategorizer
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
}
