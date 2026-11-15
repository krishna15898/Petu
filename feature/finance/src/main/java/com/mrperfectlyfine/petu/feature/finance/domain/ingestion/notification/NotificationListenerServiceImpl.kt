package com.mrperfectlyfine.petu.feature.finance.domain.ingestion.notification

import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.mrperfectlyfine.petu.core.common.PetuDiagnostics
import com.mrperfectlyfine.petu.feature.finance.domain.ingestion.IngestPipeline
import com.mrperfectlyfine.petu.feature.finance.domain.ingestion.RawMessage
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.first
import com.mrperfectlyfine.petu.feature.finance.domain.ingestion.FinanceConsentState
import kotlinx.coroutines.CancellationException
import com.mrperfectlyfine.petu.core.backup.BackupStateGate
import com.mrperfectlyfine.petu.core.backup.BackupStateException
import java.time.Instant
import com.mrperfectlyfine.petu.feature.finance.domain.ingestion.NotificationRetention
import javax.inject.Inject
import javax.inject.Provider

/**
 * Play-compliant capture path (ADR-005): reads posted notifications from
 * every other app. App tracking preferences gate automatic spend creation, not
 * local capture. Never requests READ_SMS or backfills notification history; history
 * starts from whenever the user grants notification access.
 */
@AndroidEntryPoint
class NotificationListenerServiceImpl : NotificationListenerService() {

    @Inject lateinit var pipeline: Provider<IngestPipeline>
    @Inject lateinit var backupGate: BackupStateGate
    @Inject lateinit var consentState: Provider<FinanceConsentState>
    @Inject lateinit var apps: NotificationAppCatalog
    @Inject lateinit var retention: Provider<NotificationRetention>

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        PetuDiagnostics.event("finance.listener", "create_started")
        super.onCreate()
        PetuDiagnostics.event("finance.listener", "create_completed")
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        val generation = captureGeneration() ?: return
        scope.launch {
            try {
                if (!consentState.get().consentGiven.first()) return@launch
                retention.get().prune()
                // This is a system IPC. A reconnect must not block the service's
                // main-thread callback while Android builds the active snapshot.
                val active = activeNotifications.orEmpty()
                PetuDiagnostics.status("finance.listener", "active_snapshot_size", active.size)
                active.forEach { notification -> scope.launch { capture(notification, generation) } }
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (error: SecurityException) { PetuDiagnostics.failure("finance.ingest", "notification_access_changed", error) }
            catch (error: Exception) { PetuDiagnostics.failure("finance.ingest", "active_snapshot_failed", error) }
        }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        val packageName = sbn.packageName
        // Petu's own progress/backup notifications must never feed capture back into itself.
        if (packageName == applicationContext.packageName) return
        if (Instant.ofEpochMilli(sbn.postTime).isBefore(NotificationRetention.cutoff())) return
        val generation = captureGeneration() ?: return
        scope.launch { capture(sbn, generation) }
    }

    private fun captureGeneration(): Long? = try { backupGate.captureCommandGeneration() }
        catch (error: BackupStateException) {
            PetuDiagnostics.failure("finance.ingest", "notification_state_changed", error)
            null
        }

    private suspend fun capture(sbn: StatusBarNotification, generation: Long) {
        val packageName = sbn.packageName
        if (packageName == applicationContext.packageName) return
        if (Instant.ofEpochMilli(sbn.postTime).isBefore(NotificationRetention.cutoff())) return
        try {
            // Recheck for every posted item, including snapshot work queued before restore.
            if (!consentState.get().consentGiven.first()) return
            // Extras may be large or malformed. Parse them inside the IO/error
            // boundary as well, with the callback's original restore fence.
            val extracted = extractNotificationBodies(sbn.notification)
            val bodies = extracted.ifEmpty { listOf("Notification text is unavailable.") }
            val sourceLabel = apps.label(packageName)
            val automatic = NotificationAppTracking.enabled(packageName, sourceLabel,
                apps.defaultSmsPackage(), consentState.get().trackedApps.first())
            backupGate.withCommandGeneration(generation) {
                backupGate.withStableState {
                    if (!consentState.get().consentGiven.first()) return@withStableState
                    val patterns = consentState.get().trackingPatterns.first()
                    bodies.forEach { body ->
                        val message = RawMessage(
                            sourceId = "notification", sender = packageName, sourceLabel = sourceLabel,
                            body = body, postedAt = Instant.ofEpochMilli(sbn.postTime),
                            notificationKey = sbn.key.takeIf { extracted.isEmpty() },
                        )
                        pipeline.get().process(message, automaticTracking = automatic,
                            forceTracking = patterns.any { NotificationTrackingPatterns.matches(it, message) })
                    }
                }
            }
        } catch (cancelled: CancellationException) { throw cancelled }
        catch (changed: BackupStateException) {
            PetuDiagnostics.failure("finance.ingest", "notification_state_changed", changed)
        } catch (error: Exception) {
            PetuDiagnostics.failure("finance.ingest", "notification_failed", error)
        }
    }
}
