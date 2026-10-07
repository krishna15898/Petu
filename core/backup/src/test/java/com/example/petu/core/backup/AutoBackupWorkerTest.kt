package com.example.petu.core.backup

import androidx.work.WorkerParameters
import androidx.work.ListenableWorker.Result
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.*
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], manifest = Config.NONE)
class AutoBackupWorkerTest {
    @Test fun missingPasswordPersistsActionableFailureWithoutRetrying() = runBlocking {
        val preferences = mock<AutoBackupPreferences>()
        whenever(preferences.isEnabled).thenReturn(flowOf(true))
        whenever(preferences.folderUri).thenReturn(flowOf("content://backup/folder"))
        val engine = mock<BackupEngine>()
        val worker = AutoBackupWorker(RuntimeEnvironment.getApplication(), mock<WorkerParameters>(), engine, mock(), mock(), mock(), preferences)
        val result = worker.doWork()
        assertTrue(result is Result.Failure)
        verify(preferences).setLastError("Set a backup password in Backup & Restore.")
        verifyNoInteractions(engine)
        Unit
    }
    @Test fun disabledBackupDoesNotErasePreviousFailure() = runBlocking {
        val preferences = mock<AutoBackupPreferences>()
        whenever(preferences.isEnabled).thenReturn(flowOf(false))
        val worker = AutoBackupWorker(RuntimeEnvironment.getApplication(), mock<WorkerParameters>(), mock(), mock(), mock(), mock(), preferences)
        assertEquals(Result.success(), worker.doWork())
        verify(preferences, never()).setLastError(anyOrNull())
        Unit
    }
    @Test fun cancellationDoesNotBecomeARecordedFailure() = runBlocking {
        val preferences = mock<AutoBackupPreferences>()
        whenever(preferences.isEnabled).thenReturn(flowOf(true))
        whenever(preferences.folderUri).thenReturn(flowOf("content://backup/folder"))
        val passphrase = mock<BackupPassphraseStore>()
        whenever(passphrase.getPassphrase()).thenThrow(CancellationException())
        val worker = AutoBackupWorker(RuntimeEnvironment.getApplication(), mock<WorkerParameters>(), mock(), mock(), passphrase, mock(), preferences)
        try { worker.doWork(); fail("Cancellation was swallowed") } catch (_: CancellationException) { }
        verify(preferences, never()).setLastError(anyOrNull())
        Unit
    }
}
