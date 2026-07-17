package com.example.petu.feature.finance.data.db

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import com.example.petu.feature.finance.data.model.Account
import com.example.petu.feature.finance.data.model.Txn

@Database(entities = [Account::class, Txn::class], version = 1, exportSchema = false)
@TypeConverters(FinanceConverters::class)
abstract class FinanceDatabase : RoomDatabase() {
    abstract fun accountDao(): AccountDao
    abstract fun txnDao(): TxnDao
}
