package com.mrperfectlyfine.petu.feature.nutrition.data.dto

import com.mrperfectlyfine.petu.feature.nutrition.domain.model.NutrientDetail
import kotlinx.serialization.Serializable

@Serializable
data class ParsedNutritionResponse(
    val foodName: String,
    val nutrients: List<NutrientDetail>
)