package com.mrperfectlyfine.petu.feature.nutrition.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable
import com.mrperfectlyfine.petu.feature.nutrition.domain.model.NutrientDetail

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