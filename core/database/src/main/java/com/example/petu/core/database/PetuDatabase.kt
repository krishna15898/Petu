package com.example.petu.core.database

import android.content.Context
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration

/**
 * [fallbackToDestructiveMigration] is a stopgap for the legacy nutrition DB, which has
 * no [Migration]s yet. New databases should pass real migrations from v1 instead of
 * using this flag.
 *
 * Dropping it for nutrition specifically needs care, not just deleting the flag: this
 * repo's own history has never recorded a version bump for that DB (it entered here
 * already at version 5 with exportSchema = false, so no schema-diff history exists to
 * verify against) - it may have been through real version transitions in the pre-rewrite
 * app on real installed devices, in which case removing the flag without a real
 * Migration would turn today's silent-data-loss risk into a hard launch crash for
 * anyone still on a mismatched on-disk schema, which is not obviously better. Every
 * @Database now sets exportSchema = true (schema JSON committed under each module's
 * schemas/ dir) precisely so this can be verified with evidence before the flag comes
 * off, rather than assumed.
 */
inline fun <reified T : RoomDatabase> Context.buildPetuDatabase(
    name: String,
    vararg migrations: Migration,
    fallbackToDestructiveMigration: Boolean = false,
    callback: RoomDatabase.Callback? = null,
): T = Room.databaseBuilder(this, T::class.java, name)
    .addMigrations(*migrations)
    .apply { if (fallbackToDestructiveMigration) fallbackToDestructiveMigration() }
    .apply { if (callback != null) addCallback(callback) }
    .build()
