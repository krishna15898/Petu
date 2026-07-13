package com.example.petu.data.repository_impl

import com.example.petu.data.local.db.LoggedMealDao
import com.example.petu.data.local.db.SavedMealDao
import com.example.petu.data.local.model.LoggedMeal
import com.example.petu.data.local.model.SavedMeal
import com.example.petu.domain.repository.MealLogger
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject

class RoomMealLoggerImpl @Inject constructor(
    private val loggedMealDao: LoggedMealDao,
    private val savedMealDao: SavedMealDao
) : MealLogger {

    override suspend fun logMeal(meal: LoggedMeal): Long {
        return loggedMealDao.insertLoggedMeal(meal)
    }

    override suspend fun updateMeal(meal: LoggedMeal) {
        loggedMealDao.updateLoggedMeal(meal)
    }

    override fun getAllMeals(): Flow<List<LoggedMeal>> {
        return loggedMealDao.getAllLoggedMeals()
    }

    override fun getMealsForDate(date: LocalDate): Flow<List<LoggedMeal>> {
        val startOfDay = date.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val endOfDay = date.plusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
        return loggedMealDao.getMealsForDay(startOfDay, endOfDay)
    }

    override suspend fun replaceAll(meals: List<LoggedMeal>) {
        loggedMealDao.replaceAll(meals)
    }

    override suspend fun insertAll(meals: List<LoggedMeal>) {
        loggedMealDao.insertAll(meals)
    }

    override suspend fun deleteMealById(mealId: Long) {
        loggedMealDao.deleteLoggedMealById(mealId)
    }

    override suspend fun insertSavedMeal(savedMeal: SavedMeal) {
        savedMealDao.insertSavedMeal(savedMeal)
    }

    override fun getAllSavedMeals(): Flow<List<SavedMeal>> {
        return savedMealDao.getAllSavedMeals()
    }

    override suspend fun getSavedMealById(id: Int): SavedMeal? {
        return savedMealDao.getSavedMealById(id)
    }

    override suspend fun deleteSavedMeal(savedMeal: SavedMeal) {
        savedMealDao.deleteSavedMeal(savedMeal)
    }
}