package com.example.petu.feature.investments.data.db

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import com.example.petu.feature.investments.data.model.Instrument
import com.example.petu.feature.investments.data.model.Liability
import com.example.petu.feature.investments.data.model.ValuationSnapshot

@Database(
    entities = [Instrument::class, Liability::class, ValuationSnapshot::class],
    version = 1,
    exportSchema = true,
)
@TypeConverters(InvestmentsConverters::class)
abstract class InvestmentsDatabase : RoomDatabase() {
    abstract fun instrumentDao(): InstrumentDao
    abstract fun liabilityDao(): LiabilityDao
    abstract fun valuationSnapshotDao(): ValuationSnapshotDao
}
