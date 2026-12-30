package com.mrperfectlyfine.petu.core.backup

import com.mrperfectlyfine.petu.core.miniapp.BackupContributor
import com.mrperfectlyfine.petu.core.miniapp.BackupWriteContext
import com.mrperfectlyfine.petu.core.miniapp.BackupReadContext
import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import androidx.work.Data
import androidx.work.WorkerParameters
import androidx.work.ListenableWorker.Result
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mockito
import org.mockito.kotlin.*
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], manifest = Config.NONE, application = Application::class)
class AutoBackupWorkerTest {
    private val gate by lazy { BackupStateGate(RuntimeEnvironment.getApplication()) }

    @Test fun switchingFolderReleasesOnlyThePreviousGrantAfterSaving() = runBlocking {
        val resolver = RuntimeEnvironment.getApplication().contentResolver
        val previous = Uri.parse("content://backup/tree/previous")
        val replacement = Uri.parse("content://backup/tree/replacement")
        val unrelated = Uri.parse("content://backup/tree/unrelated")
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        resolver.takePersistableUriPermission(previous, flags)
        resolver.takePersistableUriPermission(unrelated, flags)
        val folder = MutableStateFlow(previous.toString())
        val preferences = preferences()
        whenever(preferences.folderUri).thenReturn(folder)
        whenever(preferences.setFolderUri(replacement.toString())).thenAnswer {
            assertTrue(resolver.persistedUriPermissions.any { it.uri == previous })
            folder.value = replacement.toString()
        }
        preferences.selectBackupFolder(resolver, replacement)
        preferences.selectBackupFolder(resolver, replacement)
        verify(preferences).setFolderUri(replacement.toString())
        assertEquals(setOf(unrelated, replacement), resolver.persistedUriPermissions.map { it.uri }.toSet())
    }

    @Test fun folderSaveFailureRestoresPreviouslyHeldAccess() = runBlocking {
        val resolver = RuntimeEnvironment.getApplication().contentResolver
        val previous = Uri.parse("content://backup/tree/old")
        val replacement = Uri.parse("content://backup/tree/new")
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        resolver.takePersistableUriPermission(previous, flags)
        resolver.takePersistableUriPermission(replacement, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        val preferences = preferences()
        whenever(preferences.folderUri).thenReturn(flowOf(previous.toString()))
        whenever(preferences.setFolderUri(replacement.toString())).thenThrow(IllegalStateException("synthetic"))
        try {
            preferences.selectBackupFolder(resolver, replacement)
            fail("The failed preference write must be reported")
        } catch (failure: IllegalStateException) {
            assertEquals("synthetic", failure.message)
        }
        val grants = resolver.persistedUriPermissions.associateBy { it.uri }
        assertTrue(grants.getValue(previous).isWritePermission)
        assertTrue(grants.getValue(replacement).isReadPermission)
        assertFalse(grants.getValue(replacement).isWritePermission)
    }

    private fun parameters(explicitRetry: Boolean = false, expectedGeneration: Long? = null): WorkerParameters = mock<WorkerParameters>().also {
        val input = Data.Builder().putBoolean(AutoBackupWorker.KEY_EXPLICIT_RETRY, explicitRetry)
        expectedGeneration?.let { value -> input.putLong(AutoBackupWorker.KEY_EXPECTED_GENERATION, value) }
        whenever(it.inputData).thenReturn(input.build())
    }

    private fun preferences(error: String? = null): AutoBackupPreferences = mock<AutoBackupPreferences>().also {
        whenever(it.isEnabled).thenReturn(flowOf(true))
        whenever(it.lastError).thenReturn(flowOf(error))
    }

    @Test fun missingPasswordPersistsActionableFailureWithoutRetrying() = runBlocking {
        val preferences = preferences()
        whenever(preferences.folderUri).thenReturn(flowOf("content://backup/folder"))
        val engine = mock<BackupEngine>()
        val worker = AutoBackupWorker(RuntimeEnvironment.getApplication(), parameters(), engine, mock(), mock(), mock(), preferences, gate)
        assertTrue(worker.doWork() is Result.Failure)
        verify(preferences).setLastError("Set a backup password in Backup & Restore.")
        verifyNoInteractions(engine)
    }

    @Test fun persistedFailurePausesDataChangesAndRecreatedWorkersBeforeDelivery() = runBlocking {
        val preferences = preferences("Choose a backup folder in Backup & Restore.")
        val engine = mock<BackupEngine>()
        val passphrase = mock<BackupPassphraseStore>()
        repeat(2) {
            val worker = AutoBackupWorker(RuntimeEnvironment.getApplication(), parameters(), engine, mock(), passphrase, mock(), preferences, gate)
            assertEquals(Result.success(), worker.doWork())
        }
        verify(preferences, never()).folderUri
        verify(preferences, never()).setLastError(anyOrNull())
        verifyNoInteractions(engine, passphrase)
    }

    @Test fun explicitRetryBypassesPauseOnceAndRetainsFailedDeliveryError() = runBlocking {
        val preferences = preferences("Previous folder failure")
        whenever(preferences.folderUri).thenReturn(flowOf("content://backup/folder"))
        val engine = mock<BackupEngine>()
        val worker = AutoBackupWorker(RuntimeEnvironment.getApplication(), parameters(explicitRetry = true), engine, mock(), mock(), mock(), preferences, gate)
        assertTrue(worker.doWork() is Result.Failure)
        verify(preferences).setLastError("Set a backup password in Backup & Restore.")
        verify(preferences, never()).setLastError(null)
        verifyNoInteractions(engine)
    }

    @Test fun successfulRetryClearsPauseAndMakesLaterDataChangesEligible() = runBlocking {
        val context: Application = RuntimeEnvironment.getApplication()
        val error = MutableStateFlow<String?>("Previous delivery failure")
        val preferences = preferences()
        whenever(preferences.lastError).thenReturn(error)
        whenever(preferences.folderUri).thenReturn(flowOf("content://backup/tree/folder"))
        whenever(preferences.setLastError(anyOrNull())).thenAnswer {
            error.value = it.getArgument(0)
            Unit
        }
        val passphrase = mock<BackupPassphraseStore>()
        whenever(passphrase.getPassphrase()).thenReturn("synthetic8")
        val payload = kotlinx.serialization.json.JsonPrimitive("Synthetic recent notification ".repeat(180_000))
        var restored: kotlinx.serialization.json.JsonElement? = null
        val contributor = object : BackupContributor {
            override val domain = "fixture"
            override val version = 1
            override suspend fun export(ctx: BackupWriteContext) = payload
            override suspend fun import(value: kotlinx.serialization.json.JsonElement, payloadVersion: Int, ctx: BackupReadContext) {
                restored = value
            }
        }
        val registry = mock<BackupContributorRegistry>()
        whenever(registry.all).thenReturn(listOf(contributor))
        val directory = mock<DocumentFile>()
        val file = mock<DocumentFile>()
        val previous = mock<DocumentFile>()
        whenever(directory.findFile("petu_auto_backup.petu")).thenReturn(previous)
        val fileUri = Uri.parse("content://backup/document/export")
        whenever(directory.canWrite()).thenReturn(true)
        whenever(directory.createFile(any(), any())).thenReturn(file)
        whenever(file.uri).thenReturn(fileUri)
        val bytes = ByteArrayOutputStream()
        shadowOf(context.contentResolver).registerOutputStream(fileUri, bytes)
        whenever(previous.delete()).thenAnswer {
            assertTrue("Keep the old backup until the encrypted replacement is complete", bytes.size() > 0)
            true
        }

        Mockito.mockStatic(DocumentFile::class.java).use { documents ->
            documents.`when`<DocumentFile> {
                DocumentFile.fromTreeUri(context, Uri.parse("content://backup/tree/folder"))
            }.thenReturn(directory)
            val engine = BackupEngine(context, gate)
            val crypto = BackupCrypto()
            val retry = AutoBackupWorker(context, parameters(explicitRetry = true), engine, crypto, passphrase, registry, preferences, gate)
            assertEquals(Result.success(), retry.doWork())
            assertNull(error.value)
            assertTrue("A successful retry must write the archive", bytes.size() > 0)
            // The replacement must be complete, decryptable and restorable even
            // when recent records exceed the previous 4 MiB metadata ceiling.
            val imported = crypto.decryptingOrPlain(bytes.toByteArray().inputStream(), "synthetic8").use {
                engine.import(it, listOf(contributor))
            }
            assertTrue(imported is com.mrperfectlyfine.petu.core.common.AppResult.Success)
            assertEquals(payload, restored)

            val later = AutoBackupWorker(context, parameters(), engine, crypto, passphrase, registry, preferences, gate)
            assertEquals(Result.success(), later.doWork())
            verify(directory, times(2)).createFile(eq("application/octet-stream"), argThat { startsWith("petu_auto_backup_") && endsWith(".petu") })
            verify(previous, times(2)).delete()
            verify(file, times(2)).renameTo("petu_auto_backup.petu")
            verify(preferences, times(2)).setLastError(null)
        }
    }

    @Test fun failedReplacementKeepsPreviousBackupAndRemovesOnlyPartialArchive() = runBlocking {
        val context: Application = RuntimeEnvironment.getApplication()
        val preferences = preferences()
        whenever(preferences.folderUri).thenReturn(flowOf("content://backup/tree/folder"))
        val passphrase = mock<BackupPassphraseStore>()
        whenever(passphrase.getPassphrase()).thenReturn("synthetic8")
        val contributor = object : BackupContributor {
            override val domain = "fixture"
            override val version = 1
            override suspend fun export(ctx: BackupWriteContext): kotlinx.serialization.json.JsonElement =
                throw java.io.IOException("Synthetic snapshot failure")
            override suspend fun import(payload: kotlinx.serialization.json.JsonElement, payloadVersion: Int, ctx: BackupReadContext) = Unit
        }
        val registry = mock<BackupContributorRegistry>()
        whenever(registry.all).thenReturn(listOf(contributor))
        val directory = mock<DocumentFile>()
        val partial = mock<DocumentFile>()
        val previous = mock<DocumentFile>()
        whenever(directory.canWrite()).thenReturn(true)
        whenever(directory.createFile(any(), any())).thenReturn(partial)
        whenever(directory.findFile("petu_auto_backup.petu")).thenReturn(previous)
        val uri = Uri.parse("content://backup/document/partial")
        whenever(partial.uri).thenReturn(uri)
        shadowOf(context.contentResolver).registerOutputStream(uri, ByteArrayOutputStream())
        Mockito.mockStatic(DocumentFile::class.java).use { documents ->
            documents.`when`<DocumentFile> {
                DocumentFile.fromTreeUri(context, Uri.parse("content://backup/tree/folder"))
            }.thenReturn(directory)
            val worker = AutoBackupWorker(context, parameters(), BackupEngine(context, gate), BackupCrypto(), passphrase, registry, preferences, gate)
            assertTrue(worker.doWork() is Result.Failure)
            verify(partial).delete()
            verifyNoInteractions(previous)
            verify(partial, never()).renameTo(any())
            verify(preferences).setLastError("Couldn't export the automatic backup. Your previous backup has been kept. Try again.")
        }
    }

    @Test fun dataChangeWaitsForActiveRetryAndRemainsPausedWhenRetryFails() = runBlocking {
        val retryEntered = CompletableDeferred<Unit>()
        val releaseRetry = CompletableDeferred<Unit>()
        val ordinaryEntered = CompletableDeferred<Unit>()
        val retryPreferences = preferences("Previous failure")
        whenever(retryPreferences.folderUri).thenReturn(flow {
            retryEntered.complete(Unit)
            releaseRetry.await()
            emit("content://backup/folder")
        })
        val ordinaryPreferences = preferences("Previous failure")
        whenever(ordinaryPreferences.isEnabled).thenReturn(flow {
            ordinaryEntered.complete(Unit)
            emit(true)
        })
        val engine = mock<BackupEngine>()
        val retryWorker = AutoBackupWorker(RuntimeEnvironment.getApplication(), parameters(explicitRetry = true), engine, mock(), mock(), mock(), retryPreferences, gate)
        val ordinaryWorker = AutoBackupWorker(RuntimeEnvironment.getApplication(), parameters(), engine, mock(), mock(), mock(), ordinaryPreferences, gate)
        val retry = async(start = CoroutineStart.UNDISPATCHED) { retryWorker.doWork() }
        retryEntered.await()
        val ordinary = async(start = CoroutineStart.UNDISPATCHED) { ordinaryWorker.doWork() }
        try {
            assertFalse("Ordinary work must wait instead of reading the old gate during Retry", ordinaryEntered.isCompleted)
        } finally {
            releaseRetry.complete(Unit)
        }
        assertTrue(retry.await() is Result.Failure)
        assertEquals(Result.success(), ordinary.await())
        assertTrue(ordinaryEntered.isCompleted)
        verify(ordinaryPreferences, never()).folderUri
        verifyNoInteractions(engine)
    }

    @Test fun disabledBackupDoesNotErasePreviousFailureEvenForExplicitRetry() = runBlocking {
        val preferences = preferences("Previous failure")
        whenever(preferences.isEnabled).thenReturn(flowOf(false))
        val worker = AutoBackupWorker(RuntimeEnvironment.getApplication(), parameters(explicitRetry = true), mock(), mock(), mock(), mock(), preferences, gate)
        assertEquals(Result.success(), worker.doWork())
        verify(preferences, never()).setLastError(anyOrNull())
        verify(preferences, never()).folderUri
        Unit
    }

    @Test fun newlyScheduledAutomaticWorkWaitsForTransientRestoreWithoutPublishingAnError() = runBlocking {
        val release = CompletableDeferred<Unit>()
        val restore = launch(start = CoroutineStart.UNDISPATCHED) { gate.withRestore { release.await() } }
        val preferences = preferences()
        whenever(preferences.isEnabled).thenReturn(flowOf(false))
        val worker = AutoBackupWorker(RuntimeEnvironment.getApplication(), parameters(), mock(),
            mock(), mock(), mock(), preferences, gate)
        val ordinary = async(start = CoroutineStart.UNDISPATCHED) { worker.doWork() }
        assertFalse(ordinary.isCompleted)
        verify(preferences, never()).isEnabled
        release.complete(Unit)
        restore.join()
        assertEquals(Result.success(), ordinary.await())
        verify(preferences, never()).setLastError(anyOrNull())
    }

    @Test fun aQueuedExplicitRetryFromBeforeRestoreCannotReplaceTheDurableFailure() = runBlocking {
        val captured = gate.captureCommandGeneration()
        val preferences = preferences("Retain previous error")
        val engine = mock<BackupEngine>()
        gate.withRestore {}
        val worker = AutoBackupWorker(RuntimeEnvironment.getApplication(), parameters(true, captured), engine,
            mock(), mock(), mock(), preferences, gate)
        assertTrue(worker.doWork() is Result.Failure)
        verifyNoInteractions(preferences, engine)
    }

    @Test fun recoveryRequiredBlocksAutomaticDeliveryWithoutChangingItsFailureGate() = runBlocking {
        val file = java.io.File(gate.recoveryDirectory, "backup_rollback_00000000-0000-0000-0000-000000000001.zip")
        file.parentFile!!.mkdirs()
        file.writeText("retained recovery fixture")
        gate.retainRecoveryArchive(file)
        val preferences = preferences("Retain previous error")
        val engine = mock<BackupEngine>()
        val worker = AutoBackupWorker(RuntimeEnvironment.getApplication(), parameters(true), engine,
            mock(), mock(), mock(), preferences, gate)
        assertTrue(worker.doWork() is Result.Failure)
        verifyNoInteractions(preferences, engine)
    }

    @Test fun retryCancellationDoesNotEraseOrReplacePreviousFailure() = runBlocking {
        val preferences = preferences("Previous failure")
        whenever(preferences.folderUri).thenReturn(flowOf("content://backup/folder"))
        val passphrase = mock<BackupPassphraseStore>()
        whenever(passphrase.getPassphrase()).thenThrow(CancellationException())
        val worker = AutoBackupWorker(RuntimeEnvironment.getApplication(), parameters(explicitRetry = true), mock(), mock(), passphrase, mock(), preferences, gate)
        try { worker.doWork(); fail("Cancellation was swallowed") } catch (_: CancellationException) { }
        verify(preferences, never()).setLastError(anyOrNull())
        // A cancelled retry must release the mutex and keep later work paused.
        val later = AutoBackupWorker(RuntimeEnvironment.getApplication(), parameters(), mock(), mock(), mock(), mock(), preferences, gate)
        assertEquals(Result.success(), later.doWork())
    }
}
