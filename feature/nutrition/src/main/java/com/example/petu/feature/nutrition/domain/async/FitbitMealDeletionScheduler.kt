package com.example.petu.feature.nutrition.domain.async

import android.content.Context
import com.example.petu.core.common.IoDispatcher
import com.example.petu.core.common.PetuDiagnostics
import com.example.petu.feature.nutrition.data.db.LoggedMealDao
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.collect
import androidx.work.BackoffPolicy
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.example.petu.core.ui.feedback.ActionFeedback
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class FitbitMealDeletionScheduler @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val feedback: ActionFeedback,
    private val meals: LoggedMealDao,
    @IoDispatcher dispatcher: CoroutineDispatcher,
) {
    private val scope = CoroutineScope(SupervisorJob() + dispatcher)
    private var recovery: Job? = null

    /** Observe both committed deletions and startup recovery without delaying a screen. */
    @Synchronized
    fun resumePending() {
        if (recovery?.isActive == true) return
        recovery = scope.launch {
            try {
                meals.pendingFitbitDeletions().collect { ids -> ids.forEach(::enqueue) }
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (error: Exception) {
                PetuDiagnostics.failure("nutrition.fitbit_delete", "recovery_failed", error)
                feedback.show(FAILURE_MESSAGE)
            }
        }
    }

    fun enqueue(logId: Long) {
        try {
            val request = OneTimeWorkRequestBuilder<FitbitMealDeletionWorker>()
                .setInputData(Data.Builder().putLong(KEY_LOG_ID, logId).putBoolean(KEY_OUTBOX, true).build())
                .setBackoffCriteria(BackoffPolicy.LINEAR, 10, TimeUnit.SECONDS)
                .build()
            // Independent of a screen/ViewModel; WorkManager retains the ID across restarts.
            WorkManager.getInstance(context).enqueueUniqueWork(
                "nutrition.fitbit-delete.$logId", ExistingWorkPolicy.KEEP, request,
            )
        } catch (_: Exception) {
            feedback.show(FAILURE_MESSAGE)
        }
    }

    companion object {
        const val KEY_LOG_ID = "fitbit_log_id"
        const val KEY_OUTBOX = "fitbit_deletion_outbox"
        const val FAILURE_MESSAGE = "Couldn't delete this meal from Fitbit."
    }
}
