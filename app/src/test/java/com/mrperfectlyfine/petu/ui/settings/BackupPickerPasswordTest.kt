package com.mrperfectlyfine.petu.ui.settings

import android.app.Application
import android.content.Context
import android.net.Uri
import android.os.Looper
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewModelScope
import com.mrperfectlyfine.petu.core.backup.AutoBackupPreferences
import com.mrperfectlyfine.petu.core.backup.AutoBackupScheduler
import com.mrperfectlyfine.petu.core.backup.BackupContributorRegistry
import com.mrperfectlyfine.petu.core.backup.BackupCrypto
import com.mrperfectlyfine.petu.core.backup.BackupEngine
import com.mrperfectlyfine.petu.core.backup.BackupPassphraseStore
import com.mrperfectlyfine.petu.core.backup.BackupStateGate
import com.mrperfectlyfine.petu.core.common.AppResult
import com.mrperfectlyfine.petu.core.miniapp.BackupContributor
import com.mrperfectlyfine.petu.core.miniapp.BackupReadContext
import com.mrperfectlyfine.petu.core.miniapp.BackupWriteContext
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.zip.ZipInputStream
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.Job
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever
import org.mockito.kotlin.verify
import org.mockito.kotlin.never
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], manifest = Config.NONE, application = Application::class)
class BackupPickerPasswordTest {
    @Test fun retainedPickerTicketExportsUsingItsOwnPasswordAfterDraftClears() {
        for (password in listOf("x", "x".repeat(300), " ")) {
            fixture { vm, file ->
                vm.onPasswordChanged(password)
                assertEquals(password, vm.passwordDraft.value)
                assertTrue(vm.prepareExport(vm.passwordDraft.value))
                assertEquals("", vm.passwordDraft.value)
                vm.onExportDocumentSelected(Uri.fromFile(file))
                awaitTerminal(vm)
                assertTrue(vm.uiState.value.toString(), vm.uiState.value is BackupRestoreUiState.Success)
                file.inputStream().use { raw ->
                    BackupCrypto().decryptingOrPlain(raw, password).use { decoded ->
                        ZipInputStream(decoded).use { zip ->
                            assertEquals("backup.json", zip.nextEntry.name)
                            val metadata = Json.parseToJsonElement(zip.readBytes().toString(Charsets.UTF_8)).jsonObject
                            assertEquals(2, metadata.getValue("formatVersion").jsonPrimitive.int)
                        }
                    }
                }
            }
        }
    }

    @Test fun recreatedProcessWithoutTicketAsksForPasswordBeforeOpeningExportFile() {
        fixture { vm, file ->
            vm.onExportDocumentSelected(Uri.fromFile(file))
            assertFalse(file.exists())
            val error = vm.uiState.value as BackupRestoreUiState.Error
            assertTrue(error.message.contains("enter its password"))
        }
    }

    @Test fun cancelledPickerConsumesSecretAndCannotExportFromALaterResult() {
        fixture { vm, file ->
            assertTrue(vm.prepareExport("export123"))
            vm.onExportDocumentSelected(null)
            assertEquals(BackupRestoreUiState.Idle, vm.uiState.value)
            vm.onExportDocumentSelected(Uri.fromFile(file))
            assertFalse(file.exists())
            assertTrue(vm.uiState.value is BackupRestoreUiState.Error)
        }
    }

    @Test fun plainFileRequiresReplacementConfirmationButNoPasswordAndCancelDoesNotImport() {
        fixtureState { fixture ->
            fixture.writeArchive(encrypted = false)
            val vm = fixture.vm
            assertTrue(vm.prepareImport())
            assertNull(vm.importConfirmation.value)
            vm.onImportDocumentSelected(Uri.fromFile(fixture.file))
            awaitTerminal(vm)
            assertEquals(BackupImportConfirmation(false), vm.importConfirmation.value)
            assertEquals(0, fixture.contributor.imports)
            vm.cancelImport()
            assertNull(vm.importConfirmation.value)
            assertEquals(0, fixture.contributor.imports)
            verify(fixture.scheduler, never()).requestBackup()

            assertTrue(vm.prepareImport())
            vm.onImportDocumentSelected(Uri.fromFile(fixture.file))
            awaitTerminal(vm)
            assertEquals("", vm.passwordDraft.value)
            assertTrue(vm.confirmImport())
            awaitTerminal(vm)
            assertEquals("replacement", fixture.contributor.value)
            assertEquals(1, fixture.contributor.imports)
            assertTrue((vm.uiState.value as BackupRestoreUiState.Success).dataReplaced)
            verify(fixture.scheduler).requestBackup()
        }
    }

    @Test fun encryptedSelectionRetainsUriPasswordDraftAndEpochUntilExplicitConfirmation() {
        for (password in listOf("x", "x".repeat(300), " ")) {
            fixtureState { fixture ->
                fixture.writeArchive(encrypted = true, password = password)
                val vm = fixture.vm
                assertTrue(vm.prepareImport())
                vm.onImportDocumentSelected(Uri.fromFile(fixture.file))
                awaitTerminal(vm)
                assertEquals(BackupImportConfirmation(true), vm.importConfirmation.value)
                assertFalse(vm.prepareImport())
                vm.onPasswordChanged("")
                assertFalse(vm.confirmImport())
                assertEquals(0, fixture.contributor.imports)
                assertEquals(BackupImportConfirmation(true), vm.importConfirmation.value)
                vm.onPasswordChanged(password)
                assertTrue(vm.onImportFlowRestored())
                assertEquals(password, vm.passwordDraft.value)
                assertEquals(0, fixture.contributor.imports)
                assertEquals(BackupImportConfirmation(true), vm.importConfirmation.value)
                assertTrue(vm.confirmImport())
                awaitTerminal(vm)
                assertEquals("replacement", fixture.contributor.value)
                assertEquals("", vm.passwordDraft.value)
                assertNull(vm.importConfirmation.value)
                verify(fixture.scheduler).requestBackup()
            }
        }
    }

    @Test fun cancelledImportPickerConsumesItsGenerationAndCannotUseALateResult() {
        fixtureState { fixture ->
            fixture.writeArchive(encrypted = false)
            val vm = fixture.vm
            assertTrue(vm.prepareImport())
            vm.onImportDocumentSelected(null)
            vm.onImportDocumentSelected(Uri.fromFile(fixture.file))
            assertTrue(vm.uiState.value is BackupRestoreUiState.Error)
            assertNull(vm.importConfirmation.value)
            assertFalse(vm.hasPendingImport())
            assertEquals(0, fixture.contributor.imports)
            verify(fixture.scheduler, never()).requestBackup()
        }
    }

    @Test fun recreatedProcessCannotReviveAPickerResultOrConfirmationWithoutItsMemoryTicket() {
        fixtureState { fixture ->
            val vm = fixture.vm
            vm.onImportDocumentSelected(Uri.fromFile(fixture.file))
            assertTrue((vm.uiState.value as BackupRestoreUiState.Error).message.contains("choose the file"))
            vm.resetState()
            assertFalse(vm.onImportFlowRestored())
            assertTrue(vm.uiState.value is BackupRestoreUiState.Error)
            assertNull(vm.importConfirmation.value)
            assertEquals("", vm.passwordDraft.value)
            assertEquals(0, fixture.contributor.imports)
        }
    }

    @Test fun selectionFromBeforeAnotherImportCannotReachReplacementConfirmation() {
        fixtureState { fixture ->
            val incoming = fixture.writeArchive(encrypted = false)
            val vm = fixture.vm
            assertTrue(vm.prepareImport())
            runBlocking {
                assertTrue(fixture.engine.import(ByteArrayInputStream(incoming), listOf(fixture.contributor)) is AppResult.Success)
            }
            vm.onImportDocumentSelected(Uri.fromFile(fixture.file))
            awaitTerminal(vm)
            assertTrue((vm.uiState.value as BackupRestoreUiState.Error).message.contains("Data changed"))
            assertNull(vm.importConfirmation.value)
            assertEquals(1, fixture.contributor.imports)
            verify(fixture.scheduler, never()).requestBackup()
        }
    }

    @Test fun unreadableSelectedUriDoesNotAskForPasswordOrStartImport() {
        fixtureState { fixture ->
            assertTrue(fixture.vm.prepareImport())
            fixture.vm.onImportDocumentSelected(Uri.fromFile(fixture.file))
            awaitTerminal(fixture.vm)
            assertTrue((fixture.vm.uiState.value as BackupRestoreUiState.Error).message.contains("Choose it again"))
            assertNull(fixture.vm.importConfirmation.value)
            assertFalse(fixture.vm.hasPendingImport())
            assertEquals(0, fixture.contributor.imports)
            verify(fixture.scheduler, never()).requestBackup()
        }
    }

    @Test fun cancelledSlowProbeDoesNotBlockIndependentImportOrReplaceANewPickerTicket() {
        fixtureState { fixture ->
            val replacement = fixture.writeArchive(encrypted = false)
            val reading = CountDownLatch(1)
            val release = CountDownLatch(1)
            val closed = CountDownLatch(1)
            val uri = Uri.parse("content://backup-fixture/delayed")
            val input = object : ByteArrayInputStream("PETUENC1fixture".toByteArray()) {
                override fun read(bytes: ByteArray, offset: Int, length: Int): Int {
                    reading.countDown()
                    check(release.await(10, TimeUnit.SECONDS)) { "Fixture probe was not released" }
                    return super.read(bytes, offset, length)
                }
                override fun close() { super.close(); closed.countDown() }
            }
            shadowOf(fixture.context.contentResolver).registerInputStream(uri, input)
            val vm = fixture.vm
            try {
                assertTrue(vm.prepareImport())
                assertFalse(vm.prepareImport())
                val existingJobs = vm.viewModelScope.coroutineContext[Job]!!.children.toSet()
                vm.onImportDocumentSelected(uri)
                shadowOf(Looper.getMainLooper()).idle()
                assertTrue(reading.await(5, TimeUnit.SECONDS))
                val probeJob = vm.viewModelScope.coroutineContext[Job]!!.children.single { it !in existingJobs }
                assertFalse(vm.prepareImport())
                vm.onPasswordChanged("not-saved")
                vm.cancelImport()
                assertEquals("", vm.passwordDraft.value)
                assertNull(vm.importConfirmation.value)
                assertTrue(vm.prepareImport())
                val priorGeneration = fixture.gate.captureCommandGeneration()
                val imported = runBlocking {
                    withTimeout(3_000) {
                        withContext(Dispatchers.IO) {
                            fixture.engine.import(ByteArrayInputStream(replacement), listOf(fixture.contributor))
                        }
                    }
                }
                assertTrue(imported is AppResult.Success)
                assertTrue(fixture.gate.captureCommandGeneration() > priorGeneration)
                assertEquals("replacement", fixture.contributor.value)
                assertEquals(1, fixture.contributor.imports)
                assertEquals(1L, release.count)
                release.countDown()
                assertTrue(closed.await(5, TimeUnit.SECONDS))
                val deadline = System.nanoTime() + 10_000_000_000L
                while (!probeJob.isCompleted && System.nanoTime() < deadline) {
                    shadowOf(Looper.getMainLooper()).idle()
                    Thread.sleep(5)
                }
                assertTrue("Cancelled probe did not finish", probeJob.isCompleted)
                assertEquals(BackupRestoreUiState.Idle, vm.uiState.value)
                assertNull(vm.importConfirmation.value)
                assertTrue(vm.hasPendingImport())
                assertFalse(vm.prepareImport())
                assertEquals(1, fixture.contributor.imports)
                verify(fixture.scheduler, never()).requestBackup()
                vm.cancelImport()
            } finally {
                release.countDown()
            }
        }
    }

    private fun awaitTerminal(vm: BackupRestoreViewModel) {
        val deadline = System.nanoTime() + 10_000_000_000L
        while (vm.uiState.value is BackupRestoreUiState.InProgress && System.nanoTime() < deadline) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(5)
        }
        shadowOf(Looper.getMainLooper()).idle()
        assertFalse("Backup operation did not finish", vm.uiState.value is BackupRestoreUiState.InProgress)
    }

    private class RecordingContributor(var value: String = "before") : BackupContributor {
        override val domain = "fixture"
        override val version = 1
        var imports = 0
        override suspend fun export(ctx: BackupWriteContext): JsonElement = JsonPrimitive(value)
        override suspend fun import(payload: JsonElement, payloadVersion: Int, ctx: BackupReadContext) {
            value = payload.jsonPrimitive.content
            imports++
        }
    }

    private data class Fixture(
        val context: Context,
        val vm: BackupRestoreViewModel,
        val file: File,
        val engine: BackupEngine,
        val gate: BackupStateGate,
        val contributor: RecordingContributor,
        val scheduler: AutoBackupScheduler,
    ) {
        fun writeArchive(encrypted: Boolean, password: String = "import123"): ByteArray = runBlocking {
            val plain = ByteArrayOutputStream().also {
                assertTrue(engine.export(it, listOf(RecordingContributor("replacement")), 1) is AppResult.Success)
            }.toByteArray()
            file.writeBytes(if (encrypted) ByteArrayOutputStream().also { output ->
                BackupCrypto().encryptingStream(output, password).use { it.write(plain) }
            }.toByteArray() else plain)
            plain
        }
    }

    private fun fixture(check: (BackupRestoreViewModel, File) -> Unit) = fixtureState { check(it.vm, it.file) }

    private fun fixtureState(check: (Fixture) -> Unit) {
        val context = RuntimeEnvironment.getApplication()
        context.getSharedPreferences("backup_restore_state", 0).edit().clear().commit()
        val gate = BackupStateGate(context)
        val registry = mock<BackupContributorRegistry>()
        val contributor = RecordingContributor()
        whenever(registry.all).thenReturn(listOf(contributor))
        val prefs = mock<AutoBackupPreferences>()
        whenever(prefs.isEnabled).thenReturn(flowOf(false))
        whenever(prefs.folderUri).thenReturn(flowOf(null))
        whenever(prefs.lastError).thenReturn(flowOf(null))
        val passwords = mock<BackupPassphraseStore>()
        whenever(passwords.hasPassphrase).thenReturn(MutableStateFlow(false))
        val engine = BackupEngine(context, gate)
        val scheduler = mock<AutoBackupScheduler>()
        val vm = BackupRestoreViewModel(engine, BackupCrypto(), passwords,
            registry, prefs, scheduler, gate, context)
        val store = ViewModelStore().apply { put("backup", vm) }
        val file = File(context.cacheDir, "picker-${UUID.randomUUID()}.petu")
        try { check(Fixture(context, vm, file, engine, gate, contributor, scheduler)) } finally { store.clear(); file.delete() }
    }
}
