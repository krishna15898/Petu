package com.mrperfectlyfine.petu.feature.period.di

import com.mrperfectlyfine.petu.core.sharing.domain.NearbyDomainAdapter
import com.mrperfectlyfine.petu.feature.period.domain.sharing.PeriodNearbyAdapter
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet

@Module
@InstallIn(SingletonComponent::class)
abstract class PeriodSharingModule {
    @Binds @IntoSet abstract fun bindPeriodAdapter(adapter: PeriodNearbyAdapter): NearbyDomainAdapter
}
