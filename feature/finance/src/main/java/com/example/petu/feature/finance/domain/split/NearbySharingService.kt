package com.example.petu.feature.finance.domain.split

import android.app.Service
import android.content.Intent
import android.os.IBinder
import com.example.petu.core.backup.AutoBackupScheduler
import com.example.petu.core.datastore.profile.ProfileStore
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Handles old Pause PendingIntents without sharing the common service's owner or
 * notification. The shell starts the common service from a visible Activity.
 */
@AndroidEntryPoint
class NearbySharingService : Service() {
    @Inject lateinit var profiles: ProfileStore
    @Inject lateinit var autoBackupScheduler: AutoBackupScheduler
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == "com.example.petu.NEARBY_PAUSE") {
            scope.launch {
                try {
                    profiles.setNearbyEnabled(false)
                    autoBackupScheduler.requestBackup()
                } finally {
                    stopSelf(startId)
                }
            }
        } else stopSelf(startId)
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
