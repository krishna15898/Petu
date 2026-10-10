package com.example.petu.feature.period.di

import android.content.Context
import com.example.petu.core.database.buildPetuDatabase
import com.example.petu.feature.period.data.db.CycleEntryDao
import com.example.petu.feature.period.data.db.PeriodDatabase
import com.example.petu.feature.period.data.db.PERIOD_MIGRATION_1_2
import com.example.petu.feature.period.data.db.SymptomLogDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object PeriodDatabaseModule {

    @Provides
    @Singleton
    fun providePeriodDatabase(@ApplicationContext context: Context): PeriodDatabase =
        context.buildPetuDatabase("period_database", PERIOD_MIGRATION_1_2)

    @Provides
    @Singleton
    fun provideCycleEntryDao(db: PeriodDatabase): CycleEntryDao = db.cycleEntryDao()

    @Provides
    @Singleton
    fun provideSymptomLogDao(db: PeriodDatabase): SymptomLogDao = db.symptomLogDao()
}
