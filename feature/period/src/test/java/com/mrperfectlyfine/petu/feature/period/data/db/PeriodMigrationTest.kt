package com.mrperfectlyfine.petu.feature.period.data.db

import android.content.Context
import androidx.room.Room
import java.time.LocalDate
import java.util.UUID
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], manifest = Config.NONE)
class PeriodMigrationTest {
    @Test fun `v1 own cycles symptoms and notes survive partner tables migration`() = runBlocking {
        val context: Context = RuntimeEnvironment.getApplication()
        val name = "period-migration-${UUID.randomUUID()}"
        val date = LocalDate.of(2026, 9, 1)
        val schema = javaClass.classLoader!!.getResourceAsStream("com.mrperfectlyfine.petu.feature.period.data.db.PeriodDatabase/1.json")!!
            .bufferedReader().use { Json.parseToJsonElement(it.readText()).jsonObject.getValue("database").jsonObject }
        context.openOrCreateDatabase(name, Context.MODE_PRIVATE, null).use { sql ->
            schema.getValue("entities").jsonArray.forEach { entity ->
                val table = entity.jsonObject.getValue("tableName").jsonPrimitive.content
                sql.execSQL(entity.jsonObject.getValue("createSql").jsonPrimitive.content.replace("${'$'}{TABLE_NAME}", table))
            }
            schema.getValue("setupQueries").jsonArray.forEach { sql.execSQL(it.jsonPrimitive.content) }
            sql.execSQL("INSERT INTO cycle_entries(id,startDate,endDate) VALUES(7,?,?)", arrayOf(date.toEpochDay(), date.plusDays(4).toEpochDay()))
            sql.execSQL("INSERT INTO symptom_logs(id,date,tag,note) VALUES(9,?,'FATIGUE','Saved note')", arrayOf(date.toEpochDay()))
            sql.version = 1
        }
        val db = Room.databaseBuilder(context, PeriodDatabase::class.java, name).addMigrations(PERIOD_MIGRATION_1_2).allowMainThreadQueries().build()
        try {
            assertEquals(date, db.cycleEntryDao().getById(7)!!.startDate)
            assertEquals("Saved note", db.symptomLogDao().getAllSnapshot().single().note)
            assertTrue(db.partnerDao().links().isEmpty())
            assertTrue(db.partnerDao().outbox().isEmpty())
            assertEquals(2, db.openHelper.writableDatabase.version)
        } finally { db.close(); context.deleteDatabase(name) }
    }
}
