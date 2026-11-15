package com.mrperfectlyfine.petu.feature.nutrition.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

@Serializable
@Entity(tableName = "nutrition_targets")
data class NutritionTarget(
    @PrimaryKey
    val name: String, // e.g., "Calories", "Protein"
    val targetAmount: Double
)