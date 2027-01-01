package com.mrperfectlyfine.petu.ui.settings

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewModelScope
import androidx.work.Data
import androidx.work.WorkerParameters
import com.mrperfectlyfine.petu.core.backup.AutoBackupPreferences
import com.mrperfectlyfine.petu.core.backup.AutoBackupScheduler
import com.mrperfectlyfine.petu.core.backup.AutoBackupWorker
import com.mrperfectlyfine.petu.core.backup.BackupCrypto
import com.mrperfectlyfine.petu.core.backup.BackupPassphraseStore
import com.mrperfectlyfine.petu.core.backup.BackupStateGate
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.doSuspendableAnswer
import org.mockito.kotlin.mock
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], manifest = Config.NONE, application = Application::class)
class BackupFolderSelectionTest {
    private val context = RuntimeEnvironment.getApplication()
    private val models = ViewModelStore()
    private val previous = Uri.parse("content://backup/tree/previous")
    private val replacement = Uri.parse("content://backup/tree/replacement")
    private val folder = MutableStateFlow<String?>(previous.toString())
    private val preferences = mock<AutoBackupPreferences>()
    private val scheduler = mock<AutoBackupScheduler>()
    private val gate = BackupStateGate(context)
    private lateinit var model: BackupRestoreViewModel

    @Before
    fun setUp() {
        Dispatchers.setMain(StandardTestDispatcher())
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        context.contentResolver.takePersistableUriPermission(previous, flags)
        whenever(preferences.folderUri).thenReturn(folder)
        whenever(preferences.isEnabled).thenReturn(flowOf(true))
        whenever(preferences.lastError).thenReturn(flowOf(null))
        val passwords = mock<BackupPassphraseStore>()
        whenever(passwords.hasPassphrase).thenReturn(MutableStateFlow(false))
        model = BackupRestoreViewModel(mock(), BackupCrypto(), passwords, mock(), preferences, scheduler, gate, context)
        models.put("backup", model)
    }

    @After
    fun tearDown() {
        models.clear()
        Dispatchers.resetMain()
    }

    @Test
    fun leavingWhileAnAutomaticBackupHoldsTheLockStillChangesFoldersAndSchedulesBackup() =
        runTest {
            whenever(preferences.setFolderUri(replacement.toString())).doSuspendableAnswer {
                folder.value = replacement.toString()
            }
            val workerEntered = CompletableDeferred<Unit>()
            val finishWorker = CompletableDeferred<Unit>()
            val workerPreferences = mock<AutoBackupPreferences>()
            whenever(workerPreferences.isEnabled).thenReturn(
                flow {
                    workerEntered.complete(Unit)
                    finishWorker.await()
                    emit(false)
                },
            )
            val parameters = mock<WorkerParameters>()
            whenever(parameters.inputData).thenReturn(Data.EMPTY)
            val worker =
                AutoBackupWorker(context, parameters, mock(), BackupCrypto(), mock(), mock(), workerPreferences, gate)
            val activeBackup = async { worker.doWork() }
            workerEntered.await()
            val screenJob = model.viewModelScope.coroutineContext[Job]!!
            try {
                model.onFolderSelected(replacement)
                runCurrent()
                assertEquals(previous.toString(), folder.value)
                models.clear()
            } finally {
                finishWorker.complete(Unit)
            }

            activeBackup.await()
            screenJob.join()
            assertFolderChangeCompleted()
        }

    @Test
    fun leavingAfterTheFolderIsSavedStillSchedulesBackup() =
        runTest {
            val folderSaved = CompletableDeferred<Unit>()
            val finishSaving = CompletableDeferred<Unit>()
            whenever(preferences.setFolderUri(replacement.toString())).doSuspendableAnswer {
                folder.value = replacement.toString()
                folderSaved.complete(Unit)
                finishSaving.await()
            }
            val screenJob = model.viewModelScope.coroutineContext[Job]!!
            model.onFolderSelected(replacement)
            try {
                folderSaved.await()
                models.clear()
            } finally {
                finishSaving.complete(Unit)
            }

            screenJob.join()
            assertFolderChangeCompleted()
        }

    private fun assertFolderChangeCompleted() {
        assertEquals(replacement.toString(), folder.value)
        assertEquals(
            setOf(replacement),
            context.contentResolver.persistedUriPermissions
                .map { it.uri }
                .toSet(),
        )
        verify(scheduler).requestBackup()
    }
}
