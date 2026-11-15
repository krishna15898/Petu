package com.mrperfectlyfine.petu.feature.finance.di

import com.mrperfectlyfine.petu.core.sharing.domain.NearbyDomainAdapter
import com.mrperfectlyfine.petu.feature.finance.domain.split.FinanceNearbyAdapter
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet

@Module
@InstallIn(SingletonComponent::class)
abstract class FinanceSharingModule {
    @Binds @IntoSet
    abstract fun financeNearbyAdapter(adapter: FinanceNearbyAdapter): NearbyDomainAdapter
}
