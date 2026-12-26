package com.mrperfectlyfine.petu.core.sharing.domain

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.mrperfectlyfine.petu.core.datastore.profile.ProfileStore
import com.mrperfectlyfine.petu.core.backup.AutoBackupScheduler
import com.mrperfectlyfine.petu.core.backup.BackupStateGate
import com.mrperfectlyfine.petu.core.backup.BackupStateException
import com.mrperfectlyfine.petu.core.ui.feedback.ActionFeedback
import kotlinx.coroutines.CancellationException
import com.mrperfectlyfine.petu.core.miniapp.PetuDeepLinks
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * User-visible, opt-in nearby presence while Petu is not on screen. Started only by
 * a visible activity; WorkManager is a bounded fallback after system interruption.
 */
@AndroidEntryPoint
class NearbySharingService : Service() {
    @Inject lateinit var profiles: ProfileStore
    @Inject lateinit var network: NearbySharingNetwork
    @Inject lateinit var autoBackupScheduler: AutoBackupScheduler
    @Inject lateinit var stateGate: BackupStateGate
    @Inject lateinit var feedback: ActionFeedback
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onCreate() {
        super.onCreate()
        val notifications = getSystemService(NotificationManager::class.java)
        notifications.createNotificationChannel(NotificationChannel(CHANNEL, "Nearby sharing", NotificationManager.IMPORTANCE_LOW))
        val pause = PendingIntent.getService(this, 0, Intent(this, NearbySharingService::class.java).setAction(PAUSE),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val open = PetuDeepLinks.notificationPendingIntent(
            context = this,
            uri = Uri.parse("petu://settings/people"),
            requestCode = NOTIFICATION_ID,
        )
        val notification = NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(com.mrperfectlyfine.petu.core.common.R.drawable.ic_petu_notification)
            .setContentTitle("Petu nearby sharing is on")
            .setContentText("Approved shares sync over Wi-Fi or Bluetooth. Tap Pause to stop.")
            .setContentIntent(open)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .addAction(android.R.drawable.ic_media_pause, "Pause sharing", pause)
            .build()
        // minSdk is 29; connectedDevice requires no runtime permission when
        // CHANGE_WIFI_MULTICAST_STATE is declared (also required for NSD here).
        startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE)
        scope.launch {
            profiles.profile.map { it.nearbyEnabled }.distinctUntilChanged().collect { enabled ->
                if (enabled) network.acquire(OWNER) else { network.release(OWNER); stopSelf() }
            }
        }
    }
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == PAUSE) {
            val generation = try { stateGate.captureCommandGeneration() }
            catch (blocked: BackupStateException) { feedback.show(blocked.message.orEmpty()); return START_NOT_STICKY }
            scope.launch {
                try {
                    stateGate.withStableState(expectedGeneration = generation) {
                        profiles.setNearbyEnabled(false)
                        autoBackupScheduler.requestBackup()
                    }
                } catch (cancelled: CancellationException) { throw cancelled }
                catch (blocked: BackupStateException) { feedback.show(blocked.message.orEmpty()) }
                finally { network.release(OWNER); stopSelf() }
            }
            return START_NOT_STICKY
        }
        return START_STICKY
    }
    override fun onDestroy() {
        network.release(OWNER)
        scope.cancel()
        stopForeground(STOP_FOREGROUND_REMOVE)
        super.onDestroy()
    }
    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        private const val CHANNEL = "petu.nearby.sharing"
        private const val NOTIFICATION_ID = 9071
        internal const val OWNER = "nearby-foreground-service"
        private const val PAUSE = "com.mrperfectlyfine.petu.NEARBY_PAUSE"
        /** Call only while an activity is visible, never from a background worker. */
        fun updateFromVisibleActivity(context: Context, enabled: Boolean) {
            val intent = Intent(context, NearbySharingService::class.java)
            if (enabled) {
                // A race with the app leaving foreground may prevent starting. The
                // foreground session and periodic worker still keep the queue safe.
                runCatching { ContextCompat.startForegroundService(context, intent) }
            } else context.stopService(intent)
        }
    }
}
