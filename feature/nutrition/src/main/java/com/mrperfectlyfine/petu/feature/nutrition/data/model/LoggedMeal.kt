package com.mrperfectlyfine.petu.feature.nutrition.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.mrperfectlyfine.petu.feature.nutrition.domain.model.NutrientDetail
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
    val googleHealthLogName: String? = null,
    /** Numeric IDs are retained for old archives; they are never used as Google Health resource IDs. */
    val fitbitLogId: Long? = null,
    val googleHealthWriteState: String? = null,
    val googleHealthOperationName: String? = null,
    /** null for normal/completed meals; PENDING/RUNNING/FAILED for durable AI work. */
    val analysisStatus: String? = null,
    /** Original text/voice transcript, or the serialized meal draft for a pending edit. */
    val analysisInputText: String? = null,
    /** Exact selected model chosen when the job was queued. */
    val analysisModelId: String? = null,
    /** Invalidates stale WorkManager executions when data is replaced/retried. */
    val analysisJobId: String? = null,
    val analysisError: String? = null,
    /** Pending AI edit; existing nutrients remain available until a successful result. */
    val analysisEditInstruction: String? = null,
    /** Retained until GoogleHealth succeeds; pending attempts also survive process death. */
    val fitbitSyncError: String? = null,
    /** Fences an older sync response after another edit/retry. */
    val fitbitSyncAttemptId: String? = null,
    /** Original text/voice input or favourite snapshot, independent of later edit drafts. */
    val originalContext: MealInputContext? = null,
)
