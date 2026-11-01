package com.example.petu.feature.nutrition.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey

/** Same-install cleanup state. Never exported or reconstructed from imported meals. */
@Entity(tableName = "fitbit_meal_deletions")
data class FitbitMealDeletion(@PrimaryKey val logId: Long, val attempts: Int = 0)
