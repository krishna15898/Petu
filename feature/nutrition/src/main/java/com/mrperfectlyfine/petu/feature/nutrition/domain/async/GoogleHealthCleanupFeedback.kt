package com.mrperfectlyfine.petu.feature.nutrition.domain.async

import android.content.Context
import android.widget.Toast
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringSetPreferencesKey
import com.mrperfectlyfine.petu.core.common.IoDispatcher
import com.mrperfectlyfine.petu.core.common.PetuDiagnostics
import com.mrperfectlyfine.petu.core.datastore.DataStoreFactory
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** Same-install delivery receipts, excluded from portable backups like the cleanup outbox. */
@Singleton
class GoogleHealthCleanupFeedback @Inject constructor(
    factory: DataStoreFactory,
    @param:ApplicationContext private val context: Context,
    @IoDispatcher dispatcher: CoroutineDispatcher,
) {
    // Keep the physical receipt namespace so upgrade does not discard an unseen warning.
    private val store = factory.forFeature("fitbit_cleanup_feedback")
    private val key = stringSetPreferencesKey("pending_log_ids")
    internal val pending = store.data.map { it[key].orEmpty() }.distinctUntilChanged()
    private val scope = CoroutineScope(SupervisorJob() + dispatcher)
    private var delivery: Job? = null

    /** Must commit before retiring the last cleanup handle; no network request is made here. */
    suspend fun record(logId: String) {
        store.edit { it[key] = it[key].orEmpty() + logId.toString() }
    }

    @Synchronized
    fun onAppForegroundChanged(foreground: Boolean) {
        if (!foreground) { delivery?.cancel(); delivery = null; return }
        if (delivery?.isActive == true) return
        delivery = scope.launch {
            try {
                pending.collect { ids ->
                    for (id in ids) {
                        withContext(Dispatchers.Main.immediate) {
                            Toast.makeText(context, GoogleHealthMealDeletionScheduler.FAILURE_MESSAGE, Toast.LENGTH_LONG).show()
                        }
                        // A crash/cancellation before this commit may repeat the toast,
                        // but cannot silently consume it or send another GoogleHealth request.
                        store.edit { it[key] = it[key].orEmpty() - id }
                    }
                }
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (error: Exception) {
                PetuDiagnostics.failure("nutrition.fitbit_delete", "feedback_delivery_failed", error)
            }
        }
    }
}
