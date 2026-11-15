package com.mrperfectlyfine.petu.feature.nutrition.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey

/** Same-install cleanup state. Never exported or reconstructed from imported meals. */
@Entity(tableName = "google_health_meal_deletions")
data class GoogleHealthMealDeletion(@PrimaryKey val logId: String, val attempts: Int = 0)

/** Retained upgrade-only records. The retired API is never called and these IDs are not guessed. */
@Entity(tableName = "fitbit_meal_deletions")
data class LegacyFitbitMealDeletion(@PrimaryKey val logId: Long, val attempts: Int = 0)

/** Device-only write journal: pending outcomes survive local deletion and portable restore. */
@Entity(tableName = "google_health_uploads")
data class GoogleHealthUpload(
    @PrimaryKey val attemptId: String,
    val foodName: String,
    val timestamp: Long,
    val accountId: String? = null,
    val operationName: String? = null,
)
