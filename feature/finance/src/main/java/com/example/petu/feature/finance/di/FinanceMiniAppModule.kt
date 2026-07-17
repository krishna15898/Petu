package com.example.petu.feature.finance.di

import com.example.petu.core.miniapp.MiniApp
import com.example.petu.feature.finance.ui.finance.FinanceMiniApp
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet

@Module
@InstallIn(SingletonComponent::class)
abstract class FinanceMiniAppModule {

    @Binds
    @IntoSet
    abstract fun bindFinanceMiniApp(impl: FinanceMiniApp): MiniApp
}
