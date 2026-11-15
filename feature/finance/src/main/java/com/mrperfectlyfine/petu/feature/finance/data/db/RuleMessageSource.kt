package com.mrperfectlyfine.petu.feature.finance.data.db

/** Small history projection: full message bodies are read only after selection. */
data class RuleMessageSource(
    val sourceKind: Int,
    val rowId: Long,
    val postedAtEpochMs: Long,
    val sourceId: String,
    val sender: String,
    val sourceLabel: String?,
    val preview: String,
    val bodyLength: Int,
    val transactionId: Long?,
)
