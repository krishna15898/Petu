package com.mrperfectlyfine.petu.feature.nutrition.domain.model

import kotlinx.serialization.Serializable

@Serializable
data class NutrientDetail(
    val name: String,
    val amount: Double,
    val unit: String,
    val percentOfDailyNeeds: Double? = null // Optional
)
