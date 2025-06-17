package com.example.nutritrack.data.repository_impl

import com.example.nutritrack.data.local.db.LoggedMealDao
import com.example.nutritrack.data.local.model.LoggedMeal
import com.example.nutritrack.domain.repository.MealLogger
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject

class RoomMealLoggerImpl @Inject constructor(
    private val dao: LoggedMealDao
) : MealLogger {

    override suspend fun logMeal(meal: LoggedMeal) {
        dao.insertLoggedMeal(meal)
    }

    override fun getAllMeals(): Flow<List<LoggedMeal>> {
        return dao.getAllLoggedMeals()
    }

    // Implement the new method
    override fun getMealsForDate(startTime: Long, endTime: Long): Flow<List<LoggedMeal>> {
        return dao.getMealsForDate(startTime, endTime)
    }
}