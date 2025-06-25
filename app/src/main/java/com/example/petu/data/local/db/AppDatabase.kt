package com.example.petu.data.local.db

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import com.example.petu.data.local.model.LoggedMeal
import com.example.petu.data.local.model.NutritionTarget

@Database(entities = [LoggedMeal::class, NutritionTarget::class], version = 4, exportSchema = false)
@TypeConverters(NutrientListConverter::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun loggedMealDao(): LoggedMealDao
    abstract fun nutritionTargetDao(): NutritionTargetDao
}