package com.example.nutritrack.data.local.model

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.PrimaryKey
import com.example.nutritrack.core.model.NutrientDetail
import com.example.nutritrack.core.model.NutritionData // For embedded nutrition details

@Entity(tableName = "logged_meals")
data class LoggedMeal(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val timestamp: Long = System.currentTimeMillis(),
    val imagePath: String? = null, // Path to the locally stored image, if any
    val foodItemName: String,
    val calories: Int,
    // Embedded for direct query, or use TypeConverters for structured data
    @Embedded(prefix = "protein_") val protein: NutrientDetail,
    @Embedded(prefix = "carbs_") val carbohydrates: NutrientDetail,
    @Embedded(prefix = "fat_") val fat: NutrientDetail,
    // Use TypeConverter for lists
    val vitamins: List<NutrientDetail>? = null,
    val minerals: List<NutrientDetail>? = null,
    val notes: String? = null
)
