package com.example.petu.core.sharing.domain

import android.app.Application
import android.content.Context
import androidx.work.*
import androidx.work.impl.WorkManagerImpl
import androidx.work.testing.SynchronousExecutor
import androidx.work.testing.WorkManagerTestInitHelper
import java.util.concurrent.TimeUnit
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.mock
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], manifest = Config.NONE, application = Application::class)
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
            val runtime = NearbySharingRuntime(context, mock(), mock())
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
        } finally {
            WorkManagerTestInitHelper.closeWorkDatabase()
        }
    }

    class PlaceholderWorker(context: Context, params: WorkerParameters) : Worker(context, params) {
        override fun doWork(): Result = Result.success()
    }
}
