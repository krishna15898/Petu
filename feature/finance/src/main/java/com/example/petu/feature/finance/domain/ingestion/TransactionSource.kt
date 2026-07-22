package com.example.petu.feature.finance.domain.ingestion

import kotlinx.coroutines.flow.Flow
import java.time.Instant

/**
 * A source of transaction messages - notification listener, SMS inbox, and (not built
 * yet, see the SMS-ingestion plan's "Extensibility" section) future bank-statement-PDF
 * or email sources. Each implementation is bound into a Hilt `Set<TransactionSource>`;
 * which ones exist in a given build is controlled by which flavor-scoped source set
 * compiles it in (see docs/super-app/adr/ADR-005-transaction-ingestion.md).
 */
interface TransactionSource {
    val id: String

    /** Live events while the app process can observe them. Not every source can do this - e.g. SmsInboxSource returns emptyFlow(). */
    fun events(): Flow<RawMessage>

    /** Catch-up scan (WorkManager-scheduled + manual "scan now"). Not every source can do this - e.g. NotificationListenerSource returns emptyList(), no history exists before it was enabled. */
    suspend fun backfill(since: Instant): List<RawMessage>
}

/** Stable [TransactionSource.id] values, shared with [RawMessage.sourceId] so IngestPipeline's source-attribution logic doesn't rely on string literals scattered across modules. */
object TransactionSourceIds {
    const val NOTIFICATION = "notification"
    const val SMS_INBOX = "sms_inbox"
}
