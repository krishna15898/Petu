package com.example.petu.feature.nutrition.data.db

import com.example.petu.feature.nutrition.data.model.FitbitMealDeletion
import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import com.example.petu.feature.nutrition.data.model.NutritionTargetJob
import com.example.petu.feature.nutrition.data.model.LoggedMeal
import com.example.petu.feature.nutrition.data.model.NutritionTarget
import com.example.petu.feature.nutrition.data.model.SavedMeal

@Database(entities = [LoggedMeal::class, NutritionTarget::class, SavedMeal::class, FitbitMealDeletion::class, NutritionTargetJob::class], version = 10, exportSchema = true)
@TypeConverters(NutrientListConverter::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun loggedMealDao(): LoggedMealDao
    abstract fun nutritionTargetDao(): NutritionTargetDao
    abstract fun nutritionTargetJobDao(): NutritionTargetJobDao
    abstract fun savedMealDao(): SavedMealDao
}
