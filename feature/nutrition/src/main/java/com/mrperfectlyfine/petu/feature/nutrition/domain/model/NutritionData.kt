package com.mrperfectlyfine.petu.feature.nutrition.domain.model

import kotlinx.serialization.Serializable

@Serializable
data class NutritionData(
    val foodItem: String,
    val calories: Int,
    val protein: NutrientDetail,
    val carbohydrates: NutrientDetail,
    val fat: NutrientDetail,
    val vitamins: List<NutrientDetail>? = null, // Optional
    val minerals: List<NutrientDetail>? = null  // Optional
)
