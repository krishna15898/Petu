package com.example.petu.core.di

import com.example.petu.core.sharing.data.db.PeopleDao
import com.example.petu.feature.finance.data.db.FinanceDatabase
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/** Keep the existing People rows and trust pins in their upgrade-compatible store. */
@Module
@InstallIn(SingletonComponent::class)
object PeopleStorageModule {
    @Provides
    @Singleton
    fun providePeopleDao(database: FinanceDatabase): PeopleDao = database.peopleDao()
}
