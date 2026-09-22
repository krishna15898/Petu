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
    /** Original text/voice transcript retained while background analysis may need to retry. */
    val analysisInputText: String? = null,
    /** Exact local model pinned when this analysis was queued. */
    val analysisModelId: String? = null,
    val analysisError: String? = null,
)