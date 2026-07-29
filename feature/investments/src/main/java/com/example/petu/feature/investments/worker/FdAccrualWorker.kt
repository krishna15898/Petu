package com.example.petu.feature.investments.worker

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.petu.feature.investments.domain.accrual.AccrueFds
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject

@HiltWorker
class FdAccrualWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val accrueFds: AccrueFds,
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        accrueFds()
        return Result.success()
    }
}
