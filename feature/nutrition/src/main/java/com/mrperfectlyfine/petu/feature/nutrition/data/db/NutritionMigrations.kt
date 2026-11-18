package com.mrperfectlyfine.petu.feature.nutrition.data.db

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Reconstructed from Petu's own Git history (2025-06 through 2025-08), rather
 * than guessed from the current schema. These migrations replace the legacy
 * destructive fallback and preserve meals/targets across every historical DB
 * version that shipped in this repository.
 */
val MIGRATION_1_2: Migration = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS nutrition_targets (" +
                "name TEXT NOT NULL, targetAmount REAL NOT NULL, PRIMARY KEY(name))",
        )
    }
}

val MIGRATION_2_3: Migration = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        // v3 made imageFileName nullable. SQLite cannot relax NOT NULL in place,
        // so preserve rows through the standard Room table-rebuild pattern.
        db.execSQL(
            "CREATE TABLE logged_meals_new (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "foodName TEXT NOT NULL, imageFileName TEXT, timestamp INTEGER NOT NULL, nutrients TEXT NOT NULL)",
        )
        db.execSQL(
            "INSERT INTO logged_meals_new (id,foodName,imageFileName,timestamp,nutrients) " +
                "SELECT id,foodName,imageFileName,timestamp,nutrients FROM logged_meals",
        )
        db.execSQL("DROP TABLE logged_meals")
        db.execSQL("ALTER TABLE logged_meals_new RENAME TO logged_meals")
    }
}

val MIGRATION_3_4: Migration = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE logged_meals ADD COLUMN fitbitLogId INTEGER")
    }
}

val MIGRATION_4_5: Migration = object : Migration(4, 5) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS saved_meals (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "name TEXT NOT NULL, imageUrl TEXT, nutrients TEXT NOT NULL, " +
                "calories REAL NOT NULL, protein REAL NOT NULL, carbs REAL NOT NULL, fat REAL NOT NULL)",
        )
    }
}


val MIGRATION_5_6: Migration = object : Migration(5, 6) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE logged_meals ADD COLUMN analysisStatus TEXT")
        db.execSQL("ALTER TABLE logged_meals ADD COLUMN analysisInputText TEXT")
        db.execSQL("ALTER TABLE logged_meals ADD COLUMN analysisModelId TEXT")
        db.execSQL("ALTER TABLE logged_meals ADD COLUMN analysisJobId TEXT")
        db.execSQL("ALTER TABLE logged_meals ADD COLUMN analysisError TEXT")
    }
}

val MIGRATION_6_7: Migration = object : Migration(6, 7) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS fitbit_meal_deletions (logId INTEGER NOT NULL, attempts INTEGER NOT NULL, PRIMARY KEY(logId))")
    }
}

val MIGRATION_7_8: Migration = object : Migration(7, 8) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE logged_meals ADD COLUMN analysisEditInstruction TEXT")
    }
}

val MIGRATION_8_9: Migration = object : Migration(8, 9) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE logged_meals ADD COLUMN fitbitSyncError TEXT")
        db.execSQL("ALTER TABLE logged_meals ADD COLUMN fitbitSyncAttemptId TEXT")
    }
}

val MIGRATION_9_10: Migration = object : Migration(9, 10) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS nutrition_target_jobs (id INTEGER NOT NULL, jobId TEXT NOT NULL, modelId TEXT NOT NULL, profileJson TEXT NOT NULL, baselineTargetsJson TEXT NOT NULL, status TEXT NOT NULL, error TEXT, PRIMARY KEY(id))")
    }
}

/** Google Health uses canonical string resource names; old Fitbit numeric IDs remain compatibility data. */
val MIGRATION_10_11 = object : Migration(10, 11) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE logged_meals ADD COLUMN googleHealthLogName TEXT DEFAULT NULL")
        db.execSQL("ALTER TABLE logged_meals ADD COLUMN googleHealthWriteState TEXT DEFAULT NULL")
        db.execSQL("ALTER TABLE logged_meals ADD COLUMN googleHealthOperationName TEXT DEFAULT NULL")
        db.execSQL("CREATE TABLE IF NOT EXISTS google_health_uploads (attemptId TEXT NOT NULL, foodName TEXT NOT NULL, timestamp INTEGER NOT NULL, accountId TEXT, operationName TEXT, PRIMARY KEY(attemptId))")
        db.execSQL("CREATE TABLE IF NOT EXISTS google_health_meal_deletions (logId TEXT NOT NULL, attempts INTEGER NOT NULL, PRIMARY KEY(logId))")
    }
}

val MIGRATION_11_12 = object : Migration(11, 12) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE logged_meals ADD COLUMN originalContext TEXT")
        db.execSQL("ALTER TABLE saved_meals ADD COLUMN originalDescription TEXT")
    }
}
