package com.example.petu.data.remote.dto

import com.example.petu.core.model.NutrientDetail
import kotlinx.serialization.Serializable

@Serializable
data class ParsedNutritionResponse(
    val foodName: String,
    val nutrients: List<NutrientDetail>
)