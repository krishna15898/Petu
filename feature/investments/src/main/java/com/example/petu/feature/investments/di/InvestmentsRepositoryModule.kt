package com.example.petu.feature.investments.di

import com.example.petu.feature.investments.data.repository.RoomInvestmentsRepositoryImpl
import com.example.petu.feature.investments.domain.repository.InvestmentsRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class InvestmentsRepositoryModule {

    @Binds
    @Singleton
    abstract fun bindInvestmentsRepository(
        roomInvestmentsRepositoryImpl: RoomInvestmentsRepositoryImpl,
    ): InvestmentsRepository
}
