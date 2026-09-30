package com.example.petu.feature.finance.domain.ingestion.notification

import android.app.Notification
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.Telephony
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.example.petu.core.common.PetuDiagnostics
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

        val bodies = extractBodies(sbn.notification.extras)
        if (bodies.isEmpty()) return

        val sourceLabel = resolveSourceLabel(packageName, defaultSmsPackage)
        bodies.forEach { body ->
            val message = RawMessage(
                sourceId = "notification",
                sender = packageName,
                sourceLabel = sourceLabel,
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
                    PetuDiagnostics.failure("finance.ingest", "notification_failed", ex)
                }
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
    private fun extractBodies(extras: Bundle): List<String> {
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty().trim()
        val textLines = extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)
            ?.map { it.toString().trim() }
            ?.filter { it.isNotBlank() }
            .orEmpty()
        fun messagingTexts(key: String): List<String> =
            extras.getParcelableArray(key)
                ?.let { bundles -> Notification.MessagingStyle.Message.getMessagesFromBundleArray(bundles) }
                .orEmpty()
                .mapNotNull { it.text?.toString()?.trim()?.takeIf(String::isNotBlank) }

        val messagingStyleTexts = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            messagingTexts(Notification.EXTRA_MESSAGES)
        } else {
            emptyList()
        }
        val historicMessagingStyleTexts = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            messagingTexts(Notification.EXTRA_HISTORIC_MESSAGES)
        } else {
            emptyList()
        }

        // Grouped SMS/notification summaries can contain several distinct messages.
        // Persist each message independently so one newly-arrived transaction cannot
        // be hidden inside a single concatenated summary record. Some messaging apps
        // also include recent historic lines; hash de-duplication makes harvesting
        // those safe and can recover a message that never arrived as its own card.
        val groupedMessages = (messagingStyleTexts + historicMessagingStyleTexts + textLines).distinct()
        if (groupedMessages.isNotEmpty()) {
            return groupedMessages
        }

        val content = (
            extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()
                ?: extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()
            ).orEmpty().trim()
        val body = if (title.isNotBlank() && content.isNotBlank()) "$title: $content" else content.ifBlank { title }
        return listOfNotNull(body.takeIf { it.isNotBlank() })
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

}
