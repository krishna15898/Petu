package com.example.petu.feature.finance.domain.ingestion

import android.content.Context
import android.util.Log
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.ListenableWorker.Result
import androidx.work.WorkerParameters
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import java.time.Instant

private const val TAG = "FinanceIngestWorker"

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
            val messages = try {
                source.backfill(since)
            } catch (e: Exception) {
                // A source can fail independently of the others - e.g. petuFull's
                // SmsInboxSource before the user has actually granted READ_SMS (the
                // periodic worker is registered as soon as the flavor binds any source,
                // not gated on runtime permission). Don't let that block the rest of
                // this run or the high-water mark from advancing.
                Log.w(TAG, "backfill failed for source ${source.id}", e)
                emptyList()
            }
            messages.forEach { message ->
                try {
                    pipeline.process(message)
                } catch (e: Exception) {
                    // One malformed message shouldn't abort backfilling the rest.
                    Log.w(TAG, "failed to process a message from ${source.id}", e)
                }
            }
        }
        ingestState.setLastScanAt(startedAt)
        return Result.success()
    }
}
