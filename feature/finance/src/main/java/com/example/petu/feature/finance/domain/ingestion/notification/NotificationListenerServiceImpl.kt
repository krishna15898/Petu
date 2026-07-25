package com.example.petu.feature.finance.domain.ingestion.notification

import android.app.Notification
import android.provider.Telephony
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.example.petu.feature.finance.domain.ingestion.IngestPipeline
import com.example.petu.feature.finance.domain.ingestion.RawMessage
import com.example.petu.feature.finance.domain.ingestion.TransactionSourceIds
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.time.Instant
import javax.inject.Inject

/**
 * Play-compliant capture path (ADR-005): reads posted notifications from
 * [NotificationSenderAllowlist]'s bank/UPI packages *and* the current default SMS app -
 * the latter captures SMS-borne transaction text via the notification shade, without
 * ever requesting `READ_SMS`. No historical backfill is possible this way; history
 * starts from whenever the user grants notification access.
 */
@AndroidEntryPoint
class NotificationListenerServiceImpl : NotificationListenerService() {

    @Inject lateinit var pipeline: IngestPipeline

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        val packageName = sbn.packageName
        val defaultSmsPackage = Telephony.Sms.getDefaultSmsPackage(applicationContext)
        val isAllowlisted = NotificationSenderAllowlist.packages.contains(packageName) || packageName == defaultSmsPackage
        if (!isAllowlisted) return

        val extras = sbn.notification.extras
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
        val body = if (title.isNotBlank()) "$title: $text" else text
        if (body.isBlank()) return

        val message = RawMessage(
            sourceId = TransactionSourceIds.NOTIFICATION,
            sender = packageName,
            body = body,
            postedAt = Instant.ofEpochMilli(sbn.postTime),
        )
        scope.launch { pipeline.process(message) }
    }
}
