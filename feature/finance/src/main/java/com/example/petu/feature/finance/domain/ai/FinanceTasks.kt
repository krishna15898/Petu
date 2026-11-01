package com.example.petu.feature.finance.domain.ai

import com.example.petu.core.ai.settings.AiMiniApp
import com.example.petu.core.ai.task.LlmTask
import com.example.petu.core.ai.task.RoutingPolicy
import com.example.petu.feature.finance.data.model.Category
import com.example.petu.feature.finance.domain.rules.RuleAnalysisResult
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.*

@Serializable
data class CategorizeResponse(val category: String)

@Serializable
data class ExtractTitleResponse(val title: String)

/**
 * JSON-schema mode, not the enum-label mode `04-feature-specs/finance.md` originally
 * envisioned - `LlmService` has no enum-label decoding path (`PROGRESS.md`'s P8 entry
 * flags it as a still-open follow-up), so this reuses the same schema+serializer
 * decode path every other `LlmTask` in the app already relies on rather than building
 * that decoding infra as a side effect of one categorization call.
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
     * Uses the Spends model. If that model is local, callers can hand the
     * work to the durable local worker; if it is online, the selected provider runs
     * directly. Any failure still falls back to deterministic category handling.
     */
    val categorize = LlmTask(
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
     * this follows the same Spends model; failure falls back to the regex-parsed title.
     */
    val extractTitle = LlmTask(
        miniApp = AiMiniApp.SPENDS,
        id = "finance.extract_title",
        routing = RoutingPolicy.DEFAULT,
        serializer = ExtractTitleResponse.serializer(),
        jsonSchema = extractTitleSchema(),
        maxOutputTokens = 128,
    )
}
