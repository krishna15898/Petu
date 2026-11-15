package com.mrperfectlyfine.petu.feature.finance.domain.rules

import com.mrperfectlyfine.petu.core.backup.BackupStateGate
import com.mrperfectlyfine.petu.feature.finance.data.db.FinanceDatabase
import com.mrperfectlyfine.petu.feature.finance.data.db.RuleMessageSource
import com.mrperfectlyfine.petu.feature.finance.data.model.AnalysisRule
import com.mrperfectlyfine.petu.feature.finance.domain.ingestion.RawMessage
import java.time.Instant
import javax.inject.Inject

class RuleMessageRepository @Inject constructor(
    private val db: FinanceDatabase,
    private val gate: BackupStateGate,
) {
    suspend fun page(query: String, after: RuleMessageSource?, generation: Long): List<RuleMessageSource> =
        gate.withStableState(generation) {
            db.rawMessageDao().ruleMessagePage(after?.postedAtEpochMs, after?.sourceKind ?: 0,
                after?.rowId ?: 0, query.trim(), PAGE_SIZE)
        }

    suspend fun draft(source: RuleMessageSource, generation: Long): AnalysisRule = gate.withStableState(generation) {
        require(source.bodyLength <= AnalysisRules.MAX_EXAMPLE_LENGTH) {
            "This message is too long for a rule. Choose a shorter message or create a blank rule."
        }
        val transaction = if (source.sourceKind == 0) {
            val capture = requireNotNull(db.rawMessageDao().getById(source.rowId)) { "This message is no longer available. Choose another message." }
            val linked = capture.resultingTxnId?.let { db.txnDao().getById(it) }
            return@withStableState AnalysisRules.draftFromMessage(
                RawMessage(capture.sourceId, capture.sender, capture.body, capture.postedAt,
                    capture.sourceLabel ?: "Captured message"), linked,
            )
        } else {
            require(source.sourceKind == 1) { "Choose a saved message." }
            requireNotNull(db.txnDao().getById(source.rowId)) { "This message is no longer available. Choose another message." }
        }
        val body = requireNotNull(transaction.sourceMessageBody) { "This message is no longer available. Choose another message." }
        AnalysisRules.draftFromMessage(RawMessage(transaction.sourceId ?: "notification",
            transaction.sourceSender.orEmpty(), body,
            Instant.ofEpochMilli(transaction.originalOccurredAtEpochMs ?: transaction.occurredAt.toEpochMilli()),
            "Saved transaction"), transaction)
    }

    companion object { const val PAGE_SIZE = 30 }
}
