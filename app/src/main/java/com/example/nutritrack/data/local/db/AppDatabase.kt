package com.example.nutritrack.data.local.db

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import com.example.nutritrack.data.local.model.LoggedMeal

@Database(entities = [LoggedMeal::class], version = 1, exportSchema = false)
@TypeConverters(NutrientListConverter::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun loggedMealDao(): LoggedMealDao

    // Companion object for Singleton instance (often provided by Hilt)
    // companion object {
    //     @Volatile
    //     private var INSTANCE: AppDatabase? = null
    //     fun getInstance(context: android.content.Context): AppDatabase {
    //         return INSTANCE ?: synchronized(this) {
    //             val instance = Room.databaseBuilder(
    //                 context.applicationContext,
    //                 AppDatabase::class.java,
    //                 "nutritrack_database"
    //             ).build()
    //             INSTANCE = instance
    //             instance
    //         }
    //     }
    // }
}
