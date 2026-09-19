package com.example.petu.feature.finance.data.db

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.petu.feature.finance.data.model.Account
import com.example.petu.feature.finance.data.model.CategoryRule
import com.example.petu.feature.finance.data.model.RawMessageRecord
import com.example.petu.feature.finance.data.model.Txn
import com.example.petu.feature.finance.data.model.SavedPerson
import com.example.petu.feature.finance.data.model.PendingSplit
import com.example.petu.feature.finance.data.model.ReceivedSplit

@Database(
    entities = [Account::class, Txn::class, RawMessageRecord::class, CategoryRule::class, SavedPerson::class, PendingSplit::class, ReceivedSplit::class],
    version = 5,
    exportSchema = true,
)
@TypeConverters(FinanceConverters::class)
abstract class FinanceDatabase : RoomDatabase() {
    abstract fun accountDao(): AccountDao
    abstract fun txnDao(): TxnDao
    abstract fun rawMessageDao(): RawMessageDao
    abstract fun categoryRuleDao(): CategoryRuleDao
    abstract fun sharingDao(): SharingDao

    companion object {
        /** Seeds the default category-rule dictionary on a brand-new install (no upgrade path involved). */
        val onCreateCallback: Callback = object : Callback() {
            override fun onCreate(db: SupportSQLiteDatabase) {
                super.onCreate(db)
                db.insertCategoryRuleSeed()
            }
        }
    }
}

/**
 * v1 -> v2: adds provenance/dedupe fields for SMS/notification-derived transactions
 * (source, categorySource, merchantNormalized, currency, rawMessageHash on txns;
 * accountTail on accounts) plus two new tables for the ingestion pipeline
 * (raw_message_records, category_rules). Existing rows are unaffected in meaning -
 * they're implicitly manual, user-categorized entries (safe column defaults), and
 * merchant is backfilled into merchantNormalized so old rows are findable by the same
 * normalized-merchant lookup new ingested rows use.
 */
val MIGRATION_1_2: Migration = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE txns ADD COLUMN currency TEXT NOT NULL DEFAULT 'INR'")
        db.execSQL("ALTER TABLE txns ADD COLUMN merchantNormalized TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE txns ADD COLUMN categorySource TEXT NOT NULL DEFAULT 'USER'")
        db.execSQL("ALTER TABLE txns ADD COLUMN source TEXT NOT NULL DEFAULT 'MANUAL'")
        db.execSQL("ALTER TABLE txns ADD COLUMN rawMessageHash TEXT")
        db.execSQL("UPDATE txns SET merchantNormalized = UPPER(merchant)")

        db.execSQL("ALTER TABLE accounts ADD COLUMN accountTail TEXT")

        db.execSQL(
            "CREATE TABLE IF NOT EXISTS raw_message_records (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "sourceId TEXT NOT NULL, " +
                "sender TEXT NOT NULL, " +
                "body TEXT NOT NULL, " +
                "postedAt INTEGER NOT NULL, " +
                "contentHash TEXT NOT NULL, " +
                "resultingTxnId INTEGER, " +
                "status TEXT NOT NULL)",
        )
        db.execSQL(
            "CREATE UNIQUE INDEX IF NOT EXISTS index_raw_message_records_contentHash " +
                "ON raw_message_records(contentHash)",
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS index_raw_message_records_status " +
                "ON raw_message_records(status)",
        )

        db.execSQL(
            "CREATE TABLE IF NOT EXISTS category_rules (" +
                "merchantNormalized TEXT NOT NULL PRIMARY KEY, " +
                "category TEXT NOT NULL, " +
                "source TEXT NOT NULL)",
        )

        db.insertCategoryRuleSeed()
    }
}

/**
 * v2 -> v3: adds sourceApp (human-readable capture channel, e.g. "SMS"/"Google Pay" -
 * previously the notification-sender package name was incorrectly reused as the
 * merchant name when a merchant couldn't be parsed out of the message body) and
 * needsReview (true for ingestion-created txns where a field, usually merchant,
 * couldn't be confidently determined - previously such messages produced no txn at
 * all). Existing rows default to sourceApp=NULL/needsReview=0, i.e. unaffected.
 */
val MIGRATION_2_3: Migration = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE txns ADD COLUMN sourceApp TEXT")
        db.execSQL("ALTER TABLE txns ADD COLUMN needsReview INTEGER NOT NULL DEFAULT 0")
    }
}

/**
 * v3 -> v4: adds `Txn.sourceMessageBody` (the captured notification/SMS text, kept on
 * the txn itself so clearing the `raw_message_records` audit trail never removes a
 * transaction's own reference back to what it was created from) and
 * `Account.balanceSetAt` (null = balance never actually confirmed, parsed or manual -
 * previously an auto-created account with no balance-bearing message defaulted to a
 * displayed ₹0 that looked like a real balance but wasn't one). Existing accounts with
 * a non-zero balance are backfilled to "confirmed now", since a non-zero figure only
 * ever gets there via a real parsed balance; existing zero-balance accounts start
 * unset, which is the correct default for what's very likely an unset balance rather
 * than a genuinely-zero one.
 */
val MIGRATION_3_4: Migration = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE txns ADD COLUMN sourceMessageBody TEXT")
        db.execSQL("ALTER TABLE accounts ADD COLUMN balanceSetAt INTEGER")
        db.execSQL("UPDATE accounts SET balanceSetAt = ${System.currentTimeMillis()} WHERE balanceMinor != 0")
    }
}


/**
 * v4 -> v5: durable nearby people and queued shared expenses.
 * Existing finance rows are untouched; new split fields are nullable.
 */
val MIGRATION_4_5: Migration = object : Migration(4, 5) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE txns ADD COLUMN originalAmountMinor INTEGER")
        db.execSQL("ALTER TABLE txns ADD COLUMN splitGroupId TEXT")
        db.execSQL("ALTER TABLE txns ADD COLUMN splitInfoJson TEXT")
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_txns_splitGroupId ON txns(splitGroupId)")
        db.execSQL("CREATE TABLE IF NOT EXISTS saved_people (deviceId TEXT NOT NULL PRIMARY KEY, profileName TEXT NOT NULL, nickname TEXT NOT NULL, photoBase64 TEXT, isSaved INTEGER NOT NULL, lastSeenAt INTEGER NOT NULL)")
        db.execSQL("CREATE TABLE IF NOT EXISTS split_outbox (transferId TEXT NOT NULL PRIMARY KEY, groupId TEXT NOT NULL, recipientDeviceId TEXT NOT NULL, payloadJson TEXT NOT NULL, status TEXT NOT NULL, attempts INTEGER NOT NULL, nextAttemptAt INTEGER NOT NULL, lastError TEXT)")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_split_outbox_recipientDeviceId ON split_outbox(recipientDeviceId)")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_split_outbox_groupId ON split_outbox(groupId)")
        db.execSQL("CREATE TABLE IF NOT EXISTS split_receipts (transferId TEXT NOT NULL PRIMARY KEY, txnId INTEGER NOT NULL, receivedAt INTEGER NOT NULL)")
        db.insertCategoryRuleSeed()
    }
}
