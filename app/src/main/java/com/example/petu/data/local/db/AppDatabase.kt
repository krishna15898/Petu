package com.example.petu.data.local.db

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import com.example.petu.data.local.model.LoggedMeal
import com.example.petu.data.local.model.NutritionTarget
import com.example.petu.data.local.model.SavedMeal

@Database(entities = [LoggedMeal::class, NutritionTarget::class, SavedMeal::class], version = 5, exportSchema = false)
@TypeConverters(NutrientListConverter::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun loggedMealDao(): LoggedMealDao
    abstract fun nutritionTargetDao(): NutritionTargetDao
    abstract fun savedMealDao(): SavedMealDao
}