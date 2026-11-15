package com.mrperfectlyfine.petu.feature.finance.di

import com.mrperfectlyfine.petu.feature.finance.data.repository.RoomFinanceRepositoryImpl
import com.mrperfectlyfine.petu.feature.finance.domain.repository.FinanceRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class FinanceRepositoryModule {

    @Binds
    @Singleton
    abstract fun bindFinanceRepository(
        roomFinanceRepositoryImpl: RoomFinanceRepositoryImpl
    ): FinanceRepository
}
