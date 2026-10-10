package com.example.petu.feature.finance.domain.ingestion.notification

import android.content.pm.PackageManager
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
import kotlinx.coroutines.CancellationException
import com.example.petu.core.backup.BackupStateGate
import com.example.petu.core.backup.BackupStateException
import java.time.Instant
import javax.inject.Inject
import javax.inject.Provider

/**
 * Play-compliant capture path (ADR-005): reads posted notifications from
 * [NotificationSenderAllowlist]'s bank/UPI packages *and* the current default SMS app -
 * the latter captures transaction message text via the notification shade, without
 * ever requesting `READ_SMS`. No historical backfill is possible this way; history
 * starts from whenever the user grants notification access.
 */
@AndroidEntryPoint
class NotificationListenerServiceImpl : NotificationListenerService() {

    @Inject lateinit var pipeline: Provider<IngestPipeline>
    @Inject lateinit var backupGate: BackupStateGate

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

        val bodies = extractNotificationBodies(sbn.notification)
        if (bodies.isEmpty()) return

        val sourceLabel = resolveSourceLabel(packageName, defaultSmsPackage)
        val generation = try { backupGate.captureCommandGeneration() }
        catch (error: BackupStateException) {
            PetuDiagnostics.failure("finance.ingest", "notification_state_changed", error)
            return
        }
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
                    backupGate.withCommandGeneration(generation) { pipeline.get().process(message) }
                } catch (cancelled: CancellationException) { throw cancelled }
                catch (changed: BackupStateException) {
                    PetuDiagnostics.failure("finance.ingest", "notification_state_changed", changed)
                } catch (ex: Exception) {
                    PetuDiagnostics.failure("finance.ingest", "notification_failed", ex)
                }
            }
        }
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
