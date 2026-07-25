package com.example.petu.feature.finance.data.model

/** Lifecycle of a captured [RawMessageRecord] through the ingestion pipeline. */
enum class RawMessageStatus {
    /** Didn't parse (or parsed with low confidence) - waiting on the review queue. */
    PENDING_REVIEW,

    /** Parsed and turned into (or matched to) a [Txn]. */
    AUTO_MATCHED,

    /** Relevance filter or user determined this isn't a transaction. */
    IGNORED_NOT_TRANSACTION,

    /** User dismissed it from the review queue without creating a transaction. */
    DISMISSED,
}
