package com.example.petu.feature.nutrition.data.repository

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

    override suspend fun getMealById(mealId: Long): LoggedMeal? =
        loggedMealDao.getLoggedMealByIdOnce(mealId)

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

    override suspend fun replaceAllSavedMeals(savedMeals: List<SavedMeal>) {
        savedMealDao.replaceAll(savedMeals)
    }
}