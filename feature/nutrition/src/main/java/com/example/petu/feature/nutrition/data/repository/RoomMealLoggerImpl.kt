package com.example.petu.feature.nutrition.data.repository

import com.example.petu.core.backup.AutoBackupScheduler
import com.example.petu.core.backup.BackupStateGate
import com.example.petu.core.backup.BackupStateException
import com.example.petu.feature.nutrition.data.model.FitbitMealDeletion
import com.example.petu.feature.nutrition.data.db.LoggedMealDao
import com.example.petu.feature.nutrition.data.db.SavedMealDao
import com.example.petu.feature.nutrition.data.model.LoggedMeal
import com.example.petu.feature.nutrition.data.model.SavedMeal
import com.example.petu.feature.nutrition.domain.repository.MealLogger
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

    override suspend fun updateMeal(meal: LoggedMeal) = backupStateGate.withStableState {
        loggedMealDao.updateLoggedMealKeepingFitbitId(meal)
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
        loggedMealDao.deleteLoggedMealAndQueueFitbit(mealId)
        autoBackupScheduler.requestBackup()
    }

    override suspend fun clearDeletedFitbitLog(mealId: Long, logId: Long) = backupStateGate.withStableState {
        if (loggedMealDao.clearDeletedFitbitLog(mealId, logId) == 1) autoBackupScheduler.requestBackup()
    }

    override suspend fun attachFitbitLogOrQueueCleanup(mealId: Long, logId: Long) {
        val attached = try {
            backupStateGate.withStableState { loggedMealDao.attachFitbitLogOrQueueCleanup(mealId, logId) }
        } catch (_: BackupStateException) {
            // An old upload must not attach to a restored/reused row. Cleanup is
            // device-bound confirmed work, deliberately outside portable restore state.
            loggedMealDao.insertFitbitDeletion(FitbitMealDeletion(logId))
            false
        }
        if (attached) autoBackupScheduler.requestBackup()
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
