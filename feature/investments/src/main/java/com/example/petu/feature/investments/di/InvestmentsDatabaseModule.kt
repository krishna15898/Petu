package com.example.petu.feature.investments.di

import android.content.Context
import com.example.petu.core.database.buildPetuDatabase
import com.example.petu.feature.investments.data.db.CapturedMessageDao
import com.example.petu.feature.investments.data.db.InstrumentDao
import com.example.petu.feature.investments.data.db.InvestmentsDatabase
import com.example.petu.feature.investments.data.db.LiabilityDao
import com.example.petu.feature.investments.data.db.MIGRATION_1_2
import com.example.petu.feature.investments.data.db.ValuationSnapshotDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object InvestmentsDatabaseModule {

    @Provides
    @Singleton
    fun provideInvestmentsDatabase(@ApplicationContext context: Context): InvestmentsDatabase =
        context.buildPetuDatabase("investments_database", MIGRATION_1_2)

    @Provides
    @Singleton
    fun provideInstrumentDao(db: InvestmentsDatabase): InstrumentDao = db.instrumentDao()

    @Provides
    @Singleton
    fun provideLiabilityDao(db: InvestmentsDatabase): LiabilityDao = db.liabilityDao()

    @Provides
    @Singleton
    fun provideValuationSnapshotDao(db: InvestmentsDatabase): ValuationSnapshotDao = db.valuationSnapshotDao()

    @Provides
    @Singleton
    fun provideCapturedMessageDao(db: InvestmentsDatabase): CapturedMessageDao = db.capturedMessageDao()
}
