package com.example.nutritrack.data.local.db

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import com.example.nutritrack.data.local.model.LoggedMeal
import com.example.nutritrack.data.local.model.NutritionTarget

// 1. Add NutritionTarget::class to the entities array
// 2. Increment the database version to 2
@Database(entities = [LoggedMeal::class, NutritionTarget::class], version = 2, exportSchema = false)
@TypeConverters(NutrientListConverter::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun loggedMealDao(): LoggedMealDao
    // 3. Add the abstract method for the new DAO
    abstract fun nutritionTargetDao(): NutritionTargetDao
}