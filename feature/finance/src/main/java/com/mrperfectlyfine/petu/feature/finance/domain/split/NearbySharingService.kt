package com.mrperfectlyfine.petu.feature.finance.domain.split

import android.app.Service
import android.content.Intent
import android.os.IBinder
import com.mrperfectlyfine.petu.core.backup.AutoBackupScheduler
import com.mrperfectlyfine.petu.core.backup.BackupStateGate
import com.mrperfectlyfine.petu.core.backup.BackupStateException
import com.mrperfectlyfine.petu.core.ui.feedback.ActionFeedback
import kotlinx.coroutines.CancellationException
import com.mrperfectlyfine.petu.core.datastore.profile.ProfileStore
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
    @Inject lateinit var stateGate: BackupStateGate
    @Inject lateinit var feedback: ActionFeedback
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == "com.mrperfectlyfine.petu.NEARBY_PAUSE") {
            val generation = try { stateGate.captureCommandGeneration() }
            catch (blocked: BackupStateException) {
                feedback.show(blocked.message.orEmpty())
                stopSelf(startId)
                return START_NOT_STICKY
            }
            scope.launch {
                try {
                    stateGate.withStableState(expectedGeneration = generation) {
                        profiles.setNearbyEnabled(false)
                        autoBackupScheduler.requestBackup()
                    }
                } catch (cancelled: CancellationException) { throw cancelled }
                catch (blocked: BackupStateException) { feedback.show(blocked.message.orEmpty()) }
                finally {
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
