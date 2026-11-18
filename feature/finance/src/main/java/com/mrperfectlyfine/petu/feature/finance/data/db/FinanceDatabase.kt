package com.mrperfectlyfine.petu.feature.finance.data.db

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.mrperfectlyfine.petu.core.sharing.data.db.PeopleDao
import com.mrperfectlyfine.petu.feature.finance.data.model.Account
import com.mrperfectlyfine.petu.feature.finance.data.model.CategoryRule
import com.mrperfectlyfine.petu.feature.finance.data.model.RawMessageRecord
import com.mrperfectlyfine.petu.feature.finance.data.model.SplitSettlement
import com.mrperfectlyfine.petu.feature.finance.data.model.Txn
import com.mrperfectlyfine.petu.core.sharing.data.model.SavedPerson
import com.mrperfectlyfine.petu.feature.finance.data.model.PendingSplit
import com.mrperfectlyfine.petu.feature.finance.data.model.ReceivedSplit
import com.mrperfectlyfine.petu.feature.finance.data.model.AnalysisRule
import com.mrperfectlyfine.petu.feature.finance.data.model.AnalysisRuleVersion
import com.mrperfectlyfine.petu.feature.finance.data.model.AnalysisRulePreview
import com.mrperfectlyfine.petu.feature.finance.domain.split.forReceipt

@Database(entities = [Account::class, Txn::class, RawMessageRecord::class, CategoryRule::class,
    SavedPerson::class, PendingSplit::class, ReceivedSplit::class, AnalysisRule::class,
    AnalysisRuleVersion::class, AnalysisRulePreview::class, SplitSettlement::class], version = 16, exportSchema = true)
@TypeConverters(FinanceConverters::class)
abstract class FinanceDatabase : RoomDatabase() {
    abstract fun accountDao(): AccountDao
    abstract fun txnDao(): TxnDao
    abstract fun rawMessageDao(): RawMessageDao
    abstract fun categoryRuleDao(): CategoryRuleDao
    abstract fun settlementDao(): SplitSettlementDao
    abstract fun sharingDao(): SharingDao
    abstract fun peopleDao(): PeopleDao
    abstract fun analysisRuleDao(): AnalysisRuleDao
    companion object {
        val onCreateCallback: Callback = object : Callback() {
            override fun onCreate(db: SupportSQLiteDatabase) { db.insertCategoryRuleSeed() }
        }
    }
}

val MIGRATION_1_2: Migration = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE txns ADD COLUMN currency TEXT NOT NULL DEFAULT 'INR'")
        db.execSQL("ALTER TABLE txns ADD COLUMN merchantNormalized TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE txns ADD COLUMN categorySource TEXT NOT NULL DEFAULT 'USER'")
        db.execSQL("ALTER TABLE txns ADD COLUMN source TEXT NOT NULL DEFAULT 'MANUAL'")
        db.execSQL("ALTER TABLE txns ADD COLUMN rawMessageHash TEXT")
        db.execSQL("UPDATE txns SET merchantNormalized = UPPER(merchant)")
        db.execSQL("ALTER TABLE accounts ADD COLUMN accountTail TEXT")
        db.execSQL("CREATE TABLE IF NOT EXISTS raw_message_records (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
            "sourceId TEXT NOT NULL, sender TEXT NOT NULL, body TEXT NOT NULL, postedAt INTEGER NOT NULL, " +
            "contentHash TEXT NOT NULL, resultingTxnId INTEGER, status TEXT NOT NULL)")
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_raw_message_records_contentHash ON raw_message_records(contentHash)")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_raw_message_records_status ON raw_message_records(status)")
        db.execSQL("CREATE TABLE IF NOT EXISTS category_rules (merchantNormalized TEXT NOT NULL PRIMARY KEY, category TEXT NOT NULL, source TEXT NOT NULL)")
        db.insertCategoryRuleSeed()
    }
}
val MIGRATION_2_3: Migration = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE txns ADD COLUMN sourceApp TEXT")
        db.execSQL("ALTER TABLE txns ADD COLUMN needsReview INTEGER NOT NULL DEFAULT 0")
    }
}
val MIGRATION_3_4: Migration = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE txns ADD COLUMN sourceMessageBody TEXT")
        db.execSQL("ALTER TABLE accounts ADD COLUMN balanceSetAt INTEGER")
        db.execSQL("UPDATE accounts SET balanceSetAt = ${System.currentTimeMillis()} WHERE balanceMinor != 0")
    }
}
/** PR #94's v5 schema is preserved, rather than reusing its version for a different schema. */
val MIGRATION_4_5: Migration = object : Migration(4, 5) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE txns ADD COLUMN splitPlanJson TEXT")
        db.insertCategoryRuleSeed()
    }
}

/** Accept both PR #94's v5 and PR #97's provisional v5; never destructively reset finance data. */
val MIGRATION_5_6: Migration = object : Migration(5, 6) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.addColumnIfMissing("txns", "splitPlanJson", "TEXT")
        db.addColumnIfMissing("txns", "originalAmountMinor", "INTEGER")
        db.addColumnIfMissing("txns", "splitGroupId", "TEXT")
        db.addColumnIfMissing("txns", "splitInfoJson", "TEXT")
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_txns_splitGroupId ON txns(splitGroupId)")
        db.execSQL("CREATE TABLE IF NOT EXISTS saved_people (deviceId TEXT NOT NULL PRIMARY KEY, profileName TEXT NOT NULL, nickname TEXT NOT NULL, photoBase64 TEXT, isSaved INTEGER NOT NULL, lastSeenAt INTEGER NOT NULL)")
        db.execSQL("CREATE TABLE IF NOT EXISTS split_outbox (transferId TEXT NOT NULL PRIMARY KEY, groupId TEXT NOT NULL, recipientDeviceId TEXT NOT NULL, payloadJson TEXT NOT NULL, status TEXT NOT NULL, attempts INTEGER NOT NULL, nextAttemptAt INTEGER NOT NULL, lastError TEXT)")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_split_outbox_recipientDeviceId ON split_outbox(recipientDeviceId)")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_split_outbox_groupId ON split_outbox(groupId)")
        db.execSQL("CREATE TABLE IF NOT EXISTS split_receipts (transferId TEXT NOT NULL PRIMARY KEY, txnId INTEGER NOT NULL, receivedAt INTEGER NOT NULL, payloadDigest TEXT)")
        db.addColumnIfMissing("split_receipts", "payloadDigest", "TEXT")
        db.insertCategoryRuleSeed()
    }
}

val MIGRATION_6_7: Migration = object : Migration(6, 7) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE saved_people ADD COLUMN publicKey TEXT")
    }
}

private fun SupportSQLiteDatabase.addColumnIfMissing(table: String, column: String, type: String) {
    val exists = query("PRAGMA table_info($table)").use { cursor ->
        val index = cursor.getColumnIndexOrThrow("name")
        var found = false
        while (cursor.moveToNext()) if (cursor.getString(index) == column) found = true
        found
    }
    if (!exists) execSQL("ALTER TABLE $table ADD COLUMN $column $type")
}


val MIGRATION_7_8: Migration = object : Migration(7, 8) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE txns ADD COLUMN aiAnalysisStatus TEXT")
        db.execSQL("ALTER TABLE txns ADD COLUMN aiModelId TEXT")
        db.execSQL("ALTER TABLE txns ADD COLUMN aiJobId TEXT")
        db.execSQL("ALTER TABLE txns ADD COLUMN aiAnalysisError TEXT")
    }
}


val MIGRATION_8_9: Migration = object : Migration(8, 9) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE txns ADD COLUMN originalOccurredAtEpochMs INTEGER")
        db.execSQL("UPDATE txns SET originalOccurredAtEpochMs = occurredAt WHERE originalOccurredAtEpochMs IS NULL")
    }
}


val MIGRATION_9_10: Migration = object : Migration(9, 10) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE txns ADD COLUMN customCategory TEXT")
        db.execSQL("ALTER TABLE raw_message_records ADD COLUMN sourceLabel TEXT")
    }
}

val MIGRATION_10_11: Migration = object : Migration(10, 11) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE txns ADD COLUMN categoryUsedAtEpochMs INTEGER")
    }
}


val MIGRATION_11_12: Migration = object : Migration(11, 12) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE txns ADD COLUMN sourceCurrency TEXT")
        db.execSQL("ALTER TABLE txns ADD COLUMN sourceAmountMinor INTEGER")
    }
}

val MIGRATION_12_13: Migration = object : Migration(12, 13) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE txns ADD COLUMN sourceId TEXT")
        db.execSQL("ALTER TABLE txns ADD COLUMN sourceSender TEXT")
        db.execSQL("ALTER TABLE txns ADD COLUMN analysisRuleJson TEXT")
        db.execSQL("CREATE TABLE IF NOT EXISTS analysis_rules (id TEXT NOT NULL PRIMARY KEY, name TEXT NOT NULL, scope TEXT NOT NULL, sourceId TEXT, sender TEXT, matchText TEXT NOT NULL, fields TEXT NOT NULL, prompt TEXT NOT NULL, exampleMessage TEXT NOT NULL, enabled INTEGER NOT NULL, priority INTEGER NOT NULL, revision INTEGER NOT NULL, createdAtEpochMs INTEGER NOT NULL, updatedAtEpochMs INTEGER NOT NULL)")
        db.execSQL("CREATE TABLE IF NOT EXISTS analysis_rule_versions (id TEXT NOT NULL PRIMARY KEY, ruleId TEXT NOT NULL, revision INTEGER NOT NULL, snapshotJson TEXT NOT NULL)")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_analysis_rule_versions_ruleId ON analysis_rule_versions(ruleId)")
        db.execSQL("CREATE TABLE IF NOT EXISTS analysis_rule_previews (id TEXT NOT NULL PRIMARY KEY, ruleJson TEXT NOT NULL, modelId TEXT NOT NULL, postedAtEpochMs INTEGER NOT NULL, status TEXT NOT NULL, resultJson TEXT, error TEXT)")
    }
}

val MIGRATION_14_15: Migration = object : Migration(14, 15) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE analysis_rules ADD COLUMN accountId INTEGER")
    }
}

val MIGRATION_13_14: Migration = object : Migration(13, 14) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE split_receipts ADD COLUMN revisionJson TEXT")
        val revisions = mutableMapOf<Long, com.mrperfectlyfine.petu.feature.finance.domain.split.ReceivedSplitRevision?>()
        db.query("SELECT r.transferId, r.txnId, t.splitInfoJson FROM split_receipts r JOIN txns t ON t.id = r.txnId WHERE t.source = 'NEARBY_SPLIT' AND t.splitInfoJson IS NOT NULL").use { rows ->
            while (rows.moveToNext()) {
                val transferId = rows.getString(0)
                val txnId = rows.getLong(1)
                val revision = revisions.getOrPut(txnId) {
                    com.mrperfectlyfine.petu.feature.finance.domain.split.receivedRevisionFromSplit(rows.getString(2))
                }
                val metadata = revision?.forReceipt(transferId) ?: continue
                db.execSQL("UPDATE split_receipts SET revisionJson = ? WHERE transferId = ?", arrayOf(metadata, transferId))
            }
        }
    }
}

val MIGRATION_15_16: Migration = object : Migration(15, 16) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS split_settlements (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, peerId TEXT NOT NULL, peerName TEXT NOT NULL, recordedAtEpochMs INTEGER NOT NULL, shares TEXT NOT NULL)")
    }
}
