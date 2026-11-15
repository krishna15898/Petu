package com.mrperfectlyfine.petu.core.integrations.googlehealth

data class GoogleHealthFoodLogEntry(
    val foodName: String,
    val timestampMillis: Long,
    val nutrients: List<HealthNutrient>,
    val expectedUserId: String? = null,
)

data class HealthNutrient(val name: String, val amount: Double, val unit: String)
