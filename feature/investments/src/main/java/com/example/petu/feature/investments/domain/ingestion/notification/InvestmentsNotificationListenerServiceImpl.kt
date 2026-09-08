package com.example.petu.feature.investments.domain.ingestion.notification

import android.app.Notification
import android.content.pm.PackageManager
import android.os.Bundle
import android.provider.Telephony
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import com.example.petu.feature.investments.domain.ingestion.InvestmentsIngestPipeline
import com.example.petu.feature.investments.domain.ingestion.RawMessage
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.time.Instant
import javax.inject.Inject

/**
 * Own, fully independent notification-listener service (ADR-010) - reads posted
 * notifications from [InvestmentsNotificationSenderAllowlist]'s broker/AMC packages
 * *and* the current default SMS app, the same two-source shape finance's own
 * listener uses, but running as a second, separately-toggled listener rather than
 * sharing finance's already-running one. A transaction message relevant to both
 * mini-apps (e.g. a balance figure) is received and independently processed by
 * both listeners - an accepted consequence of the independence decision, not a bug.
 */
@AndroidEntryPoint
class InvestmentsNotificationListenerServiceImpl : NotificationListenerService() {

    @Inject lateinit var pipeline: InvestmentsIngestPipeline

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        val packageName = sbn.packageName
        val defaultSmsPackage = Telephony.Sms.getDefaultSmsPackage(applicationContext)
        val isAllowlisted = InvestmentsNotificationSenderAllowlist.packages.contains(packageName) || packageName == defaultSmsPackage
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
            try {
                pipeline.process(message)
            } catch (ex: Exception) {
                Log.e(TAG, "Failed to process notification from $packageName", ex)
            }
        }
    }

    /** Same summary-notification pitfall finance's listener already found - see its own doc comment. */
    private fun extractBody(extras: Bundle): String {
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()
        val textLines = extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)
            ?.joinToString(separator = "\n") { it.toString() }
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()
        val content = (bigText ?: textLines ?: text).orEmpty()
        return if (title.isNotBlank() && content.isNotBlank()) "$title: $content" else content.ifBlank { title }
    }

    private fun resolveSourceLabel(packageName: String, defaultSmsPackage: String?): String {
        if (packageName == defaultSmsPackage) return "SMS"
        return try {
            packageManager.getApplicationLabel(packageManager.getApplicationInfo(packageName, 0)).toString()
        } catch (_: PackageManager.NameNotFoundException) {
            packageName
        }
    }

    private companion object {
        const val TAG = "InvestmentsNotifListener"
    }
}
