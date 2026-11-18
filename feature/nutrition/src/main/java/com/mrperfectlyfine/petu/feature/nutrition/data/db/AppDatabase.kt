package com.mrperfectlyfine.petu.feature.nutrition.data.db

import com.mrperfectlyfine.petu.feature.nutrition.data.model.GoogleHealthMealDeletion
import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import com.mrperfectlyfine.petu.feature.nutrition.data.model.NutritionTargetJob
import com.mrperfectlyfine.petu.feature.nutrition.data.model.LoggedMeal
import com.mrperfectlyfine.petu.feature.nutrition.data.model.NutritionTarget
import com.mrperfectlyfine.petu.feature.nutrition.data.model.SavedMeal

@Database(entities = [LoggedMeal::class, NutritionTarget::class, SavedMeal::class, GoogleHealthMealDeletion::class, com.mrperfectlyfine.petu.feature.nutrition.data.model.GoogleHealthUpload::class, com.mrperfectlyfine.petu.feature.nutrition.data.model.LegacyFitbitMealDeletion::class, NutritionTargetJob::class], version = 12, exportSchema = true)
@TypeConverters(NutrientListConverter::class, MealInputContextConverter::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun loggedMealDao(): LoggedMealDao
    abstract fun nutritionTargetDao(): NutritionTargetDao
    abstract fun nutritionTargetJobDao(): NutritionTargetJobDao
    abstract fun savedMealDao(): SavedMealDao
}
