package com.example.petu.feature.investments.data.db

import android.content.Context
import androidx.room.Room
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.util.UUID

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], manifest = Config.NONE)
class InvestmentsMigrationTest {
    private val context: Context get() = RuntimeEnvironment.getApplication()

    @Test
    fun `v1 to v2 preserves portfolio tables and adds capture audit table`() = runBlocking {
        val name = "investments-migration-${UUID.randomUUID()}"
        val resource = "com.example.petu.feature.investments.data.db.InvestmentsDatabase/2.json"
        val schema = javaClass.classLoader!!.getResourceAsStream(resource)!!
            .bufferedReader().use { Json.parseToJsonElement(it.readText()) }
            .jsonObject.getValue("database").jsonObject

        context.openOrCreateDatabase(name, Context.MODE_PRIVATE, null).use { db ->
            schema.getValue("entities").jsonArray
                .map { it.jsonObject }
                .filterNot { it.getValue("tableName").jsonPrimitive.content == "captured_message_records" }
                .forEach { entity ->
                    val table = entity.getValue("tableName").jsonPrimitive.content
                    db.execSQL(entity.getValue("createSql").jsonPrimitive.content.replace("${'$'}{TABLE_NAME}", table))
                    entity["indices"]?.jsonArray?.forEach { index ->
                        db.execSQL(index.jsonObject.getValue("createSql").jsonPrimitive.content.replace("${'$'}{TABLE_NAME}", table))
                    }
                }
            db.execSQL(
                "INSERT INTO instruments (id,type,name,currentValueMinor,totalInvestedMinor,isArchived,lastUpdatedAt,lastUpdateSource) " +
                    "VALUES (7,'BANK_BALANCE','Savings',123400,0,0,1000,'MANUAL')",
            )
            db.version = 1
        }

        val room = Room.databaseBuilder(context, InvestmentsDatabase::class.java, name)
            .addMigrations(MIGRATION_1_2)
            .allowMainThreadQueries()
            .build()
        try {
            val instrument = room.instrumentDao().getById(7)
            assertNotNull(instrument)
            assertEquals("Savings", instrument!!.name)
            assertEquals(123_400L, instrument.currentValueMinor)

            val db = room.openHelper.writableDatabase
            db.query("SELECT name FROM sqlite_master WHERE type='table' AND name='captured_message_records'").use {
                assertTrue(it.moveToFirst())
            }
            assertEquals(2, db.version)
        } finally {
            room.close()
            context.deleteDatabase(name)
        }
    }
}
