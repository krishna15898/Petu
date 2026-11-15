package com.mrperfectlyfine.petu.feature.finance.domain.ingestion

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.mrperfectlyfine.petu.core.common.PetuDiagnostics
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.CancellationException

/** Runs once on scheduling, then daily; never retries failed AI, sync or ingestion. */
@HiltWorker
class NotificationRetentionWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val retention: NotificationRetention,
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = try {
        retention.prune()
        Result.success()
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (error: Exception) {
        PetuDiagnostics.failure("finance.retention", "cleanup_failed", error)
        Result.failure()
    }
}
