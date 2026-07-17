package com.example.petu.feature.nutrition.domain.ai

import com.example.petu.core.ai.task.LlmTask
import com.example.petu.feature.nutrition.domain.model.NutrientDetail
import com.example.petu.feature.nutrition.data.dto.ParsedNutritionResponse
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.*

@Serializable
data class NutritionTargetsResponse(val targets: List<NutrientDetail>)

/** JSON-schema shape of [NutrientDetail], for structured-output requests. */
private fun nutrientDetailSchema(): JsonObject = buildJsonObject {
    put("type", "object")
    putJsonObject("properties") {
        putJsonObject("name") { put("type", "string") }
        putJsonObject("amount") { put("type", "number") }
        putJsonObject("unit") { put("type", "string") }
    }
    putJsonArray("required") {
        add("name")
        add("amount")
        add("unit")
    }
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
    putJsonArray("required") {
        add("foodName")
        add("nutrients")
    }
}

private fun nutritionTargetsResponseSchema(): JsonObject = buildJsonObject {
    put("type", "object")
    putJsonObject("properties") {
        putJsonObject("targets") {
            put("type", "array")
            put("items", nutrientDetailSchema())
        }
    }
    putJsonArray("required") {
        add("targets")
    }
}

object NutritionTasks {
    val analyzeImage = LlmTask(
        id = "nutrition.analyze_image",
        serializer = ParsedNutritionResponse.serializer(),
        jsonSchema = parsedNutritionResponseSchema(),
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
