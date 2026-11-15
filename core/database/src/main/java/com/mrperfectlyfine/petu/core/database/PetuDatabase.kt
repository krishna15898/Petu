package com.mrperfectlyfine.petu.core.database

import android.content.Context
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration

/**
 * Shared Room builder for Petu feature databases.
 *
 * Historical Nutrition migrations are explicit as of PR #99; new databases must
 * continue to supply real migrations rather than opting into destructive fallback.
 */
inline fun <reified T : RoomDatabase> Context.buildPetuDatabase(
    name: String,
    vararg migrations: Migration,
    callback: RoomDatabase.Callback? = null,
): T = Room.databaseBuilder(this, T::class.java, name)
    .addMigrations(*migrations)
    .apply { if (callback != null) addCallback(callback) }
    .build()
