package com.example.petu.feature.nutrition.data.dto

import com.example.petu.feature.nutrition.domain.model.NutrientDetail
import kotlinx.serialization.Serializable

@Serializable
data class ParsedNutritionResponse(
    val foodName: String,
    val nutrients: List<NutrientDetail>
)