package com.mrperfectlyfine.petu.feature.period.domain.sharing

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.mrperfectlyfine.petu.core.miniapp.PetuDeepLinks
import com.mrperfectlyfine.petu.core.sharing.data.model.NearbyProfile
import com.mrperfectlyfine.petu.core.sharing.domain.NearbyDomainAdapter
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

internal const val PERIOD_INVITATION_PATH = "/invitation"

@Singleton
class PeriodNearbyAdapter @Inject constructor(
    private val partners: PeriodPartnerRepository,
    @param:ApplicationContext private val context: Context,
) : NearbyDomainAdapter {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    init {
        scope.launch {
            val manager = context.getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(NotificationChannel(CHANNEL, "Period invitations", NotificationManager.IMPORTANCE_DEFAULT))
            partners.incomingInvitation.collect { invitation ->
                if (invitation == null) manager.cancel(INVITATION_NOTIFICATION)
                else showInvitation(manager)
            }
        }
    }

    private fun showInvitation(manager: NotificationManager) {
        if (!manager.areNotificationsEnabled() ||
            (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
        ) return
        val open = PetuDeepLinks.notificationPendingIntent(
            context, Uri.parse("petu://period$PERIOD_INVITATION_PATH"), INVITATION_NOTIFICATION,
        )
        val notice = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(com.mrperfectlyfine.petu.core.common.R.drawable.ic_petu_notification)
            .setContentTitle("Period sharing invitation")
            .setContentText("Open Petu to accept or decline the invitation.")
            .setContentIntent(open)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setOnlyAlertOnce(true)
            .setAutoCancel(true)
            .build()
        try {
            manager.notify(INVITATION_NOTIFICATION, notice)
        } catch (_: SecurityException) {
            // Permission can be revoked after the check. The invitation stays in Petu.
        }
    }

    private companion object {
        const val CHANNEL = "period.partner.invitations"
        const val INVITATION_NOTIFICATION = 9072
    }

    override val type = "period"
    override val changes = partners.outbox.map { Unit }
    override suspend fun dueFor(peerId: String) = partners.dueFor(peerId)
    override suspend fun receive(sender: NearbyProfile, transferId: String, payloadJson: String) = partners.receive(sender, transferId, payloadJson)
    override suspend fun markDelivered(transferId: String) = partners.markDelivered(transferId)
    override suspend fun markFailed(transferId: String, waitingForApproval: Boolean) = partners.markFailed(transferId, waitingForApproval)
    override suspend fun blockForeignDelivery(transferId: String) = partners.blockForeignDelivery(transferId)
    override suspend fun peerApproved(peerId: String) = partners.peerApproved(peerId)
    override suspend fun retryFailed() = partners.retryFailed()
}
