package com.example.petu.feature.investments.data.db

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.petu.feature.investments.data.model.CapturedMessageRecord
import com.example.petu.feature.investments.data.model.Instrument
import com.example.petu.feature.investments.data.model.Liability
import com.example.petu.feature.investments.data.model.ValuationSnapshot

@Database(
    entities = [Instrument::class, Liability::class, ValuationSnapshot::class, CapturedMessageRecord::class],
    version = 2,
    exportSchema = true,
)
@TypeConverters(InvestmentsConverters::class)
abstract class InvestmentsDatabase : RoomDatabase() {
    abstract fun instrumentDao(): InstrumentDao
    abstract fun liabilityDao(): LiabilityDao
    abstract fun valuationSnapshotDao(): ValuationSnapshotDao
    abstract fun capturedMessageDao(): CapturedMessageDao
}

/**
 * v1 -> v2: adds the ingestion pipeline's audit/dedupe table (PR5) - `instruments`/
 * `liabilities`/`valuation_snapshots` are unaffected, since nothing in PR1-PR4 needed
 * this table yet.
 */
val MIGRATION_1_2: Migration = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS captured_message_records (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "sourceId TEXT NOT NULL, " +
                "sender TEXT NOT NULL, " +
                "body TEXT NOT NULL, " +
                "postedAt INTEGER NOT NULL, " +
                "contentHash TEXT NOT NULL, " +
                "resultingOwnerType TEXT, " +
                "resultingOwnerId INTEGER, " +
                "appliedAmountMinor INTEGER, " +
                "status TEXT NOT NULL)",
        )
        db.execSQL(
            "CREATE UNIQUE INDEX IF NOT EXISTS index_captured_message_records_contentHash " +
                "ON captured_message_records(contentHash)",
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS index_captured_message_records_status " +
                "ON captured_message_records(status)",
        )
    }
}
