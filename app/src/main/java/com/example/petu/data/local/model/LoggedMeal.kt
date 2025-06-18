package com.example.petu.data.local.model

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.example.petu.core.model.NutrientDetail
import kotlinx.serialization.Serializable

@Serializable
@Entity(tableName = "logged_meals")
data class LoggedMeal(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val foodName: String,
    val imageFileName: String, // We'll save the image file name
    val timestamp: Long,
    val nutrients: List<NutrientDetail> // This will be stored as JSON via TypeConverter
)