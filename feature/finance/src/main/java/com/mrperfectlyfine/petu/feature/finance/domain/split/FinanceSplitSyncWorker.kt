package com.mrperfectlyfine.petu.feature.finance.domain.split

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.mrperfectlyfine.petu.core.sharing.domain.NearbySyncRunner
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject

/** Compatibility for persisted WorkManager jobs from before shared nearby ownership. */
@HiltWorker
class FinanceSplitSyncWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val runner: NearbySyncRunner,
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = if (runner.run("worker:$id")) Result.success() else Result.failure()
}
