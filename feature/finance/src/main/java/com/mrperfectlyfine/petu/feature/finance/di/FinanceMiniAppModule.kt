package com.mrperfectlyfine.petu.feature.finance.di

import com.mrperfectlyfine.petu.core.miniapp.MiniApp
import com.mrperfectlyfine.petu.feature.finance.ui.finance.FinanceMiniApp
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
