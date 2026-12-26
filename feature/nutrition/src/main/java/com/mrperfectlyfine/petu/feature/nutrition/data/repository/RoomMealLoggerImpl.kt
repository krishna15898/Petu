package com.mrperfectlyfine.petu.feature.nutrition.data.repository

import com.mrperfectlyfine.petu.core.backup.AutoBackupScheduler
import com.mrperfectlyfine.petu.core.backup.BackupStateGate
import com.mrperfectlyfine.petu.core.backup.BackupStateException
import com.mrperfectlyfine.petu.feature.nutrition.data.model.GoogleHealthMealDeletion
import com.mrperfectlyfine.petu.feature.nutrition.data.db.LoggedMealDao
import com.mrperfectlyfine.petu.feature.nutrition.data.db.SavedMealDao
import com.mrperfectlyfine.petu.feature.nutrition.data.model.LoggedMeal
import com.mrperfectlyfine.petu.feature.nutrition.data.model.SavedMeal
import com.mrperfectlyfine.petu.feature.nutrition.domain.repository.MealLogger
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject

class RoomMealLoggerImpl @Inject constructor(
    private val loggedMealDao: LoggedMealDao,
    private val savedMealDao: SavedMealDao,
    private val autoBackupScheduler: AutoBackupScheduler,
    private val backupStateGate: BackupStateGate,
) : MealLogger {

    override suspend fun logMeal(meal: LoggedMeal): Long =
        backupStateGate.withStableState { loggedMealDao.insertLoggedMeal(meal).also { autoBackupScheduler.requestBackup() } }

    override suspend fun hasLoggedPhoto(filename: String): Boolean = loggedMealDao.hasLoggedPhoto(filename)

    override suspend fun updateMeal(meal: LoggedMeal) = backupStateGate.withStableState {
        loggedMealDao.updateLoggedMealKeepingGoogleHealthId(meal)
        autoBackupScheduler.requestBackup()
    }

    override suspend fun replaceMealPhoto(mealId: Long, expectedName: String, newName: String): Boolean =
        backupStateGate.withStableState {
            (loggedMealDao.replaceMealPhoto(mealId, expectedName, newName) == 1).also { changed ->
                if (changed) autoBackupScheduler.requestBackup()
            }
        }

    override fun getAllMeals(): Flow<List<LoggedMeal>> {
        return loggedMealDao.getAllLoggedMeals()
    }

    override suspend fun getMealById(mealId: Long): LoggedMeal? =
        loggedMealDao.getLoggedMealByIdOnce(mealId)

    override suspend fun getPendingAnalysisMealsSnapshot(): List<LoggedMeal> =
        loggedMealDao.getPendingAnalysisMealsSnapshot()

    override fun getMealsForDate(date: LocalDate, zone: ZoneId): Flow<List<LoggedMeal>> {
        val startOfDay = date.atStartOfDay(zone).toInstant().toEpochMilli()
        val endOfDay = date.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        return loggedMealDao.getMealsForDay(startOfDay, endOfDay)
    }

    override suspend fun replaceAll(meals: List<LoggedMeal>) = backupStateGate.withStableState {
        loggedMealDao.replaceAll(meals)
        autoBackupScheduler.requestBackup()
    }

    override suspend fun insertAll(meals: List<LoggedMeal>) = backupStateGate.withStableState {
        loggedMealDao.insertAll(meals)
        autoBackupScheduler.requestBackup()
    }

    override suspend fun deleteMealById(mealId: Long) = backupStateGate.withStableState {
        loggedMealDao.deleteLoggedMealAndQueueGoogleHealth(mealId)
        autoBackupScheduler.requestBackup()
    }

    override suspend fun clearDeletedGoogleHealthLog(mealId: Long, logId: String) = backupStateGate.withStableState {
        if (loggedMealDao.clearDeletedGoogleHealthLog(mealId, logId) == 1) autoBackupScheduler.requestBackup()
    }

    override suspend fun attachGoogleHealthLogOrQueueCleanup(mealId: Long, logId: String) {
        val attached = try {
            backupStateGate.withStableState { loggedMealDao.attachGoogleHealthLogOrQueueCleanup(mealId, logId) }
        } catch (_: BackupStateException) {
            // An old upload must not attach to a restored/reused row. Cleanup is
            // device-bound confirmed work, deliberately outside portable restore state.
            loggedMealDao.insertGoogleHealthDeletion(GoogleHealthMealDeletion(logId))
            false
        }
        if (attached) autoBackupScheduler.requestBackup()
    }

    override suspend fun updateGoogleHealthWriteState(mealId: Long, attempt: String, clear: Boolean, operation: String?, accountId: String?): Boolean =
        backupStateGate.withStableState {
            loggedMealDao.updateGoogleHealthWriteState(mealId, attempt, clear, operation, accountId).also {
                if (it) autoBackupScheduler.requestBackup()
            }
        }

    override suspend fun applyConfirmedGoogleHealthUpload(mealId: Long, logName: String, attempt: String) {
        val attached = try {
            backupStateGate.withStableState { loggedMealDao.applyConfirmedGoogleHealthUpload(mealId, logName, attempt) }
        } catch (_: BackupStateException) {
            loggedMealDao.queueConfirmedStaleGoogleHealthUpload(logName, attempt)
            false
        }
        if (attached) autoBackupScheduler.requestBackup()
    }

    override suspend fun completeGoogleHealthUpload(attempt: String) = loggedMealDao.completeGoogleHealthUpload(attempt)

    override suspend fun clearReviewedGoogleHealthSync(expected: LoggedMeal): Boolean = backupStateGate.withStableState {
        loggedMealDao.clearReviewedGoogleHealthSync(expected).also { if (it) autoBackupScheduler.requestBackup() }
    }

    override suspend fun insertSavedMeal(savedMeal: SavedMeal) = backupStateGate.withStableState {
        savedMealDao.insertSavedMeal(savedMeal)
        autoBackupScheduler.requestBackup()
    }

    override fun getAllSavedMeals(): Flow<List<SavedMeal>> {
        return savedMealDao.getAllSavedMeals()
    }

    override suspend fun getSavedMealById(id: Int): SavedMeal? {
        return savedMealDao.getSavedMealById(id)
    }

    override suspend fun deleteSavedMeal(savedMeal: SavedMeal) = backupStateGate.withStableState {
        savedMealDao.deleteSavedMeal(savedMeal)
        autoBackupScheduler.requestBackup()
    }

    override suspend fun replaceAllSavedMeals(savedMeals: List<SavedMeal>) = backupStateGate.withStableState {
        savedMealDao.replaceAll(savedMeals)
        autoBackupScheduler.requestBackup()
    }
}
