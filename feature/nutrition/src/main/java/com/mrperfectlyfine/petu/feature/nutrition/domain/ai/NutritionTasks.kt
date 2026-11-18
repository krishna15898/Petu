package com.mrperfectlyfine.petu.feature.nutrition.domain.ai

import com.mrperfectlyfine.petu.core.ai.task.LlmCapability
import com.mrperfectlyfine.petu.core.ai.settings.AiMiniApp
import com.mrperfectlyfine.petu.core.ai.task.LlmTask
import com.mrperfectlyfine.petu.feature.nutrition.data.dto.ParsedNutritionResponse
import com.mrperfectlyfine.petu.feature.nutrition.domain.model.NutrientDetail
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.*

@Serializable
data class NutritionTargetsResponse(val targets: List<NutrientDetail>)

private fun parsedNutritionResponseSchema(): JsonObject = buildJsonObject {
    put("type", "object")
    putJsonObject("properties") {
        putJsonObject("foodName") { put("type", "string") }
        put("nutrients", NutritionOutput.amountsSchema())
    }
    putJsonArray("required") { add("foodName"); add("nutrients") }
    put("additionalProperties", false)
}

private fun nutritionTargetsResponseSchema(): JsonObject = buildJsonObject {
    put("type", "object")
    putJsonObject("properties") {
        put("targets", NutritionOutput.amountsSchema())
    }
    putJsonArray("required") { add("targets") }
    put("additionalProperties", false)
}

object NutritionTasks {
    val analyzeImage = LlmTask(
        prompt = NutritionPrompts.analyzeImage,
        miniApp = AiMiniApp.NUTRITION,
        id = "nutrition.analyze_image",
        serializer = NutritionOutput.serializer(ParsedNutritionResponse.serializer(), "nutrients"),
        jsonSchema = parsedNutritionResponseSchema(),
        requiredCapabilities = setOf(LlmCapability.VISION),
        maxOutputTokens = 1024,
    )
    val analyzeText = LlmTask(
        prompt = NutritionPrompts.analyzeText,
        miniApp = AiMiniApp.NUTRITION,
        id = "nutrition.analyze_text",
        serializer = NutritionOutput.serializer(ParsedNutritionResponse.serializer(), "nutrients"),
        jsonSchema = parsedNutritionResponseSchema(),
        maxOutputTokens = 1024,
    )
    val editWithAi = LlmTask(
        prompt = NutritionPrompts.editWithAi,
        miniApp = AiMiniApp.NUTRITION,
        id = "nutrition.edit_with_ai",
        serializer = NutritionOutput.serializer(ParsedNutritionResponse.serializer(), "nutrients"),
        jsonSchema = parsedNutritionResponseSchema(),
        maxOutputTokens = 1024,
    )
    val computeTargets = LlmTask(
        prompt = NutritionPrompts.computeTargets,
        miniApp = AiMiniApp.NUTRITION,
        id = "nutrition.compute_targets",
        serializer = NutritionOutput.serializer(NutritionTargetsResponse.serializer(), "targets"),
        jsonSchema = nutritionTargetsResponseSchema(),
        maxOutputTokens = 1024,
    )
    val all = listOf(analyzeImage, analyzeText, editWithAi, computeTargets)
}
