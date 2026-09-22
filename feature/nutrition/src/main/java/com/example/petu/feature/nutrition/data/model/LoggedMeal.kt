package com.example.petu.feature.nutrition.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.example.petu.feature.nutrition.domain.model.NutrientDetail
import kotlinx.serialization.Serializable

@Serializable
@Entity(tableName = "logged_meals")
data class LoggedMeal(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val foodName: String,
    val imageFileName: String?,
    val timestamp: Long,
    val nutrients: List<NutrientDetail>,
    val fitbitLogId: Long? = null,
    val analysisStatus: MealAnalysisStatus = MealAnalysisStatus.COMPLETE,
    /** Original text/voice transcript retained only while background analysis may need it. */
    val analysisInputText: String? = null,
    val analysisError: String? = null,
)