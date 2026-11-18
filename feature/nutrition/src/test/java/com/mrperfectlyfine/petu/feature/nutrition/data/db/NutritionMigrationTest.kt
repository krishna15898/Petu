package com.mrperfectlyfine.petu.feature.nutrition.data.db

import android.content.Context
import androidx.room.Room
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.util.UUID

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], manifest = Config.NONE)
class NutritionMigrationTest {
    private val context: Context get() = RuntimeEnvironment.getApplication()

    private fun createHistoricalDatabase(name: String, version: Int) {
        context.openOrCreateDatabase(name, Context.MODE_PRIVATE, null).use { db ->
            val imageColumn = if (version >= 3) "imageFileName TEXT" else "imageFileName TEXT NOT NULL"
            val fitbitColumn = if (version >= 4) ", fitbitLogId INTEGER" else ""
            db.execSQL(
                "CREATE TABLE logged_meals (" +
                    "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, foodName TEXT NOT NULL, " +
                    "$imageColumn, timestamp INTEGER NOT NULL, nutrients TEXT NOT NULL$fitbitColumn)",
            )
            if (version >= 2) {
                db.execSQL("CREATE TABLE nutrition_targets (name TEXT NOT NULL PRIMARY KEY, targetAmount REAL NOT NULL)")
                db.execSQL("INSERT INTO nutrition_targets VALUES ('Calories', 2200.0)")
            }
            if (version >= 5) {
                db.execSQL(
                    "CREATE TABLE saved_meals (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, name TEXT NOT NULL, " +
                        "imageUrl TEXT, nutrients TEXT NOT NULL, calories REAL NOT NULL, protein REAL NOT NULL, " +
                        "carbs REAL NOT NULL, fat REAL NOT NULL)",
                )
            }
            val fitbitValue = if (version >= 4) ", 77" else ""
            val columns = if (version >= 4) "(id,foodName,imageFileName,timestamp,nutrients,fitbitLogId)" else
                "(id,foodName,imageFileName,timestamp,nutrients)"
            db.execSQL("INSERT INTO logged_meals $columns VALUES (1,'Breakfast','meal.jpg',1234,'[]'$fitbitValue)")
            if (version >= 6) {
                listOf("analysisStatus", "analysisInputText", "analysisModelId", "analysisJobId", "analysisError")
                    .forEach { db.execSQL("ALTER TABLE logged_meals ADD COLUMN $it TEXT") }
            }
            if (version >= 7) db.execSQL("CREATE TABLE fitbit_meal_deletions (logId INTEGER NOT NULL, attempts INTEGER NOT NULL, PRIMARY KEY(logId))")
            if (version >= 8) db.execSQL("ALTER TABLE logged_meals ADD COLUMN analysisEditInstruction TEXT")
            if (version >= 9) {
                db.execSQL("ALTER TABLE logged_meals ADD COLUMN fitbitSyncError TEXT")
                db.execSQL("ALTER TABLE logged_meals ADD COLUMN fitbitSyncAttemptId TEXT")
            }
            if (version >= 10) db.execSQL("CREATE TABLE nutrition_target_jobs (id INTEGER NOT NULL, jobId TEXT NOT NULL, modelId TEXT NOT NULL, profileJson TEXT NOT NULL, baselineTargetsJson TEXT NOT NULL, status TEXT NOT NULL, error TEXT, PRIMARY KEY(id))")
            if (version >= 11) {
                listOf("googleHealthLogName", "googleHealthWriteState", "googleHealthOperationName")
                    .forEach { db.execSQL("ALTER TABLE logged_meals ADD COLUMN $it TEXT DEFAULT NULL") }
                db.execSQL("CREATE TABLE google_health_uploads (attemptId TEXT NOT NULL, foodName TEXT NOT NULL, timestamp INTEGER NOT NULL, accountId TEXT, operationName TEXT, PRIMARY KEY(attemptId))")
                db.execSQL("CREATE TABLE google_health_meal_deletions (logId TEXT NOT NULL, attempts INTEGER NOT NULL, PRIMARY KEY(logId))")
                db.execSQL("INSERT INTO saved_meals (id, name, nutrients, calories, protein, carbs, fat) VALUES (1, 'Favourite breakfast', '[]', 140, 8, 16, 5)")
            }
            db.version = version
        }
    }

    private fun assertUpgradeFrom(origin: Int) {
        val name = "nutrition-migration-$origin-${UUID.randomUUID()}"
        createHistoricalDatabase(name, origin)
        val room = Room.databaseBuilder(context, AppDatabase::class.java, name)
            .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6,
                MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9, MIGRATION_9_10, MIGRATION_10_11, MIGRATION_11_12)
            .allowMainThreadQueries()
            .build()
        try {
            val db = room.openHelper.writableDatabase
            db.query("SELECT count(*) FROM fitbit_meal_deletions").use { cursor ->
                assertTrue(cursor.moveToFirst()); assertEquals(0, cursor.getInt(0))
            }
            db.query("SELECT foodName,imageFileName,fitbitLogId FROM logged_meals WHERE id=1").use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals("Breakfast", cursor.getString(0))
                assertEquals("meal.jpg", cursor.getString(1))
                if (origin >= 4) assertEquals(77L, cursor.getLong(2)) else assertTrue(cursor.isNull(2))
            }
            if (origin >= 2) {
                db.query("SELECT targetAmount FROM nutrition_targets WHERE name='Calories'").use { cursor ->
                    assertTrue(cursor.moveToFirst())
                    assertEquals(2200.0, cursor.getDouble(0), 0.0)
                }
            }
            db.query("SELECT analysisStatus,analysisInputText,analysisModelId,analysisJobId,analysisError,analysisEditInstruction,fitbitSyncError,fitbitSyncAttemptId FROM logged_meals WHERE id=1").use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertTrue(cursor.isNull(0))
                assertTrue(cursor.isNull(1))
                assertTrue(cursor.isNull(2))
                assertTrue(cursor.isNull(3))
                assertTrue(cursor.isNull(4))
                assertTrue(cursor.isNull(5))
                assertTrue(cursor.isNull(6))
                assertTrue(cursor.isNull(7))
            }
            db.query("PRAGMA table_info(logged_meals)").use { cursor ->
                val nameIndex = cursor.getColumnIndexOrThrow("name")
                val notNullIndex = cursor.getColumnIndexOrThrow("notnull")
                var imageNullable = false
                while (cursor.moveToNext()) {
                    if (cursor.getString(nameIndex) == "imageFileName") imageNullable = cursor.getInt(notNullIndex) == 0
                }
                assertTrue(imageNullable)
            }
            db.query("SELECT count(*) FROM nutrition_target_jobs").use { cursor ->
                assertTrue(cursor.moveToFirst()); assertEquals(0, cursor.getInt(0))
            }
            assertEquals(12, db.version)
            db.query("SELECT originalContext FROM logged_meals WHERE id=1").use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertTrue(cursor.isNull(0))
            }
            if (origin >= 11) {
                db.query("SELECT name, originalDescription FROM saved_meals WHERE id=1").use { cursor ->
                    assertTrue(cursor.moveToFirst())
                    assertEquals("Favourite breakfast", cursor.getString(0))
                    assertTrue(cursor.isNull(1))
                }
            }
            db.query("SELECT name FROM sqlite_master WHERE type='table' AND name='saved_meals'").use { cursor ->
                assertFalse("saved_meals missing", !cursor.moveToFirst())
            }
        } finally {
            room.close()
            context.deleteDatabase(name)
        }
    }

    @Test fun `v10 preserves legacy links while adding Google Health state`() = assertUpgradeFrom(10)
    @Test fun `v11 preserves meals and favourites when adding original context`() = assertUpgradeFrom(11)
    @Test fun `v1 upgrades without losing meals`() = assertUpgradeFrom(1)
    @Test fun `v2 upgrades without losing targets`() = assertUpgradeFrom(2)
    @Test fun `v3 upgrades after nullable image transition`() = assertUpgradeFrom(3)
    @Test fun `v5 upgrades preserving legacy Fitbit ids`() = assertUpgradeFrom(5)
    @Test fun `v6 upgrades preserving meals and empty cleanup outbox`() = assertUpgradeFrom(6)
    @Test fun `v4 upgrades preserving legacy Fitbit ids`() = assertUpgradeFrom(4)
    @Test fun `v7 adds pending edit input without changing existing meals`() = assertUpgradeFrom(7)
    @Test fun `v8 adds durable GoogleHealth retry without changing existing meals`() = assertUpgradeFrom(8)
    @Test fun `v9 adds durable target jobs without changing existing meals or targets`() = assertUpgradeFrom(9)
}
