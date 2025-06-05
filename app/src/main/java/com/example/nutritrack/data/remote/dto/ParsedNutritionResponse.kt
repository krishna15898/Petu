package com.example.nutritrack.data.remote.dto

import com.example.nutritrack.core.model.NutrientDetail
import kotlinx.serialization.Serializable

@Serializable
data class ParsedNutritionResponse(
    val foodName: String,
    val nutrients: List<NutrientDetail>
)