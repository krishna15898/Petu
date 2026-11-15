package com.mrperfectlyfine.petu.feature.finance.domain.ingestion

import java.time.Instant

/** A captured notification/SMS body, before any parsing. */
data class RawMessage(
    val sourceId: String,
    val sender: String,
    val body: String,
    val postedAt: Instant,
    /** Human-readable capture channel for display (e.g. "SMS", "Google Pay") - distinct from [sender], which stays the raw package name for audit/dedup purposes. */
    val sourceLabel: String = "Notification",
    /** Stable Android identity for bodyless notifications only; retained through their hash. */
    val notificationKey: String? = null,
)
