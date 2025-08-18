package com.example.petu.data.local.model

import androidx.room.Entity
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable
import com.example.petu.core.model.NutrientDetail

@Serializable
@Entity(tableName = "saved_meals")
data class SavedMeal(
    @PrimaryKey(autoGenerate = true)
    val id: Int = 0,
    val name: String,
    val imageUrl: String?,
    val nutrients: List<NutrientDetail>,
    val calories: Double,
    val protein: Double,
    val carbs: Double,
    val fat: Double
)