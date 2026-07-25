package com.example.petu.feature.finance.domain.ingestion

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.ListenableWorker.Result
import androidx.work.WorkerParameters
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import java.time.Instant

/**
 * Periodic catch-up scan (`WorkerRegistration "finance.ingest-scan"`, registered by
 * `FinanceMiniApp` only when [sources] is non-empty): calls `backfill()` on every bound
 * [TransactionSource] - in practice just `SmsInboxSource`, since
 * `NotificationListenerSource` is live-only and has nothing to backfill. A no-op in
 * the "play" flavor (there `sources` is empty and the worker isn't even registered).
 */
@HiltWorker
class FinanceIngestWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val sources: Set<@JvmSuppressWildcards TransactionSource>,
    private val pipeline: IngestPipeline,
    private val ingestState: FinanceIngestState,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val since = ingestState.lastScanAt() ?: Instant.EPOCH
        val startedAt = Instant.now()
        sources.forEach { source ->
            source.backfill(since).forEach { message -> pipeline.process(message) }
        }
        ingestState.setLastScanAt(startedAt)
        return Result.success()
    }
}
