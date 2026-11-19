package com.mrperfectlyfine.petu.feature.nutrition.data.model

import com.mrperfectlyfine.petu.feature.nutrition.data.dto.ParsedNutritionResponse
import kotlinx.serialization.Serializable

@Serializable
data class MealInputContext(
    val description: String? = null,
    val favourite: ParsedNutritionResponse? = null,
)
