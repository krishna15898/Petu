package com.mrperfectlyfine.petu.feature.nutrition.domain.service

import com.mrperfectlyfine.petu.core.backup.BackupStateGate
import com.mrperfectlyfine.petu.feature.nutrition.domain.async.GoogleHealthMealDeletionScheduler
import com.mrperfectlyfine.petu.feature.nutrition.domain.async.NutritionLocalAnalysisScheduler
import com.mrperfectlyfine.petu.feature.nutrition.domain.repository.MealLogger
import javax.inject.Inject

/** Both deletion entry points commit locally before scheduling any remote work. */
class MealDeletionService @Inject constructor(
    private val meals: MealLogger,
    private val gate: BackupStateGate,
    private val analysis: NutritionLocalAnalysisScheduler,
    private val fitbit: GoogleHealthMealDeletionScheduler,
) {
    suspend fun delete(mealId: Long) {
        val deleted = gate.withStableState {
            val meal = meals.getMealById(mealId) ?: return@withStableState null
            meals.deleteMealById(mealId)
            analysis.cancel(mealId, meal.analysisJobId)
            meal
        } ?: return
        deleted.googleHealthLogName?.let(fitbit::enqueue)
    }
}
