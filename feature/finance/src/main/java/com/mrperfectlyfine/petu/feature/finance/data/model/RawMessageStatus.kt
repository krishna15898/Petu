package com.mrperfectlyfine.petu.feature.finance.data.model

/** Lifecycle of a captured [RawMessageRecord] through the ingestion pipeline. */
enum class RawMessageStatus {
    /** Claimed by the ingestion pipeline; an interrupted attempt may be resumed. */
    PROCESSING,

    /** The last attempt failed before a transaction could be committed; waiting for explicit user retry. */
    FAILED_RETRYABLE,

    /** Didn't parse (or parsed with low confidence) - waiting on the review queue. */
    PENDING_REVIEW,

    /** Parsed and turned into (or matched to) a [Txn]. */
    AUTO_MATCHED,

    /** The linked transaction was deleted; only explicit Track again may recreate it. */
    DELETED,

    /** Relevance filter or user determined this isn't a transaction. */
    IGNORED_NOT_TRANSACTION,

    /** Captured locally; its app is not enabled for automatic spend tracking. */
    IGNORED_APP_NOT_TRACKED,

    /** User dismissed it from the review queue without creating a transaction. */
    DISMISSED,
}
