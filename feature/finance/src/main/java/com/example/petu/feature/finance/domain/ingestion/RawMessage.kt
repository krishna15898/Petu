package com.example.petu.feature.finance.domain.ingestion

import java.time.Instant

/** A captured notification/SMS body, before any parsing. */
data class RawMessage(
    val sourceId: String,
    val sender: String,
    val body: String,
    val postedAt: Instant,
)
