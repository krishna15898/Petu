package com.example.petu.feature.finance.domain.split

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.petu.core.datastore.profile.ProfileStore
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

/** A bounded, opt-in background discovery window. Android may defer periodic work. */
@HiltWorker
class FinanceSplitSyncWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val profiles: ProfileStore,
    private val network: FinanceSplitNetwork,
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        if (!profiles.snapshot().nearbyEnabled) return Result.success()
        // A recipient needs to listen even when it has no outgoing queue of its own.
        val owner = "worker:$id"
        network.acquire(owner)
        return try {
            network.wakePending()
            delay(30_000)
            Result.success()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            Result.failure()
        } finally { network.release(owner) }
    }
}
