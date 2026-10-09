package com.example.petu.core.sharing.domain

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.example.petu.core.datastore.profile.ProfileStore
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** Shell ownership gives every mini-app the same nearby session. */
@Singleton
class NearbySharingRuntime @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val profiles: ProfileStore,
    private val network: NearbySharingNetwork,
) {
    private val foregroundScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var profileObserver: Job? = null

    fun initialize() {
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
    }

    fun onAppForegroundChanged(isForeground: Boolean) {
        if (isForeground) {
            network.start()
            if (profileObserver?.isActive != true) {
                profileObserver = foregroundScope.launch {
                    profiles.profile.map { it.nearbyEnabled }.distinctUntilChanged().collect { enabled ->
                        NearbySharingService.updateFromVisibleActivity(context, enabled)
                    }
                }
            }
        } else {
            network.stop()
            profileObserver?.cancel()
            profileObserver = null
        }
    }
}
