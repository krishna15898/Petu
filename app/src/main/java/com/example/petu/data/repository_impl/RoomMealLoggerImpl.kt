package com.example.petu.data.repository_impl

import com.example.petu.data.local.db.LoggedMealDao
import com.example.petu.data.local.model.LoggedMeal
import com.example.petu.domain.repository.MealLogger
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject

class RoomMealLoggerImpl @Inject constructor(
    private val dao: LoggedMealDao
) : MealLogger {

    override suspend fun logMeal(meal: LoggedMeal): Long {
        return dao.insertLoggedMeal(meal)
    }

    override fun getAllMeals(): Flow<List<LoggedMeal>> {
        return dao.getAllLoggedMeals()
    }

    /**
     * Implements the interface method.
     * It takes a LocalDate, calculates the start and end of that day in milliseconds,
     * and passes those values to the DAO query.
     */
    override fun getMealsForDate(date: LocalDate): Flow<List<LoggedMeal>> {
        val startOfDay = date.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val endOfDay = date.plusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
        return dao.getMealsForDay(startOfDay, endOfDay)
    }

    /**
     * Implements the missing replaceAll method by calling the corresponding DAO method.
     */
    override suspend fun replaceAll(meals: List<LoggedMeal>) {
        dao.replaceAll(meals)
    }

    override suspend fun insertAll(meals: List<LoggedMeal>) {
        dao.insertAll(meals)
    }

    // Add the implementation for the delete method
    override suspend fun deleteMealById(mealId: Long) {
        dao.deleteLoggedMealById(mealId)
    }
}