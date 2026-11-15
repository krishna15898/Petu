package com.mrperfectlyfine.petu.core.sharing.domain

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject

@HiltWorker
class NearbySyncWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val runner: NearbySyncRunner,
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = if (runner.run("worker:$id")) Result.success() else Result.failure()
}
