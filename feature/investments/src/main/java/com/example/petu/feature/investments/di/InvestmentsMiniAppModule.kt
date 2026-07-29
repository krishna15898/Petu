package com.example.petu.feature.investments.di

import com.example.petu.core.miniapp.MiniApp
import com.example.petu.feature.investments.ui.investments.InvestmentsMiniApp
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet

@Module
@InstallIn(SingletonComponent::class)
abstract class InvestmentsMiniAppModule {

    @Binds
    @IntoSet
    abstract fun bindInvestmentsMiniApp(impl: InvestmentsMiniApp): MiniApp
}
