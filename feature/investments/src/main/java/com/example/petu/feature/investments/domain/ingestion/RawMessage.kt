package com.example.petu.feature.investments.domain.ingestion

import java.time.Instant

/**
 * A captured notification/SMS body, before any parsing. Own copy of finance's
 * identically-shaped type, not shared (ADR-010) - this module's independence was a
 * deliberate choice, not an oversight.
 */
data class RawMessage(
    val sourceId: String,
    val sender: String,
    val body: String,
    val postedAt: Instant,
    val sourceLabel: String = "Notification",
)
