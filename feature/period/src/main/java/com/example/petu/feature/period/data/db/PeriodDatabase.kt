package com.example.petu.feature.period.data.db

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import com.example.petu.feature.period.data.model.CycleEntry
import com.example.petu.feature.period.data.model.SymptomLog

@Database(entities = [CycleEntry::class, SymptomLog::class], version = 1, exportSchema = false)
@TypeConverters(PeriodConverters::class)
abstract class PeriodDatabase : RoomDatabase() {
    abstract fun cycleEntryDao(): CycleEntryDao
    abstract fun symptomLogDao(): SymptomLogDao
}
