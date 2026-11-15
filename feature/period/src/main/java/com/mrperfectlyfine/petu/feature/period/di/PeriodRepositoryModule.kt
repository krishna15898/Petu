package com.mrperfectlyfine.petu.feature.period.di

import com.mrperfectlyfine.petu.feature.period.data.repository.RoomPeriodRepositoryImpl
import com.mrperfectlyfine.petu.feature.period.domain.repository.PeriodRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class PeriodRepositoryModule {

    @Binds
    @Singleton
    abstract fun bindPeriodRepository(
        roomPeriodRepositoryImpl: RoomPeriodRepositoryImpl
    ): PeriodRepository
}
