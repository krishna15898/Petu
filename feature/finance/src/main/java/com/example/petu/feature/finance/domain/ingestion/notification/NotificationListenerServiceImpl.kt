package com.example.petu.feature.finance.domain.ingestion.notification

import android.app.Notification
import android.content.pm.PackageManager
import android.os.Bundle
import android.provider.Telephony
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import com.example.petu.feature.finance.domain.ingestion.IngestPipeline
import com.example.petu.feature.finance.domain.ingestion.RawMessage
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
 * the latter captures transaction message text via the notification shade, without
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

        val body = extractBody(sbn.notification.extras)
        if (body.isBlank()) return

        val message = RawMessage(
            sourceId = "notification",
            sender = packageName,
            sourceLabel = resolveSourceLabel(packageName, defaultSmsPackage),
            body = body,
            postedAt = Instant.ofEpochMilli(sbn.postTime),
        )
        scope.launch {
            // One bad message (a parser edge case, a transient DB error) must never stop
            // the listener from processing every notification after it - SupervisorJob
            // already isolates this launch from its siblings, but an explicit catch here
            // also gives a log line to diagnose it by, instead of a silently swallowed
            // uncaught-exception that looks from the outside like capture just stopped.
            try {
                pipeline.process(message)
            } catch (ex: Exception) {
                Log.e(TAG, "Failed to process notification from $packageName", ex)
            }
        }
    }

    /**
     * A messaging app groups multiple notifications from the same sender into one
     * summary notification after the first couple (Android's own stacking/InboxStyle
     * behavior) - the summary's [Notification.EXTRA_TEXT] is often generic ("2 new
     * messages") while the actual per-message content moves to
     * [Notification.EXTRA_TEXT_LINES] or [Notification.EXTRA_BIG_TEXT] instead. Reading
     * only EXTRA_TEXT looks, from the outside, like the listener "stops noticing
     * messages" after the first one or two from the same sender.
     */
    private fun extractBody(extras: Bundle): String {
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()
        val textLines = extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)
            ?.joinToString(separator = "\n") { it.toString() }
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()
        val content = (bigText ?: textLines ?: text).orEmpty()
        return if (title.isNotBlank() && content.isNotBlank()) "$title: $content" else content.ifBlank { title }
    }

    /** The default SMS app is always labeled "SMS" (not its launcher name, e.g. "Messages") for a consistent, meaningful label across devices/manufacturers. Every other allowlisted package uses its real app label - "Google Pay", "PhonePe", etc. - so a newly-added package needs no separate name mapping. */
    private fun resolveSourceLabel(packageName: String, defaultSmsPackage: String?): String {
        if (packageName == defaultSmsPackage) return "SMS"
        return try {
            packageManager.getApplicationLabel(packageManager.getApplicationInfo(packageName, 0)).toString()
        } catch (_: PackageManager.NameNotFoundException) {
            packageName
        }
    }

    private companion object {
        const val TAG = "FinanceNotifListener"
    }
}
