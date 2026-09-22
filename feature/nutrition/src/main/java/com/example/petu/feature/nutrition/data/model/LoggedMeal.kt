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
    /** null for normal/completed meals; PENDING/RUNNING/FAILED for durable local-AI work. */
    val analysisStatus: String? = null,
    /** Original text/voice transcript retained only while a local analysis can be retried. */
    val analysisInputText: String? = null,
    /** Exact local model chosen when the job was queued. */
    val analysisModelId: String? = null,
    /** Invalidates stale WorkManager executions when data is replaced/retried. */
    val analysisJobId: String? = null,
    val analysisError: String? = null,
)