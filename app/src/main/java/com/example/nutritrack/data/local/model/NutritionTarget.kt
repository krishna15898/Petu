package com.example.nutritrack.data.local.model

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "nutrition_targets")
data class NutritionTarget(
    @PrimaryKey
    val name: String, // e.g., "Calories", "Protein"
    val targetAmount: Double
)