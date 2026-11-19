package com.mrperfectlyfine.petu.feature.finance.data.db

import android.content.Context
import androidx.room.Room
import com.mrperfectlyfine.petu.feature.finance.domain.split.*
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.util.UUID

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], manifest = Config.NONE)
class FinanceMigrationTest {
    private val context: Context get() = RuntimeEnvironment.getApplication()

    private fun createV4(name: String, variant: Int, schemaVersion: Int = 4) {
        val resource = "com.mrperfectlyfine.petu.feature.finance.data.db.FinanceDatabase/$schemaVersion.json"
        val schema = javaClass.classLoader!!.getResourceAsStream(resource)!!.bufferedReader().use { Json.parseToJsonElement(it.readText()) }
            .jsonObject.getValue("database").jsonObject
        context.openOrCreateDatabase(name, Context.MODE_PRIVATE, null).use { db ->
            schema.getValue("entities").jsonArray.forEach { entity ->
                val item = entity.jsonObject
                val table = item.getValue("tableName").jsonPrimitive.content
                db.execSQL(item.getValue("createSql").jsonPrimitive.content.replace("${'$'}{TABLE_NAME}", table))
                item["indices"]?.jsonArray?.forEach { index ->
                    db.execSQL(index.jsonObject.getValue("createSql").jsonPrimitive.content.replace("${'$'}{TABLE_NAME}", table))
                }
            }
            schema.getValue("setupQueries").jsonArray.forEach { db.execSQL(it.jsonPrimitive.content) }
            db.execSQL("INSERT INTO accounts (id,name,type,balanceMinor,balanceSetAt,isArchived,accountTail) VALUES (7,'SBI Card','BANK',10000,1234,0,'9317')")
            db.execSQL("INSERT INTO txns (id,accountId,amountMinor,direction,merchant,category,occurredAt,sourceMessageBody) VALUES (9,7,33920,'DEBIT','Dinner','OTHER',10000,'Original message')")
            db.execSQL("INSERT INTO category_rules VALUES ('AIRTEL','OTHER','USER')")
            if (variant == 94) {
                db.execSQL("ALTER TABLE txns ADD COLUMN splitPlanJson TEXT")
                db.execSQL("UPDATE txns SET splitPlanJson = '{\"selfPercent\":50,\"peers\":[{\"peerId\":\"old-id\",\"displayName\":\"Rahul\",\"percent\":50}]}'")
            } else if (variant == 97) {
                db.execSQL("ALTER TABLE txns ADD COLUMN originalAmountMinor INTEGER")
                db.execSQL("ALTER TABLE txns ADD COLUMN splitGroupId TEXT")
                db.execSQL("ALTER TABLE txns ADD COLUMN splitInfoJson TEXT")
                db.execSQL("CREATE UNIQUE INDEX index_txns_splitGroupId ON txns(splitGroupId)")
                db.execSQL("CREATE TABLE saved_people (deviceId TEXT NOT NULL PRIMARY KEY,profileName TEXT NOT NULL,nickname TEXT NOT NULL,photoBase64 TEXT,isSaved INTEGER NOT NULL,lastSeenAt INTEGER NOT NULL)")
                db.execSQL("CREATE TABLE split_outbox (transferId TEXT NOT NULL PRIMARY KEY,groupId TEXT NOT NULL,recipientDeviceId TEXT NOT NULL,payloadJson TEXT NOT NULL,status TEXT NOT NULL,attempts INTEGER NOT NULL,nextAttemptAt INTEGER NOT NULL,lastError TEXT)")
                db.execSQL("CREATE INDEX index_split_outbox_recipientDeviceId ON split_outbox(recipientDeviceId)")
                db.execSQL("CREATE INDEX index_split_outbox_groupId ON split_outbox(groupId)")
                db.execSQL("CREATE TABLE split_receipts (transferId TEXT NOT NULL PRIMARY KEY,txnId INTEGER NOT NULL,receivedAt INTEGER NOT NULL)")
                db.execSQL("INSERT INTO split_receipts VALUES ('existing-receipt',9,1234)")
                db.execSQL("UPDATE txns SET amountMinor = 16960, originalAmountMinor = 33920")
            }
            db.version = if (schemaVersion != 4) schemaVersion else if (variant == 0) 4 else 5
        }
    }

    private fun checkUpgrade(variant: Int) = runBlocking {
        val name = "finance-migration-${UUID.randomUUID()}"
        createV4(name, variant)
        val room = Room.databaseBuilder(context, FinanceDatabase::class.java, name)
            .addMigrations(MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9, MIGRATION_9_10, MIGRATION_10_11, MIGRATION_11_12, MIGRATION_12_13, MIGRATION_13_14, MIGRATION_14_15, MIGRATION_15_16).allowMainThreadQueries().build()
        try {
            // Opening runs Room's generated schema validation in addition to our assertions.
            val txn = room.txnDao().getById(9)!!
            assertEquals(if (variant == 97) 16_960L else 33_920L, txn.amountMinor)
            assertEquals("Original message", txn.sourceMessageBody)
            assertEquals("SBI Card", room.accountDao().getAllSnapshot().single().name)
            assertEquals("USER", room.categoryRuleDao().get("AIRTEL")!!.source.name)
            if (variant == 94) assertTrue(txn.splitPlanJson!!.contains("Rahul"))
            if (variant == 97) {
                assertEquals(33_920L, txn.originalAmountMinor)
                assertNull(room.sharingDao().receipt("existing-receipt")!!.payloadDigest)
                assertNull(room.sharingDao().receipt("existing-receipt")!!.revisionJson)
            }
            assertNull(room.peopleDao().peopleSnapshot().firstOrNull()?.publicKey)
            assertNull(txn.aiAnalysisStatus)
            assertNull(txn.aiModelId)
            assertNull(txn.aiJobId)
            assertNull(txn.aiAnalysisError)
            assertEquals(10_000L, txn.originalOccurredAtEpochMs)
            assertNull(txn.customCategory)
            assertNull(txn.categoryUsedAtEpochMs)
            assertNull(txn.sourceCurrency)
            assertNull(txn.sourceAmountMinor)
            assertNull(txn.sourceId)
            assertNull(txn.sourceSender)
            assertNull(txn.analysisRuleJson)
            assertTrue(room.analysisRuleDao().snapshot().isEmpty())
            assertTrue(room.analysisRuleDao().versionsSnapshot().isEmpty())
            assertEquals(16, room.openHelper.writableDatabase.version)
        } finally { room.close(); context.deleteDatabase(name) }
    }
    @Test fun `v4 upgrade retains existing finance records`() = checkUpgrade(0)
    @Test fun `PR 94 v5 upgrade preserves local split plan`() = checkUpgrade(94)
    @Test fun `provisional PR 97 v5 upgrade retains shares and receipts`() = checkUpgrade(97)

    @Test fun `v13 upgrade retains an existing replay receipt and adds nullable revision metadata`() = runBlocking {
        val name = "finance-v13-${UUID.randomUUID()}"
        createV4(name, 0, schemaVersion = 13)
        context.openOrCreateDatabase(name, Context.MODE_PRIVATE, null).use {
            it.execSQL("INSERT INTO split_receipts(transferId,txnId,receivedAt,payloadDigest) VALUES ('legacy',9,1234,'digest')")
        }
        val room = Room.databaseBuilder(context, FinanceDatabase::class.java, name)
            .addMigrations(MIGRATION_13_14, MIGRATION_14_15, MIGRATION_15_16).allowMainThreadQueries().build()
        try {
            assertEquals(16, room.openHelper.writableDatabase.version)
            assertEquals(33_920L, room.txnDao().getById(9)!!.amountMinor)
            val receipt = room.sharingDao().receipt("legacy")!!
            assertEquals("digest", receipt.payloadDigest)
            assertNull(receipt.revisionJson)
        } finally { room.close(); context.deleteDatabase(name) }
    }

    @Test fun `v13 migration backfills the matching latest received revision before ledger deletion`() = runBlocking {
        val name = "finance-receipts-${UUID.randomUUID()}"
        createV4(name, 0, schemaVersion = 13)
        val sender = "00000000-0000-0000-0000-000000000001"
        val recipient = "00000000-0000-0000-0000-000000000002"
        val group = "00000000-0000-0000-0000-000000000003"
        val split = SplitInfo(group, 100L, sender, "Alice", participants = listOf(
            SplitPerson(sender, "Alice", amountMinor = 100),
            SplitPerson(recipient, "Bob", amountMinor = 0, included = false)), revision = 2)
        context.openOrCreateDatabase(name, Context.MODE_PRIVATE, null).use {
            it.execSQL("UPDATE txns SET source = 'NEARBY_SPLIT', amountMinor = 0, originalAmountMinor = 100, splitGroupId = ?, splitInfoJson = ? WHERE id = 9",
                arrayOf(group, splitJson.encodeToString(SplitInfo.serializer(), split)))
            it.execSQL("INSERT INTO split_receipts(transferId,txnId,receivedAt) VALUES (?,9,1)", arrayOf("$group:$recipient"))
            it.execSQL("INSERT INTO split_receipts(transferId,txnId,receivedAt) VALUES (?,9,2)", arrayOf(split.transferIdFor(recipient)))
        }
        val room = Room.databaseBuilder(context, FinanceDatabase::class.java, name)
            .addMigrations(MIGRATION_13_14, MIGRATION_14_15, MIGRATION_15_16).allowMainThreadQueries().build()
        try {
            assertNull(room.sharingDao().receipt("$group:$recipient")!!.revisionJson)
            val receipt = room.sharingDao().receipt(split.transferIdFor(recipient))!!
            val metadata = splitJson.decodeFromString(ReceivedSplitRevision.serializer(), receipt.revisionJson!!)
            assertEquals(2, metadata.revision)
            assertEquals(sender, metadata.senderDeviceId)
            room.txnDao().deleteById(9)
            assertEquals(receipt, room.sharingDao().revisionsForGroup("$group:%").single())
        } finally { room.close(); context.deleteDatabase(name) }
    }
    @Test fun `v14 migration preserves existing rules and adds nullable account mapping`() = runBlocking {
        val name = "finance-account-${UUID.randomUUID()}"
        createV4(name, 0, schemaVersion = 14)
        context.openOrCreateDatabase(name, Context.MODE_PRIVATE, null).use {
            it.execSQL("INSERT INTO analysis_rules(id,name,scope,matchText,fields,prompt,exampleMessage,enabled,priority,revision,createdAtEpochMs,updatedAtEpochMs) VALUES ('wallet','Swiggy','FORMAT','swiggy','title','Title: Swiggy','swiggy',1,0,1,1,1)")
        }
        val room = Room.databaseBuilder(context, FinanceDatabase::class.java, name).addMigrations(MIGRATION_14_15, MIGRATION_15_16).allowMainThreadQueries().build()
        try {
            val rule = room.analysisRuleDao().snapshot().single()
            assertNull(rule.accountId)
            room.analysisRuleDao().upsert(rule.copy(accountId = 7))
            assertEquals(7L, room.analysisRuleDao().snapshot().single().accountId)
            assertEquals("SBI Card", room.accountDao().getAllSnapshot().single().name)
        } finally { room.close(); context.deleteDatabase(name) }
    }

}
