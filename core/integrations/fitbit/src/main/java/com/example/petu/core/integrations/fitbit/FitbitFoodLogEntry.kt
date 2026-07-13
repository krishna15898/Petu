package com.example.petu.core.integrations.fitbit

/**
 * A feature-agnostic food log entry. Callers translate their own domain models (e.g.
 * a nutrition mini-app's LoggedMeal) into this before calling [FitbitAuthRepository] -
 * this module has no knowledge of any feature's data model, per the shared-integration
 * pattern in docs/super-app/00-overview.md.
 *
 * [nutrients] is keyed by generic nutrient name ("calories", "fat", "carbohydrates",
 * "fiber", "sugar", "protein", "sodium" are the ones Fitbit's food-log API accepts;
 * anything else is ignored).
 */
data class FitbitFoodLogEntry(
    val foodName: String,
    val timestampMillis: Long,
    val nutrients: Map<String, Double>,
)
