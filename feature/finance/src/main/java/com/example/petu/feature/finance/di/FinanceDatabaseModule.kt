package com.example.petu.feature.finance.di

import android.content.Context
import com.example.petu.core.database.buildPetuDatabase
import com.example.petu.feature.finance.data.db.AccountDao
import com.example.petu.feature.finance.data.db.FinanceDatabase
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
        context.buildPetuDatabase(name = "finance_database")

    @Provides
    @Singleton
    fun provideAccountDao(db: FinanceDatabase): AccountDao = db.accountDao()

    @Provides
    @Singleton
    fun provideTxnDao(db: FinanceDatabase): TxnDao = db.txnDao()
}
