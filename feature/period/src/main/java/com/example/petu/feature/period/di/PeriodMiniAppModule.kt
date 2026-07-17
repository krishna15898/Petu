package com.example.petu.feature.period.di

import com.example.petu.core.miniapp.MiniApp
import com.example.petu.feature.period.ui.period.PeriodMiniApp
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet

@Module
@InstallIn(SingletonComponent::class)
abstract class PeriodMiniAppModule {

    @Binds
    @IntoSet
    abstract fun bindPeriodMiniApp(impl: PeriodMiniApp): MiniApp
}
