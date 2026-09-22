package com.example.petu.feature.finance.data.model

/** Lifecycle of a captured [RawMessageRecord] through the ingestion pipeline. */
enum class RawMessageStatus {
    /** Claimed by the ingestion pipeline; a duplicate may retry this after a prior failed attempt. */
    PROCESSING,

    /** The last attempt failed before a transaction could be committed; safe to retry. */
    FAILED_RETRYABLE,

    /** Deterministic transaction is committed; local title/category enrichment is queued. */
    AI_PENDING,

    /** Local enrichment could not produce a result; deterministic transaction remains valid. */
    AI_FAILED,

    /** Didn't parse (or parsed with low confidence) - waiting on the review queue. */
    PENDING_REVIEW,

    /** Parsed and turned into (or matched to) a [Txn]. */
    AUTO_MATCHED,

    /** Relevance filter or user determined this isn't a transaction. */
    IGNORED_NOT_TRANSACTION,

    /** User dismissed it from the review queue without creating a transaction. */
    DISMISSED,
}
