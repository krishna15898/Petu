package com.example.petu.feature.nutrition.domain.ai

import com.example.petu.core.ai.task.LlmCapability
import com.example.petu.core.ai.task.LlmTask
import com.example.petu.feature.nutrition.data.dto.ParsedNutritionResponse
import com.example.petu.feature.nutrition.domain.model.NutrientDetail
import com.example.petu.feature.nutrition.domain.model.Nutrients
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.*

@Serializable
data class NutritionTargetsResponse(val targets: List<NutrientDetail>)

private fun nutrientDetailSchema(): JsonObject = buildJsonObject {
    put("type", "object")
    putJsonObject("properties") {
        putJsonObject("name") {
            put("type", "string")
            putJsonArray("enum") { Nutrients.allNutrients.forEach { add(it) } }
        }
        putJsonObject("amount") { put("type", "number") }
        putJsonObject("unit") { put("type", "string") }
    }
    putJsonArray("required") { add("name"); add("amount"); add("unit") }
    put("additionalProperties", false)
}

private fun parsedNutritionResponseSchema(): JsonObject = buildJsonObject {
    put("type", "object")
    putJsonObject("properties") {
        putJsonObject("foodName") { put("type", "string") }
        putJsonObject("nutrients") {
            put("type", "array")
            put("items", nutrientDetailSchema())
        }
    }
    putJsonArray("required") { add("foodName"); add("nutrients") }
    put("additionalProperties", false)
}

private fun nutritionTargetsResponseSchema(): JsonObject = buildJsonObject {
    put("type", "object")
    putJsonObject("properties") {
        putJsonObject("targets") {
            put("type", "array")
            put("items", nutrientDetailSchema())
        }
    }
    putJsonArray("required") { add("targets") }
}

object NutritionTasks {
    val analyzeImage = LlmTask(
        id = "nutrition.analyze_image",
        serializer = ParsedNutritionResponse.serializer(),
        jsonSchema = parsedNutritionResponseSchema(),
        requiredCapabilities = setOf(LlmCapability.VISION),
    )
    val analyzeText = LlmTask(
        id = "nutrition.analyze_text",
        serializer = ParsedNutritionResponse.serializer(),
        jsonSchema = parsedNutritionResponseSchema(),
    )
    val editWithAi = LlmTask(
        id = "nutrition.edit_with_ai",
        serializer = ParsedNutritionResponse.serializer(),
        jsonSchema = parsedNutritionResponseSchema(),
    )
    val computeTargets = LlmTask(
        id = "nutrition.compute_targets",
        serializer = NutritionTargetsResponse.serializer(),
        jsonSchema = nutritionTargetsResponseSchema(),
    )
}
