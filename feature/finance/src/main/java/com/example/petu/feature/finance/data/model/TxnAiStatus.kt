package com.example.petu.feature.finance.data.model

/** Durable lifecycle for background local-AI enrichment of captured transactions. */
enum class TxnAiStatus {
    NOT_REQUIRED,
    PENDING,
    COMPLETE,
    FAILED,
}
