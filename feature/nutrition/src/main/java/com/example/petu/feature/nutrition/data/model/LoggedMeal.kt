package com.example.petu.feature.nutrition.data.model

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.petu.feature.nutrition.domain.model.NutrientDetail
import kotlinx.serialization.Serializable

@Serializable
@Entity(tableName = "logged_meals", indices = [Index(value = ["analysisJobId"], unique = true)])
data class LoggedMeal(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val foodName: String,
    val imageFileName: String?,
    val timestamp: Long,
    val nutrients: List<NutrientDetail>,
    val fitbitLogId: Long? = null,
    /** Stable idempotency key for a completed background text/voice analysis. */
    val analysisJobId: String? = null,
)