package com.mrperfectlyfine.petu.feature.nutrition.domain.async

import android.content.Context
import com.mrperfectlyfine.petu.core.common.IoDispatcher
import com.mrperfectlyfine.petu.core.common.PetuDiagnostics
import com.mrperfectlyfine.petu.feature.nutrition.data.db.LoggedMealDao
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
import com.mrperfectlyfine.petu.core.ui.feedback.ActionFeedback
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class GoogleHealthMealDeletionScheduler @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val feedback: ActionFeedback,
    private val meals: LoggedMealDao,
    @IoDispatcher dispatcher: CoroutineDispatcher,
    private val health: com.mrperfectlyfine.petu.core.integrations.googlehealth.GoogleHealthAuthRepository,
) {
    private val scope = CoroutineScope(SupervisorJob() + dispatcher)
    private var recovery: Job? = null

    /** Observe both committed deletions and startup recovery without delaying a screen. */
    @Synchronized
    fun resumePending() {
        if (health.isSyncDisabled) return
        if (recovery?.isActive == true) return
        recovery = scope.launch {
            try {
                meals.pendingGoogleHealthDeletions().collect { ids -> ids.forEach(::enqueue) }
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (error: Exception) {
                PetuDiagnostics.failure("nutrition.fitbit_delete", "recovery_failed", error)
                feedback.show(FAILURE_MESSAGE)
            }
        }
    }

    fun enqueue(logId: String) {
        if (health.isSyncDisabled) return
        try {
            val request = OneTimeWorkRequestBuilder<GoogleHealthMealDeletionWorker>()
                .setInputData(Data.Builder().putString(KEY_LOG_ID, logId).putBoolean(KEY_OUTBOX, true).build())
                .setBackoffCriteria(BackoffPolicy.LINEAR, 10, TimeUnit.SECONDS)
                .build()
            // Independent of a screen/ViewModel; WorkManager retains the ID across restarts.
            WorkManager.getInstance(context).enqueueUniqueWork(
                "nutrition.google-health-delete.$logId", ExistingWorkPolicy.KEEP, request,
            )
        } catch (_: Exception) {
            feedback.show(FAILURE_MESSAGE)
        }
    }

    companion object {
        const val KEY_LOG_ID = "google_health_log_name"
        const val KEY_OUTBOX = "google_health_deletion_outbox"
        const val FAILURE_MESSAGE = "Couldn't delete this meal from Google Health."
    }
}
