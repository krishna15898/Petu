package com.mrperfectlyfine.petu.feature.finance.di

import com.mrperfectlyfine.petu.feature.finance.domain.currency.CurrencyConverter
import com.mrperfectlyfine.petu.feature.finance.domain.currency.FrankfurterCurrencyConverter
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class FinanceCurrencyModule {
    @Binds
    @Singleton
    abstract fun bindCurrencyConverter(impl: FrankfurterCurrencyConverter): CurrencyConverter
}
