package com.example.petu.core.database

import android.content.Context
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration

/**
 * [fallbackToDestructiveMigration] is a stopgap for the legacy nutrition DB, which has
 * no [Migration]s yet. Drop it once real migrations land (P10 hardening phase); new
 * databases should pass real migrations from v1 instead of using this flag.
 */
inline fun <reified T : RoomDatabase> Context.buildPetuDatabase(
    name: String,
    vararg migrations: Migration,
    fallbackToDestructiveMigration: Boolean = false,
): T = Room.databaseBuilder(this, T::class.java, name)
    .addMigrations(*migrations)
    .apply { if (fallbackToDestructiveMigration) fallbackToDestructiveMigration() }
    .build()
