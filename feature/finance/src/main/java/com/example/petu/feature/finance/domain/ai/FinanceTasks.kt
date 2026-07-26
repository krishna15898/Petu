package com.example.petu.feature.finance.domain.ai

import com.example.petu.core.ai.task.LlmTask
import com.example.petu.core.ai.task.RoutingPolicy
import com.example.petu.feature.finance.data.model.Category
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
    /**
     * Categorizes one unseen merchant - called once per merchant, not per transaction
     * (see `IngestPipeline.categorize`, which caches the result as a new `CategoryRule`).
     * Runs against whichever model the user has selected in Settings - local or online,
     * tried exactly once; a failure (including an unavailable local model) falls back to
     * `Category.OTHER`, never to a different provider (see `FinanceCategorizer`).
     */
    val categorize = LlmTask(
        id = "finance.categorize",
        routing = RoutingPolicy.DEFAULT,
        serializer = CategorizeResponse.serializer(),
        jsonSchema = categorizeSchema(),
    )

    /**
     * Extracts a clean, human-readable transaction title from a raw message body -
     * called once per ingested transaction (titles are message-specific, not cacheable
     * per merchant the way category is; see `FinanceTitleExtractor`). Same one-try,
     * whichever-model-is-selected policy as [categorize] - a failure falls back to the
     * regex-parsed merchant text, never to a different provider.
     */
    val extractTitle = LlmTask(
        id = "finance.extract_title",
        routing = RoutingPolicy.DEFAULT,
        serializer = ExtractTitleResponse.serializer(),
        jsonSchema = extractTitleSchema(),
    )
}
