package com.example.petu.feature.finance.di

import android.content.Context
import com.example.petu.core.database.buildPetuDatabase
import com.example.petu.feature.finance.data.db.AccountDao
import com.example.petu.feature.finance.data.db.CategoryRuleDao
import com.example.petu.feature.finance.data.db.FinanceDatabase
import com.example.petu.feature.finance.data.db.MIGRATION_1_2
import com.example.petu.feature.finance.data.db.MIGRATION_2_3
import com.example.petu.feature.finance.data.db.MIGRATION_3_4
import com.example.petu.feature.finance.data.db.MIGRATION_4_5
import com.example.petu.feature.finance.data.db.SharingDao
import com.example.petu.feature.finance.data.db.RawMessageDao
import com.example.petu.feature.finance.data.db.TxnDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object FinanceDatabaseModule {

    @Provides
    @Singleton
    fun provideFinanceDatabase(@ApplicationContext context: Context): FinanceDatabase =
        context.buildPetuDatabase(
            "finance_database",
            MIGRATION_1_2,
            MIGRATION_2_3,
            MIGRATION_3_4,
            MIGRATION_4_5,
            callback = FinanceDatabase.onCreateCallback,
        )

    @Provides
    @Singleton
    fun provideAccountDao(db: FinanceDatabase): AccountDao = db.accountDao()

    @Provides
    @Singleton
    fun provideTxnDao(db: FinanceDatabase): TxnDao = db.txnDao()

    @Provides
    @Singleton
    fun provideRawMessageDao(db: FinanceDatabase): RawMessageDao = db.rawMessageDao()

    @Provides
    @Singleton
    fun provideCategoryRuleDao(db: FinanceDatabase): CategoryRuleDao = db.categoryRuleDao()

    @Provides
    @Singleton
    fun provideSharingDao(db: FinanceDatabase): SharingDao = db.sharingDao()
}
