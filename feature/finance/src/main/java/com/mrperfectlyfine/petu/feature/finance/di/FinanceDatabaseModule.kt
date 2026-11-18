package com.mrperfectlyfine.petu.feature.finance.di

import android.content.Context
import com.mrperfectlyfine.petu.core.database.buildPetuDatabase
import com.mrperfectlyfine.petu.feature.finance.data.db.*
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object FinanceDatabaseModule {
    @Provides @Singleton
    fun provideFinanceDatabase(@ApplicationContext context: Context): FinanceDatabase =
        context.buildPetuDatabase("finance_database", MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9, MIGRATION_9_10, MIGRATION_10_11, MIGRATION_11_12, MIGRATION_12_13, MIGRATION_13_14, MIGRATION_14_15, MIGRATION_15_16,
            callback = FinanceDatabase.onCreateCallback)
    @Provides @Singleton fun provideAccountDao(db: FinanceDatabase): AccountDao = db.accountDao()
    @Provides @Singleton fun provideTxnDao(db: FinanceDatabase): TxnDao = db.txnDao()
    @Provides @Singleton fun provideRawMessageDao(db: FinanceDatabase): RawMessageDao = db.rawMessageDao()
    @Provides @Singleton fun provideCategoryRuleDao(db: FinanceDatabase): CategoryRuleDao = db.categoryRuleDao()
    @Provides @Singleton fun provideSharingDao(db: FinanceDatabase): SharingDao = db.sharingDao()
}
