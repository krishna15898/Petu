package com.mrperfectlyfine.petu.core.sharing.domain

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.mrperfectlyfine.petu.core.datastore.profile.ProfileStore
import com.mrperfectlyfine.petu.core.common.IoDispatcher
import com.mrperfectlyfine.petu.core.common.PetuDiagnostics
import com.mrperfectlyfine.petu.core.ui.feedback.ActionFeedback
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Provider
import javax.inject.Singleton
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Shell ownership gives every mini-app the same nearby session. */
@Singleton
class NearbySharingRuntime @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val profiles: ProfileStore,
    private val networkProvider: Provider<NearbySharingNetwork>,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
    private val feedback: ActionFeedback,
) {
    private val foregroundScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val initialized = AtomicBoolean(false)
    private val desiredForeground = MutableStateFlow(false)

    fun initialize() {
        if (!initialized.compareAndSet(false, true)) return
        WorkManager.getInstance(context).apply {
            cancelUniqueWork("finance.shared-expense-sync")
            enqueueUniquePeriodicWork(
                "sharing.nearby-sync",
                ExistingPeriodicWorkPolicy.KEEP,
                PeriodicWorkRequestBuilder<NearbySyncWorker>(15, TimeUnit.MINUTES)
                    .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                    .build(),
            )
        }
        // Keep domain trust observers process-owned, without constructing their databases
        // on Application/Service's main thread or waiting until a sharing screen opens.
        foregroundScope.launch {
            val network = try {
                withContext(ioDispatcher) { networkProvider.get() }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                initializationFailed(error)
                return@launch
            }
            try {
                desiredForeground.collectLatest { isForeground ->
                    if (isForeground) {
                        network.start()
                        profiles.profile.map { it.nearbyEnabled }.distinctUntilChanged().collect { enabled ->
                            NearbySharingService.updateFromVisibleActivity(context, enabled)
                        }
                    } else {
                        network.stop()
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                network.stop()
                initializationFailed(error)
            }
        }
    }

    fun onAppForegroundChanged(isForeground: Boolean) {
        desiredForeground.value = isForeground
    }

    private fun initializationFailed(error: Exception) {
        PetuDiagnostics.failure("sharing.runtime", "initialization_failed", error)
        feedback.show("Couldn't initialize nearby sharing. Restart Petu to try again.")
    }
}
