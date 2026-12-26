package com.mrperfectlyfine.petu.feature.nutrition.data.db

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.mrperfectlyfine.petu.feature.nutrition.data.model.GoogleHealthMealDeletion
import com.mrperfectlyfine.petu.feature.nutrition.data.model.GoogleHealthUpload
import com.mrperfectlyfine.petu.feature.nutrition.data.model.LoggedMeal
import kotlinx.coroutines.flow.Flow

@Dao
interface LoggedMealDao {

    @Query("SELECT * FROM logged_meals ORDER BY timestamp DESC")
    fun getAllLoggedMeals(): Flow<List<LoggedMeal>>

    @Query("SELECT * FROM logged_meals WHERE id = :mealId")
    fun getLoggedMealById(mealId: Long): Flow<LoggedMeal?>

    @Query("SELECT * FROM logged_meals WHERE id = :mealId LIMIT 1")
    suspend fun getLoggedMealByIdOnce(mealId: Long): LoggedMeal?

    @Query("SELECT EXISTS(SELECT 1 FROM logged_meals WHERE imageFileName = :filename)")
    suspend fun hasLoggedPhoto(filename: String): Boolean

    @Query("""
        SELECT imageFileName FROM logged_meals WHERE imageFileName IS NOT NULL
        UNION SELECT imageUrl FROM saved_meals WHERE imageUrl IS NOT NULL
    """)
    suspend fun referencedPhotoNames(): List<String>

    @Query("SELECT * FROM logged_meals WHERE analysisStatus IS NOT NULL")
    suspend fun getPendingAnalysisMealsSnapshot(): List<LoggedMeal>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLoggedMeal(loggedMeal: LoggedMeal): Long

    @Update
    suspend fun updateLoggedMeal(loggedMeal: LoggedMeal)

    @Query("UPDATE logged_meals SET imageFileName = :newName WHERE id = :mealId AND imageFileName = :expectedName")
    suspend fun replaceMealPhoto(mealId: Long, expectedName: String, newName: String): Int

    @Delete
    suspend fun deleteLoggedMeal(loggedMeal: LoggedMeal)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertGoogleHealthDeletion(deletion: GoogleHealthMealDeletion)

    @Query("SELECT logId FROM google_health_meal_deletions")
    fun pendingGoogleHealthDeletions(): Flow<List<String>>

    @Query("SELECT attempts FROM google_health_meal_deletions WHERE logId = :logId")
    suspend fun fitbitDeletionAttempts(logId: String): Int?

    @Query("UPDATE google_health_meal_deletions SET attempts = attempts + 1 WHERE logId = :logId AND attempts < 4")
    suspend fun claimGoogleHealthDeletionAttempt(logId: String): Int

    @Query("DELETE FROM google_health_meal_deletions WHERE logId = :logId")
    suspend fun retireGoogleHealthDeletion(logId: String)

    /** Commit the last durable remote ID and local removal together, before scheduling. */
    @Transaction
    suspend fun deleteLoggedMealAndQueueGoogleHealth(mealId: Long) {
        val meal = getLoggedMealByIdOnce(mealId) ?: return
        meal.googleHealthLogName?.takeIf { it.isNotBlank() }?.let { insertGoogleHealthDeletion(GoogleHealthMealDeletion(it)) }
        meal.googleHealthWriteState?.let { attempt ->
            insertGoogleHealthUpload(GoogleHealthUpload(attempt, meal.foodName, meal.timestamp,
                operationName = meal.googleHealthOperationName))
        }
        deleteLoggedMealById(mealId)
    }

    /** Ordinary edits cannot clear/replace a link attached by a concurrent upload. */
    @Transaction
    suspend fun updateLoggedMealKeepingGoogleHealthId(meal: LoggedMeal) {
        val current = getLoggedMealByIdOnce(meal.id) ?: return
        updateLoggedMeal(meal.copy(googleHealthLogName = current.googleHealthLogName, fitbitLogId = current.fitbitLogId,
            googleHealthWriteState = current.googleHealthWriteState, googleHealthOperationName = current.googleHealthOperationName,
            originalContext = current.originalContext ?: meal.originalContext))
    }

    /** Persist a confirmed remote removal without changing newer edits or another link. */
    @Query("UPDATE logged_meals SET googleHealthLogName = NULL WHERE id = :mealId AND googleHealthLogName = :logId")
    suspend fun clearDeletedGoogleHealthLog(mealId: Long, logId: String): Int

    /** Attach only the returned ID, preserving concurrent edits; otherwise retain cleanup. */
    @Transaction
    suspend fun attachGoogleHealthLogOrQueueCleanup(mealId: Long, logId: String): Boolean {
        com.mrperfectlyfine.petu.core.integrations.googlehealth.HealthFoodResource.owner(logId)
        val current = getLoggedMealByIdOnce(mealId)
        if (current?.googleHealthLogName == logId) return true
        if (current != null && current.googleHealthLogName == null) {
            updateLoggedMeal(current.copy(googleHealthLogName = logId, googleHealthWriteState = null, googleHealthOperationName = null))
            return true
        }
        insertGoogleHealthDeletion(GoogleHealthMealDeletion(logId))
        return false
    }


    /** A confirmed result must never become an orphaned unconfirmed-write reminder. */
    @Transaction
    suspend fun applyConfirmedGoogleHealthUpload(mealId: Long, logName: String, attempt: String): Boolean {
        val attached = attachGoogleHealthLogOrQueueCleanup(mealId, logName)
        completeGoogleHealthUpload(attempt)
        return attached
    }

    @Transaction
    suspend fun queueConfirmedStaleGoogleHealthUpload(logName: String, attempt: String) {
        insertGoogleHealthDeletion(GoogleHealthMealDeletion(logName))
        completeGoogleHealthUpload(attempt)
    }

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertGoogleHealthUpload(upload: GoogleHealthUpload)

    @Query("UPDATE google_health_uploads SET operationName = :operation WHERE attemptId = :attempt")
    suspend fun updateGoogleHealthUploadOperation(attempt: String, operation: String?)

    @Query("DELETE FROM google_health_uploads WHERE attemptId = :attempt")
    suspend fun completeGoogleHealthUpload(attempt: String)

    @Query("SELECT * FROM google_health_uploads WHERE NOT EXISTS (SELECT 1 FROM logged_meals WHERE googleHealthWriteState = attemptId) ORDER BY timestamp DESC")
    fun orphanGoogleHealthUploads(): Flow<List<GoogleHealthUpload>>

    /** Sync bookkeeping is independent of ordinary (possibly stale) edits. */
    @Transaction
    suspend fun updateGoogleHealthWriteState(mealId: Long, attempt: String, clear: Boolean, operation: String?, accountId: String?): Boolean {
        // Journal completion is device-local even if the meal was deleted while HTTP ran.
        if (clear) completeGoogleHealthUpload(attempt)
        else updateGoogleHealthUploadOperation(attempt, operation)
        val current = getLoggedMealByIdOnce(mealId) ?: return false
        if (clear) {
            if (current.googleHealthWriteState != attempt) return false
        } else if (current.fitbitSyncAttemptId != attempt ||
            (current.googleHealthWriteState != null && current.googleHealthWriteState != attempt)) return false
        if (!clear) {
            insertGoogleHealthUpload(GoogleHealthUpload(attempt, current.foodName, current.timestamp, accountId, operation))
            updateGoogleHealthUploadOperation(attempt, operation)
        }
        updateLoggedMeal(current.copy(googleHealthWriteState = if (clear) null else attempt,
            googleHealthOperationName = if (clear) null else operation))
        return true
    }

    @Transaction
    suspend fun clearReviewedGoogleHealthSync(expected: LoggedMeal): Boolean {
        val current = getLoggedMealByIdOnce(expected.id) ?: return false
        if (current != expected) return false
        current.googleHealthWriteState?.let { completeGoogleHealthUpload(it) }
        updateLoggedMeal(current.copy(fitbitLogId = null, googleHealthWriteState = null,
            googleHealthOperationName = null))
        return true
    }

    @Query("DELETE FROM logged_meals WHERE id = :mealId")
    suspend fun deleteLoggedMealById(mealId: Long)

    @Query("DELETE FROM logged_meals")
    suspend fun deleteAllLoggedMeals()

    // --- ADD THE FOLLOWING METHODS ---

    /**
     * Selects all meals where the timestamp is within a given range (e.g., a single day).
     */
    @Query("SELECT * FROM logged_meals WHERE timestamp >= :startOfDay AND timestamp < :endOfDay ORDER BY timestamp DESC")
    fun getMealsForDay(startOfDay: Long, endOfDay: Long): Flow<List<LoggedMeal>>

    /**
     * Inserts a list of meals into the database. If a meal with the same ID already
     * exists, it will be replaced.
     */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(meals: List<LoggedMeal>)

    /**
     * Deletes all existing meals from the table.
     */
    @Query("DELETE FROM logged_meals")
    suspend fun deleteAll()

    /**
     * A transactional method that first deletes all existing meals and then inserts a
     * new list. This is used for the "Replace All" import functionality.
     */
    @Transaction
    suspend fun replaceAll(meals: List<LoggedMeal>) {
        deleteAll()
        insertAll(meals)
    }
}
