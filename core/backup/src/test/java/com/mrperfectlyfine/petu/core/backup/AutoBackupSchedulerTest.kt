package com.mrperfectlyfine.petu.core.backup

import android.app.Application
import androidx.work.Configuration
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.impl.WorkManagerImpl
import androidx.work.testing.SynchronousExecutor
import androidx.work.testing.WorkManagerTestInitHelper
import java.util.concurrent.TimeUnit
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], manifest = Config.NONE, application = Application::class)
class AutoBackupSchedulerTest {
    @Test fun ordinaryChangesDebounceWithoutCancellingOrDowngradingQueuedRetry() {
        val context: Application = RuntimeEnvironment.getApplication()
        val executor = SynchronousExecutor()
        try {
            WorkManagerTestInitHelper.initializeTestWorkManager(context, Configuration.Builder()
                .setExecutor(executor).setTaskExecutor(executor).build())
            val manager = WorkManager.getInstance(context)
            val scheduler = AutoBackupScheduler(context)
            scheduler.retryBackup(expectedGeneration = 7L)
            val retry = manager.getWorkInfosForUniqueWork("auto_backup_retry").get(5, TimeUnit.SECONDS).single()
            scheduler.requestBackup()
            val firstOrdinary = manager.getWorkInfosForUniqueWork("auto_backup").get(5, TimeUnit.SECONDS).single()
            scheduler.requestBackup()
            scheduler.retryBackup()

            val replacedState = manager.getWorkInfoById(firstOrdinary.id).get(5, TimeUnit.SECONDS)?.state
            assertTrue("Replaced ordinary work must be removed or cancelled",
                replacedState == null || replacedState == WorkInfo.State.CANCELLED)
            assertEquals(WorkInfo.State.ENQUEUED, manager.getWorkInfoById(retry.id).get(5, TimeUnit.SECONDS)?.state)
            val activeRetry = manager.getWorkInfosForUniqueWork("auto_backup_retry").get(5, TimeUnit.SECONDS)
                .filter { !it.state.isFinished }
            assertEquals("Repeated Retry should retain its existing attempt", listOf(retry.id), activeRetry.map { it.id })
            val activeOrdinary = manager.getWorkInfosForUniqueWork("auto_backup").get(5, TimeUnit.SECONDS)
                .filter { !it.state.isFinished }.single()
            assertNotEquals(firstOrdinary.id, activeOrdinary.id)
            val workSpecDao = (manager as WorkManagerImpl).workDatabase.workSpecDao()
            assertTrue(workSpecDao.getWorkSpec(retry.id.toString())!!.input
                .getBoolean(AutoBackupWorker.KEY_EXPLICIT_RETRY, false))
            assertEquals(7L, workSpecDao.getWorkSpec(retry.id.toString())!!.input
                .getLong(AutoBackupWorker.KEY_EXPECTED_GENERATION, -1))
            assertFalse(workSpecDao.getWorkSpec(activeOrdinary.id.toString())!!.input
                .getBoolean(AutoBackupWorker.KEY_EXPLICIT_RETRY, false))
        } finally {
            WorkManagerTestInitHelper.closeWorkDatabase()
        }
    }
}
