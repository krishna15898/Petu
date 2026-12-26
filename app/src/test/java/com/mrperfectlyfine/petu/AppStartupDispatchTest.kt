package com.mrperfectlyfine.petu

import android.app.Application
import android.content.Context
import android.os.Looper
import androidx.work.Configuration
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import androidx.work.testing.SynchronousExecutor
import androidx.work.testing.WorkManagerTestInitHelper
import com.mrperfectlyfine.petu.core.backup.AutoBackupScheduler
import com.mrperfectlyfine.petu.core.miniapp.MiniAppRegistry
import com.mrperfectlyfine.petu.core.sharing.domain.NearbySharingRuntime
import com.mrperfectlyfine.petu.core.ui.feedback.ActionFeedback
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.doAnswer
import org.mockito.kotlin.doThrow
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode
import org.robolectric.shadows.ShadowLog
import java.util.ArrayDeque
import java.util.concurrent.TimeUnit
import kotlin.coroutines.CoroutineContext

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], manifest = Config.NONE, application = Application::class)
@LooperMode(LooperMode.Mode.PAUSED)
class AppStartupDispatchTest {
    class PlaceholderWorker(context: Context, params: WorkerParameters) : Worker(context, params) {
        override fun doWork() = Result.success()
    }

    @Test fun startupWaitsForIoDispatchThenCleansRetiredStateBeforeBackupAndRuntime() {
        val context: Application = RuntimeEnvironment.getApplication()
        val executor = SynchronousExecutor()
        try {
            WorkManagerTestInitHelper.initializeTestWorkManager(
                context,
                Configuration.Builder().setExecutor(executor).setTaskExecutor(executor).build(),
            )
            val manager = WorkManager.getInstance(context)
            val retired = OneTimeWorkRequestBuilder<PlaceholderWorker>().setInitialDelay(1, TimeUnit.DAYS).build()
            val retained = OneTimeWorkRequestBuilder<PlaceholderWorker>().setInitialDelay(1, TimeUnit.DAYS).build()
            manager.enqueueUniqueWork("todo.reminder-sync", ExistingWorkPolicy.KEEP, retired).result.get(5, TimeUnit.SECONDS)
            manager.enqueueUniqueWork("nutrition.analysis.keep", ExistingWorkPolicy.KEEP, retained).result.get(5, TimeUnit.SECONDS)
            context.openOrCreateDatabase("todo_database", Context.MODE_PRIVATE, null).close()
            val retiredFile = context.getDatabasePath("todo_database")
            context.getSharedPreferences("fitbit_secure_prefs", Context.MODE_PRIVATE).edit()
                .putString("fitbit_access_token", "synthetic-retired-token").commit()
            context.getSharedPreferences("google_health_credentials", Context.MODE_PRIVATE).edit()
                .putString("health_user_id", "synthetic-retained-user").commit()
            val dispatcher = QueuedDispatcher()
            val order = mutableListOf<String>()
            val backups = mock<AutoBackupScheduler>()
            doAnswer {
                assertTrue(dispatcher.isRunning)
                assertFalse(retiredFile.exists())
                order += "backup"
                null
            }.whenever(backups).requestBackup()
            val runtime = mock<NearbySharingRuntime>()
            doAnswer {
                assertTrue(dispatcher.isRunning)
                assertEquals(listOf("backup"), order)
                assertEquals(WorkInfo.State.CANCELLED, manager.getWorkInfoById(retired.id).get()?.state)
                order += "runtime"
                null
            }.whenever(runtime).initialize()
            val cleanup = mock<com.mrperfectlyfine.petu.feature.nutrition.domain.async.GoogleHealthMealDeletionScheduler>()
            doAnswer { assertTrue(dispatcher.isRunning); null }.whenever(cleanup).resumePending()
            var keyStoreReads = 0
            val keys = javax.inject.Provider {
                assertTrue(dispatcher.isRunning)
                keyStoreReads++
                mock<com.mrperfectlyfine.petu.core.ai.keys.ApiKeyStore>()
            }
            val initializer = MiniAppInitializer(context, MiniAppRegistry(emptySet()), backups, runtime, mock(), cleanup, keys, mock())
            val app = application(initializer, dispatcher, ActionFeedback())

            app.initializeProcessWork()

            assertTrue(retiredFile.exists())
            assertEquals(WorkInfo.State.ENQUEUED, manager.getWorkInfoById(retired.id).get()?.state)
            verify(backups, never()).requestBackup()
            verify(runtime, never()).initialize()
            verify(cleanup, never()).resumePending()
            assertEquals(0, keyStoreReads)

            dispatcher.runAll()

            assertEquals(1, keyStoreReads)
            assertTrue(context.getSharedPreferences("fitbit_secure_prefs", Context.MODE_PRIVATE).all.isEmpty())
            assertEquals("synthetic-retained-user", context.getSharedPreferences("google_health_credentials", Context.MODE_PRIVATE).getString("health_user_id", null))
            assertFalse(retiredFile.exists())
            assertEquals(listOf("backup", "runtime"), order)
            assertEquals(WorkInfo.State.ENQUEUED, manager.getWorkInfoById(retained.id).get()?.state)
            dispatcher.runAll()
            verify(backups, times(1)).requestBackup()
            verify(runtime, times(1)).initialize()
            verify(cleanup, times(1)).resumePending()
        } finally {
            WorkManagerTestInitHelper.closeWorkDatabase()
        }
    }

    @Test fun failedStartupReportsOnceToALaterCollectorAndDoesNotAutomaticallyReattempt() = runBlocking {
        ShadowLog.clear()
        val initializer = mock<MiniAppInitializer>()
        doThrow(IllegalStateException("Synthetic private failure detail")).whenever(initializer).initialize()
        val dispatcher = QueuedDispatcher()
        val feedback = ActionFeedback()
        val app = application(initializer, dispatcher, feedback)

        app.initializeProcessWork()
        verify(initializer, never()).initialize()
        dispatcher.runAll()

        // The Activity feedback collector may attach only after initialization fails.
        assertEquals(
            "Couldn't start Petu's background tasks. Restart Petu to try again.",
            withTimeout(1_000) { feedback.messages.first() },
        )
        shadowOf(Looper.getMainLooper()).idle()
        dispatcher.runAll()
        verify(initializer, times(1)).initialize()
        assertNull(withTimeoutOrNull(50) { feedback.messages.first() })
        val failures = ShadowLog.getLogsForTag("Petu").filter { it.msg.contains("app.startup|initialization_failed") }
        assertEquals(1, failures.size)
        assertFalse(failures.single().msg.contains("Synthetic private failure detail"))
    }

    private fun application(
        initializer: MiniAppInitializer,
        dispatcher: CoroutineDispatcher,
        feedback: ActionFeedback,
    ): App = App().apply {
        // Exercise App's process initializer without starting an unrelated production Hilt graph.
        miniAppInitializer = initializer
        actionFeedback = feedback
        injectStartupDispatcher(dispatcher)
    }

    private class QueuedDispatcher : CoroutineDispatcher() {
        private val tasks = ArrayDeque<Runnable>()
        var isRunning = false
            private set

        override fun dispatch(context: CoroutineContext, block: Runnable) {
            tasks.addLast(block)
        }

        fun runAll() {
            isRunning = true
            try {
                while (tasks.isNotEmpty()) tasks.removeFirst().run()
            } finally {
                isRunning = false
            }
        }
    }
}
