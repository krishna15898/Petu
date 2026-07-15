package com.example.petu.feature.nutrition.domain.ai

import com.example.petu.core.ai.task.LlmTask
import com.example.petu.feature.nutrition.domain.model.NutrientDetail
import com.example.petu.feature.nutrition.data.dto.ParsedNutritionResponse
import kotlinx.serialization.Serializable

@Serializable
data class NutritionTargetsResponse(val targets: List<NutrientDetail>)

object NutritionTasks {
    val analyzeImage = LlmTask(
        id = "nutrition.analyze_image",
        serializer = ParsedNutritionResponse.serializer(),
    )

    val analyzeText = LlmTask(
        id = "nutrition.analyze_text",
        serializer = ParsedNutritionResponse.serializer(),
    )

    val editWithAi = LlmTask(
        id = "nutrition.edit_with_ai",
        serializer = ParsedNutritionResponse.serializer(),
    )

    val computeTargets = LlmTask(
        id = "nutrition.compute_targets",
        serializer = NutritionTargetsResponse.serializer(),
    )
}
