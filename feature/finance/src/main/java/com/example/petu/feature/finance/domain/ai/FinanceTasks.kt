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

@Serializable
data class EnrichTransactionResponse(
    val title: String,
    val category: String,
)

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


private fun enrichTransactionSchema(): JsonObject = buildJsonObject {
    put("type", "object")
    putJsonObject("properties") {
        putJsonObject("title") { put("type", "string") }
        putJsonObject("category") {
            put("type", "string")
            putJsonArray("enum") { Category.entries.forEach { add(it.name) } }
        }
    }
    putJsonArray("required") { add("title"); add("category") }
    put("additionalProperties", false)
}

object FinanceTasks {
    /**
     * One local generation supplies both list-title and category for an already
     * persisted transaction. This is the durable/background path: keep it a single
     * turn because local models are slow and finance text never leaves the device.
     */
    val enrichTransaction = LlmTask(
        id = "finance.enrich_transaction",
        routing = RoutingPolicy.LOCAL_ONLY,
        serializer = EnrichTransactionResponse.serializer(),
        jsonSchema = enrichTransactionSchema(),
    )

    /**
     * Categorizes one unseen merchant - called once per merchant, not per transaction
     * (see `IngestPipeline.categorize`, which caches the result as a new `CategoryRule`).
     * Finance message content is local-only. The router uses a downloaded local model
     * when available and never falls back to an online provider; an unavailable local
     * model falls back to deterministic category handling in the caller.
     */
    val categorize = LlmTask(
        id = "finance.categorize",
        routing = RoutingPolicy.LOCAL_ONLY,
        serializer = CategorizeResponse.serializer(),
        jsonSchema = categorizeSchema(),
    )

    /**
     * Extracts a clean, human-readable transaction title from a raw message body -
     * called once per ingested transaction (titles are message-specific, not cacheable
     * per merchant the way category is; see `FinanceTitleExtractor`). Like [categorize],
     * raw finance text is local-only; failure falls back to the regex-parsed title.
     */
    val extractTitle = LlmTask(
        id = "finance.extract_title",
        routing = RoutingPolicy.LOCAL_ONLY,
        serializer = ExtractTitleResponse.serializer(),
        jsonSchema = extractTitleSchema(),
    )
}
