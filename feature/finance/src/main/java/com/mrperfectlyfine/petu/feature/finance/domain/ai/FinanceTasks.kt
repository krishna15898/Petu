package com.mrperfectlyfine.petu.feature.finance.domain.ai

import com.mrperfectlyfine.petu.core.ai.settings.AiMiniApp
import com.mrperfectlyfine.petu.core.ai.task.LlmTask
import com.mrperfectlyfine.petu.core.ai.task.RoutingPolicy
import com.mrperfectlyfine.petu.feature.finance.data.model.Category
import com.mrperfectlyfine.petu.feature.finance.domain.rules.RuleAnalysisResult
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.*

@Serializable
data class CategorizeResponse(val category: String)

@Serializable
data class ExtractTitleResponse(val title: String)

/**
 * Uses the shared JSON-schema and serializer decoding path. The category schema
 * restricts output to the current built-in category names.
 */
private fun categorizeSchema(): JsonObject = buildJsonObject {
    put("type", "object")
    putJsonObject("properties") {
        putJsonObject("category") {
            put("type", "string")
            putJsonArray("enum") { Category.entries.forEach { add(it.name) } }
        }
    }
    putJsonArray("required") { add("category") }
}

private fun extractTitleSchema(): JsonObject = buildJsonObject {
    put("type", "object")
    putJsonObject("properties") {
        putJsonObject("title") { put("type", "string") }
    }
    putJsonArray("required") { add("title") }
}

object FinanceTasks {
    val analyzeRule = LlmTask(
        prompt = FinancePrompts.analyzeRule,
        miniApp = AiMiniApp.SPENDS,
        id = "finance.analyze_rule",
        routing = RoutingPolicy.DEFAULT,
        serializer = RuleAnalysisResult.serializer(),
        maxOutputTokens = 256,
        jsonSchema = buildJsonObject {
            put("type", "object")
            putJsonObject("properties") {
                // Gemini responseSchema accepts scalar type enums, not JSON Schema
                // union arrays. Unselected scalar values are filtered by RuleAnalysisService.
                listOf("title", "category", "direction").forEach { field ->
                    putJsonObject(field) { put("type", "string") }
                }
                putJsonObject("amountMinor") { put("type", "integer") }
            }
            putJsonArray("required") { listOf("title", "category", "amountMinor", "direction").forEach { add(it) } }
        },
    )
    /**
     * Categorizes one unseen merchant - called once per merchant, not per transaction
     * (see `IngestPipeline.categorize`, which caches the result as a new `CategoryRule`).
     * Uses the selected Spends model through durable background work. A provider
     * failure preserves parsed values and waits for explicit Retry; it never
     * switches providers or silently treats the failed analysis as complete.
     */
    val categorize = LlmTask(
        prompt = FinancePrompts.categorize,
        miniApp = AiMiniApp.SPENDS,
        id = "finance.categorize",
        routing = RoutingPolicy.DEFAULT,
        serializer = CategorizeResponse.serializer(),
        jsonSchema = categorizeSchema(),
        maxOutputTokens = 64,
    )

    /**
     * Extracts a clean, human-readable transaction title from a raw message body -
     * called once per ingested transaction (titles are message-specific, not cacheable
     * per merchant the way category is; see `FinanceTitleExtractor`). Like [categorize],
     * this follows the same pinned Spends model in durable background work. Failure
     * retains the parsed title and exposes explicit Retry.
     */
    val extractTitle = LlmTask(
        prompt = FinancePrompts.extractTitle,
        miniApp = AiMiniApp.SPENDS,
        id = "finance.extract_title",
        routing = RoutingPolicy.DEFAULT,
        serializer = ExtractTitleResponse.serializer(),
        jsonSchema = extractTitleSchema(),
        maxOutputTokens = 128,
    )
    val all = listOf(analyzeRule, categorize, extractTitle)
}
