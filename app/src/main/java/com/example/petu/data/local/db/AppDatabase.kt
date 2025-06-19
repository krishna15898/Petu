package com.example.petu.data.local.db

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import com.example.petu.data.local.model.LoggedMeal
import com.example.petu.data.local.model.NutritionTarget

// Increment the database version from 2 to 3
@Database(entities = [LoggedMeal::class, NutritionTarget::class], version = 3, exportSchema = false)
@TypeConverters(NutrientListConverter::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun loggedMealDao(): LoggedMealDao
    abstract fun nutritionTargetDao(): NutritionTargetDao
}