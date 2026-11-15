package com.mrperfectlyfine.petu.core.sharing.domain

import android.app.Application
import android.content.Context
import android.os.Looper
import androidx.work.*
import androidx.work.impl.WorkManagerImpl
import androidx.work.testing.SynchronousExecutor
import androidx.work.testing.WorkManagerTestInitHelper
import java.util.concurrent.TimeUnit
import com.mrperfectlyfine.petu.core.datastore.profile.LocalProfile
import com.mrperfectlyfine.petu.core.datastore.profile.ProfileStore
import com.mrperfectlyfine.petu.core.ui.feedback.ActionFeedback
import javax.inject.Provider
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], manifest = Config.NONE, application = Application::class)
@LooperMode(LooperMode.Mode.PAUSED)
class NearbySharingRuntimeTest {
    @Test fun initializationRetiresLegacyScheduleAndKeepsOneCommonPeriodicJob() {
        val context: Application = RuntimeEnvironment.getApplication()
        val executor = SynchronousExecutor()
        try {
            WorkManagerTestInitHelper.initializeTestWorkManager(context, Configuration.Builder()
                .setExecutor(executor).setTaskExecutor(executor).build())
            val manager = WorkManager.getInstance(context)
            manager.enqueueUniquePeriodicWork("finance.shared-expense-sync", ExistingPeriodicWorkPolicy.KEEP,
                PeriodicWorkRequestBuilder<PlaceholderWorker>(15, TimeUnit.MINUTES)
                    .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()).build())
            val legacy = manager.getWorkInfosForUniqueWork("finance.shared-expense-sync").get().single()
            val dispatcher = QueuedDispatcher()
            val network = mock<NearbySharingNetwork>()
            var constructions = 0
            val runtime = NearbySharingRuntime(context, mock(), Provider { constructions++; network }, dispatcher, mock())
            runtime.initialize()
            val first = manager.getWorkInfosForUniqueWork("sharing.nearby-sync").get().single()
            runtime.initialize()
            val legacyState = manager.getWorkInfoById(legacy.id).get()?.state
            assertTrue(legacyState == null || legacyState == WorkInfo.State.CANCELLED)
            val active = manager.getWorkInfosForUniqueWork("sharing.nearby-sync").get().filterNot { it.state.isFinished }
            assertEquals(listOf(first.id), active.map { it.id })
            val spec = (manager as WorkManagerImpl).workDatabase.workSpecDao().getWorkSpec(first.id.toString())!!
            assertEquals(NearbySyncWorker::class.java.name, spec.workerClassName)
            assertEquals(NetworkType.CONNECTED, spec.constraints.requiredNetworkType)
            assertEquals(0, constructions)
            completeInitialization(dispatcher)
            assertEquals(1, constructions)
        } finally {
            WorkManagerTestInitHelper.closeWorkDatabase()
        }
    }

    @Test fun delayedInitializationUsesIoAndDoesNotStartAfterForegroundWasWithdrawn() = withWorkManager { context ->
        val dispatcher = QueuedDispatcher()
        val network = mock<NearbySharingNetwork>()
        var constructions = 0
        val runtime = NearbySharingRuntime(context, mock(), Provider {
            assertTrue("The network graph must be constructed by the supplied IO dispatcher", dispatcher.isRunning)
            constructions++
            network
        }, dispatcher, mock())

        runtime.onAppForegroundChanged(true)
        runtime.initialize()
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(0, constructions)
        runtime.onAppForegroundChanged(false)
        completeInitialization(dispatcher)

        assertEquals(1, constructions)
        verify(network, never()).start()
        verify(network).stop()
    }

    @Test fun foregroundChangesReuseOneNetworkAndCancelVisibleActivityObservation() = withWorkManager { context ->
        val dispatcher = QueuedDispatcher()
        val network = mock<NearbySharingNetwork>()
        val profiles = mock<ProfileStore>()
        val profile = MutableStateFlow(LocalProfile(nearbyEnabled = false))
        whenever(profiles.profile).thenReturn(profile)
        var constructions = 0
        val runtime = NearbySharingRuntime(context, profiles, Provider { constructions++; network }, dispatcher, mock())

        runtime.initialize()
        completeInitialization(dispatcher)
        runtime.onAppForegroundChanged(true)
        shadowOf(Looper.getMainLooper()).idle()
        runtime.onAppForegroundChanged(true)
        runtime.initialize()
        completeInitialization(dispatcher)
        verify(network).start()

        runtime.onAppForegroundChanged(false)
        shadowOf(Looper.getMainLooper()).idle()
        profile.value = LocalProfile(nearbyEnabled = true)
        shadowOf(Looper.getMainLooper()).idle()

        assertEquals(1, constructions)
        verify(network, times(2)).stop()
        assertNull("A background Activity cannot start the nearby foreground service", shadowOf(context).nextStartedService)
    }

    @Test fun failedInitializationReportsOnceWithoutAutomaticProviderRetry() = withWorkManager { context ->
        val dispatcher = QueuedDispatcher()
        val feedback = mock<ActionFeedback>()
        var constructions = 0
        val runtime = NearbySharingRuntime(context, mock(), Provider<NearbySharingNetwork> {
            constructions++
            throw IllegalStateException("Database could not initialize")
        }, dispatcher, feedback)

        runtime.initialize()
        completeInitialization(dispatcher)
        runtime.onAppForegroundChanged(true)
        runtime.onAppForegroundChanged(false)
        runtime.initialize()
        completeInitialization(dispatcher)

        assertEquals(1, constructions)
        verify(feedback).show("Couldn't initialize nearby sharing. Restart Petu to try again.")
    }

    private fun withWorkManager(block: (Application) -> Unit) {
        val context: Application = RuntimeEnvironment.getApplication()
        val executor = SynchronousExecutor()
        WorkManagerTestInitHelper.initializeTestWorkManager(context, Configuration.Builder()
            .setExecutor(executor).setTaskExecutor(executor).build())
        try { block(context) } finally { WorkManagerTestInitHelper.closeWorkDatabase() }
    }

    private fun completeInitialization(dispatcher: QueuedDispatcher) {
        shadowOf(Looper.getMainLooper()).idle()
        dispatcher.runAll()
        shadowOf(Looper.getMainLooper()).idle()
    }

    /** No clocks or sleeps: the test chooses when the IO construction completes. */
    private class QueuedDispatcher : CoroutineDispatcher() {
        private val tasks = ArrayDeque<Runnable>()
        var isRunning = false
            private set
        override fun dispatch(context: CoroutineContext, block: Runnable) { tasks.addLast(block) }
        fun runAll() {
            while (tasks.isNotEmpty()) {
                isRunning = true
                try { tasks.removeFirst().run() } finally { isRunning = false }
            }
        }
    }

    class PlaceholderWorker(context: Context, params: WorkerParameters) : Worker(context, params) {
        override fun doWork(): Result = Result.success()
    }
}
