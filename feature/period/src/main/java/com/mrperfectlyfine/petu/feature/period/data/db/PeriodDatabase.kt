package com.mrperfectlyfine.petu.feature.period.data.db

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import com.mrperfectlyfine.petu.feature.period.data.model.CycleEntry
import com.mrperfectlyfine.petu.feature.period.data.model.SymptomLog
import com.mrperfectlyfine.petu.feature.period.data.model.PeriodPartnerLink
import com.mrperfectlyfine.petu.feature.period.data.model.PeriodPartnerRecord
import com.mrperfectlyfine.petu.feature.period.data.model.PeriodPartnerSentRecord
import com.mrperfectlyfine.petu.feature.period.data.model.PeriodPartnerDelivery
import com.mrperfectlyfine.petu.feature.period.data.model.PeriodPartnerReceipt
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(entities = [CycleEntry::class, SymptomLog::class, PeriodPartnerLink::class,
    PeriodPartnerRecord::class, PeriodPartnerSentRecord::class, PeriodPartnerDelivery::class,
    PeriodPartnerReceipt::class], version = 2, exportSchema = true)
@TypeConverters(PeriodConverters::class)
abstract class PeriodDatabase : RoomDatabase() {
    abstract fun cycleEntryDao(): CycleEntryDao
    abstract fun symptomLogDao(): SymptomLogDao
    abstract fun partnerDao(): PeriodPartnerDao
}

val PERIOD_MIGRATION_1_2: Migration = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS period_partner_links (linkId TEXT NOT NULL PRIMARY KEY, localDeviceId TEXT NOT NULL, peerDeviceId TEXT NOT NULL, peerName TEXT NOT NULL, peerPublicKey TEXT NOT NULL, localStreamId TEXT NOT NULL, peerStreamId TEXT, status TEXT NOT NULL, localSharing INTEGER NOT NULL, localConsentRevision INTEGER NOT NULL, remoteSharing INTEGER NOT NULL, remoteConsentRevision INTEGER NOT NULL, nextDataRevision INTEGER NOT NULL)")
        db.execSQL("CREATE TABLE IF NOT EXISTS period_partner_records (linkId TEXT NOT NULL, recordKey TEXT NOT NULL, revision INTEGER NOT NULL, contentJson TEXT, PRIMARY KEY(linkId,recordKey))")
        db.execSQL("CREATE TABLE IF NOT EXISTS period_partner_sent (linkId TEXT NOT NULL, recordKey TEXT NOT NULL, consentRevision INTEGER NOT NULL, contentJson TEXT, error TEXT, PRIMARY KEY(linkId,recordKey))")
        db.execSQL("CREATE TABLE IF NOT EXISTS period_partner_outbox (transferId TEXT NOT NULL PRIMARY KEY, linkId TEXT NOT NULL, senderDeviceId TEXT NOT NULL, recipientDeviceId TEXT NOT NULL, payloadJson TEXT NOT NULL, queueOrder INTEGER NOT NULL, status TEXT NOT NULL, error TEXT)")
        db.execSQL("CREATE TABLE IF NOT EXISTS period_partner_receipts (transferId TEXT NOT NULL PRIMARY KEY, linkId TEXT NOT NULL, digest TEXT NOT NULL)")
    }
}
