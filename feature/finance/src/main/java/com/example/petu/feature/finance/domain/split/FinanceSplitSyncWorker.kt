package com.example.petu.feature.finance.domain.split

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.petu.core.datastore.profile.ProfileStore
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.delay

/**
 * Best-effort safety net for queued shares when Petu isn't foreground.
 * WorkManager may defer this; foreground app sessions still sync immediately.
 */
@HiltWorker
class FinanceSplitSyncWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val profiles: ProfileStore,
    private val sharing: SharingRepository,
    private val network: FinanceSplitNetwork,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        if (!sharing.hasPending()) return Result.success()
        if (!profiles.snapshot().nearbyEnabled) return Result.success()

        val owner = "worker:$id"
        network.acquire(owner)
        return try {
            sharing.retryPending()
            network.retryNow()
            delay(25_000)
            Result.success()
        } catch (_: Exception) {
            Result.retry()
        } finally {
            network.release(owner)
        }
    }
}
