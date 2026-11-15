package com.mrperfectlyfine.petu.feature.finance.domain.ingestion.notification

import android.app.Notification
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationCompat
import com.mrperfectlyfine.petu.core.backup.BackupStateGate
import com.mrperfectlyfine.petu.feature.finance.domain.ingestion.FinanceConsentState
import com.mrperfectlyfine.petu.feature.finance.domain.ingestion.IngestOutcome
import com.mrperfectlyfine.petu.feature.finance.domain.ingestion.IngestPipeline
import com.mrperfectlyfine.petu.feature.finance.domain.ingestion.RawMessage
import com.mrperfectlyfine.petu.feature.finance.domain.ingestion.MessageHasher
import javax.inject.Provider
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.*
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], manifest = Config.NONE)
class NotificationListenerCaptureTest {
    @Test fun bodylessPostsKeepAndroidIdentityAndReconnectKeepsTheSameHashes() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val pkg = "dev.synthetic.bodyless"
        val notification = NotificationCompat.Builder(context, "fixture")
            .setSmallIcon(android.R.drawable.ic_dialog_info).build()
        fun event(id: Int, time: Long) = StatusBarNotification(pkg, pkg, id, null, 10001, 0, 0,
            notification, android.os.Process.myUserHandle(), time)
        val now = System.currentTimeMillis()
        val events = arrayOf(event(1, now), event(2, now), event(1, now + 1))
        val received = Channel<RawMessage>(Channel.UNLIMITED)
        val pipeline = mock<IngestPipeline>()
        doSuspendableAnswer { invocation ->
            received.send(invocation.getArgument(0))
            IngestOutcome.NotRelevant
        }.whenever(pipeline).process(any(), any(), any())
        val settings = mock<FinanceConsentState>()
        whenever(settings.consentGiven).thenReturn(flowOf(true))
        whenever(settings.trackingPatterns).thenReturn(flowOf(emptyList()))
        whenever(settings.trackedApps).thenReturn(flowOf(emptyList()))
        val listener = spy(Robolectric.buildService(NotificationListenerServiceImpl::class.java).get())
        listener.pipeline = Provider { pipeline }
        listener.backupGate = BackupStateGate(context)
        listener.consentState = Provider { settings }
        listener.apps = NotificationAppCatalog(context)
        listener.retention = Provider { mock() }
        doReturn(events).whenever(listener).activeNotifications
        try {
            events.forEach(listener::onNotificationPosted)
            val posted = withTimeout(5_000) { List(3) { received.receive() } }
            assertTrue(posted.all { it.body == "Notification text is unavailable." && it.notificationKey != null })
            val hashes = posted.map(MessageHasher::hash).toSet()
            assertEquals(3, hashes.size)
            listener.onListenerConnected()
            val reconnected = withTimeout(5_000) { List(3) { received.receive() } }
            assertEquals(hashes, reconnected.map(MessageHasher::hash).toSet())
        } finally { listener.onDestroy() }
    }

    @Test fun savedFutureFormatOverridesDisabledAppButNeverCaptureConsent() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val event = posted("dev.synthetic.pattern")
        val raw = RawMessage(sourceId = "notification", sender = event.packageName,
            body = "Payment: Paid INR 420 to Cafe", postedAt = java.time.Instant.ofEpochMilli(event.postTime))
        val pattern = NotificationTrackingPattern("synthetic", raw.sourceId, raw.sender, "Pattern app",
            com.mrperfectlyfine.petu.feature.finance.domain.rules.AnalysisRules.formatFor(raw,
                com.mrperfectlyfine.petu.feature.finance.domain.parsing.TemplateParser.parse(raw), generalizeMerchant = true), 1L)
        val received = Channel<Pair<Boolean, Boolean>>(Channel.UNLIMITED)
        val pipeline = mock<IngestPipeline>()
        doSuspendableAnswer { invocation ->
            received.send(invocation.getArgument<Boolean>(1) to invocation.getArgument<Boolean>(2))
            IngestOutcome.NotRelevant
        }.whenever(pipeline).process(any(), any(), any())
        val allowed = kotlinx.coroutines.flow.MutableStateFlow(true)
        val settings = mock<FinanceConsentState>()
        whenever(settings.consentGiven).thenReturn(allowed)
        whenever(settings.trackingPatterns).thenReturn(flowOf(listOf(pattern)))
        whenever(settings.trackedApps).thenReturn(flowOf(listOf(TrackedNotificationApp(raw.sender, "Pattern app", false))))
        val listener = spy(Robolectric.buildService(NotificationListenerServiceImpl::class.java).get())
        listener.pipeline = Provider { pipeline }; listener.backupGate = BackupStateGate(context)
        listener.consentState = Provider { settings }; listener.apps = NotificationAppCatalog(context)
        listener.retention = Provider { mock() }
        try {
            listener.onNotificationPosted(event)
            assertEquals(false to true, withTimeout(5_000) { received.receive() })
            allowed.value = false
            listener.onNotificationPosted(event)
            // Capture's consent check occurs before fetching formats or invoking the pipeline.
            verify(settings, timeout(5_000).atLeast(3)).consentGiven
            verify(pipeline, times(1)).process(any(), any(), any())
            Unit
        } finally { listener.onDestroy() }
    }

    private fun posted(pkg: String, checkedText: CharSequence? = null): StatusBarNotification {
        val notification = NotificationCompat.Builder(RuntimeEnvironment.getApplication(), "fixture")
            .setSmallIcon(android.R.drawable.ic_dialog_info).setContentTitle("Payment")
            .setContentText("Paid INR 420 to Cafe").build()
        checkedText?.let { notification.extras.putCharSequence(Notification.EXTRA_TEXT, it) }
        return StatusBarNotification(pkg, pkg, 1, null, 10001, 0, 0, notification, android.os.Process.myUserHandle(), System.currentTimeMillis())
    }

    @Test fun reconnectReadsOffTheCallbackThreadAndOneCancelledMessageDoesNotDropTheRest() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val pkg = "dev.synthetic.reconnected"
        shadowOf(context.packageManager).installPackage(PackageInfo().apply {
            packageName = pkg
            applicationInfo = ApplicationInfo().apply { packageName = pkg; nonLocalizedLabel = "Reconnect Chat" }
        })
        val received = Channel<RawMessage>(1)
        val pipeline = mock<IngestPipeline>()
        doSuspendableAnswer { invocation ->
            val message = invocation.getArgument<RawMessage>(0)
            if (message.sender == "dev.synthetic.cancelled") throw kotlinx.coroutines.CancellationException("Cancelled one request")
            received.send(message)
            IngestOutcome.NotRelevant
        }.whenever(pipeline).process(any(), any(), any())
        val settings = mock<FinanceConsentState>()
        whenever(settings.consentGiven).thenReturn(flowOf(true))
        whenever(settings.trackingPatterns).thenReturn(flowOf(emptyList()))
        whenever(settings.trackedApps).thenReturn(flowOf(emptyList()))
        val listener = spy(Robolectric.buildService(NotificationListenerServiceImpl::class.java).get())
        listener.pipeline = Provider { pipeline }
        listener.backupGate = BackupStateGate(context)
        listener.consentState = Provider { settings }
        listener.apps = NotificationAppCatalog(context)
        listener.retention = Provider { mock() }
        val callbackThread = Thread.currentThread()
        doAnswer {
            assertNotSame("System notification IPC must not run on the callback thread", callbackThread, Thread.currentThread())
            arrayOf(posted("dev.synthetic.cancelled"), posted(pkg))
        }.whenever(listener).activeNotifications
        try {
            listener.onListenerConnected()
            val message = withTimeout(5_000) { received.receive() }
            assertEquals(pkg, message.sender)
            assertEquals("Reconnect Chat", message.sourceLabel)
            assertEquals("Payment: Paid INR 420 to Cafe", message.body)
        } finally { listener.onDestroy() }
    }

    @Test fun ordinaryAppIsCapturedWithHumanNameButIsNotAutomaticallyTracked() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val pkg = "dev.synthetic.chat"
        shadowOf(context.packageManager).installPackage(PackageInfo().apply {
            packageName = pkg
            applicationInfo = ApplicationInfo().apply { packageName = pkg; nonLocalizedLabel = "Synthetic Chat" }
        })
        val received = Channel<Pair<RawMessage, Boolean>>(1)
        val pipeline = mock<IngestPipeline>()
        doSuspendableAnswer { invocation ->
            received.send(invocation.getArgument<RawMessage>(0) to invocation.getArgument(1))
            IngestOutcome.NotRelevant
        }.whenever(pipeline).process(any(), any(), any())
        val settings = mock<FinanceConsentState>()
        whenever(settings.consentGiven).thenReturn(flowOf(true))
        whenever(settings.trackingPatterns).thenReturn(flowOf(emptyList()))
        whenever(settings.trackedApps).thenReturn(flowOf(emptyList()))
        val listener = Robolectric.buildService(NotificationListenerServiceImpl::class.java).get()
        listener.pipeline = Provider { pipeline }
        listener.backupGate = BackupStateGate(context)
        listener.consentState = Provider { settings }
        listener.apps = NotificationAppCatalog(context)
        listener.retention = Provider { mock() }
        try {
            val callbackThread = Thread.currentThread()
            val checkedText = object : CharSequence by "Paid INR 420 to Cafe" {
                override fun toString(): String {
                    assertNotSame("Notification extras must not be parsed on the callback thread", callbackThread, Thread.currentThread())
                    return "Paid INR 420 to Cafe"
                }
            }
            listener.onNotificationPosted(posted(pkg, checkedText))
            val (message, automatic) = withTimeout(5_000) { received.receive() }
            assertEquals(pkg, message.sender)
            assertEquals("Synthetic Chat", message.sourceLabel)
            assertEquals("Payment: Paid INR 420 to Cafe", message.body)
            assertFalse(automatic)
            assertNull(message.notificationKey)
        } finally { listener.onDestroy() }
    }

    @Test fun missingExpandedConsentBlocksPostedBodiesAndTheReconnectSnapshot() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val checked = Channel<Unit>(2)
        val settings = mock<FinanceConsentState>()
        whenever(settings.consentGiven).thenReturn(kotlinx.coroutines.flow.flow {
            checked.send(Unit)
            emit(false)
        })
        val pipeline = mock<IngestPipeline>()
        val listener = spy(Robolectric.buildService(NotificationListenerServiceImpl::class.java).get())
        listener.pipeline = Provider { pipeline }
        listener.backupGate = BackupStateGate(context)
        listener.consentState = Provider { settings }
        listener.apps = mock()
        try {
            listener.onListenerConnected()
            listener.onNotificationPosted(posted("dev.synthetic.private"))
            withTimeout(5_000) { repeat(2) { checked.receive() } }
            verify(listener, never()).activeNotifications
            verifyNoInteractions(pipeline, listener.apps)
        } finally { listener.onDestroy() }
    }

    @Test fun expiredActiveNotificationCannotRecreatePrunedHistoryOrStartAnalysis() {
        val context = RuntimeEnvironment.getApplication()
        val notification = NotificationCompat.Builder(context, "fixture")
            .setSmallIcon(android.R.drawable.ic_dialog_info).setContentText("Paid INR 420 to Cafe").build()
        val old = StatusBarNotification("synthetic.bank", "synthetic.bank", 1, null, 10001, 0, 0,
            notification, android.os.Process.myUserHandle(),
            java.time.Instant.now().minusSeconds(31 * 86_400L).toEpochMilli())
        val listener = Robolectric.buildService(NotificationListenerServiceImpl::class.java).get()
        val pipeline = mock<IngestPipeline>()
        listener.pipeline = Provider { pipeline }
        try {
            listener.onNotificationPosted(old)
            verifyNoInteractions(pipeline)
        } finally { listener.onDestroy() }
    }

    @Test fun ownNotificationsNeverFeedCaptureAndBackupBackIntoThemselves() {
        val context = RuntimeEnvironment.getApplication()
        val pipeline = mock<IngestPipeline>()
        val listener = Robolectric.buildService(NotificationListenerServiceImpl::class.java).get()
        listener.pipeline = Provider { pipeline }
        try {
            listener.onNotificationPosted(posted(context.packageName))
            verifyNoInteractions(pipeline)
        } finally { listener.onDestroy() }
    }
}
