package com.example.petu.ui.settings

import android.app.Application
import android.net.Uri
import android.os.Looper
import androidx.lifecycle.ViewModelStore
import com.example.petu.core.backup.AutoBackupPreferences
import com.example.petu.core.backup.AutoBackupScheduler
import com.example.petu.core.backup.BackupContributorRegistry
import com.example.petu.core.backup.BackupCrypto
import com.example.petu.core.backup.BackupEngine
import com.example.petu.core.backup.BackupPassphraseStore
import com.example.petu.core.backup.BackupStateGate
import java.io.File
import java.util.UUID
import java.util.zip.ZipInputStream
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], manifest = Config.NONE, application = Application::class)
class BackupPickerPasswordTest {
    @Test fun retainedPickerTicketExportsUsingItsOwnPasswordAfterDraftClears() {
        fixture { vm, file ->
            vm.onPasswordChanged("export123")
            assertTrue(vm.prepareExport(vm.passwordDraft.value))
            assertEquals("", vm.passwordDraft.value)
            vm.onExportDocumentSelected(Uri.fromFile(file))
            awaitTerminal(vm)
            assertTrue(vm.uiState.value.toString(), vm.uiState.value is BackupRestoreUiState.Success)
            file.inputStream().use { raw ->
                BackupCrypto().decryptingOrPlain(raw, "export123").use { decoded ->
                    ZipInputStream(decoded).use { zip ->
                        assertEquals("backup.json", zip.nextEntry.name)
                        assertTrue(zip.readBytes().toString(Charsets.UTF_8).contains("\"formatVersion\": 2"))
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

    private fun awaitTerminal(vm: BackupRestoreViewModel) {
        val deadline = System.nanoTime() + 10_000_000_000L
        while (vm.uiState.value is BackupRestoreUiState.InProgress && System.nanoTime() < deadline) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(5)
        }
        shadowOf(Looper.getMainLooper()).idle()
        assertFalse("Export did not finish", vm.uiState.value is BackupRestoreUiState.InProgress)
    }

    private fun fixture(check: (BackupRestoreViewModel, File) -> Unit) {
        val context = RuntimeEnvironment.getApplication()
        context.getSharedPreferences("backup_restore_state", 0).edit().clear().commit()
        val gate = BackupStateGate(context)
        val registry = mock<BackupContributorRegistry>()
        whenever(registry.all).thenReturn(emptyList())
        val prefs = mock<AutoBackupPreferences>()
        whenever(prefs.isEnabled).thenReturn(flowOf(false))
        whenever(prefs.shouldOverride).thenReturn(flowOf(true))
        whenever(prefs.folderUri).thenReturn(flowOf(null))
        whenever(prefs.lastError).thenReturn(flowOf(null))
        val passwords = mock<BackupPassphraseStore>()
        whenever(passwords.hasPassphrase).thenReturn(MutableStateFlow(false))
        val vm = BackupRestoreViewModel(BackupEngine(context, gate), BackupCrypto(), passwords,
            registry, prefs, mock<AutoBackupScheduler>(), gate, context)
        val store = ViewModelStore().apply { put("backup", vm) }
        val file = File(context.cacheDir, "picker-${UUID.randomUUID()}.petu")
        try { check(vm, file) } finally { store.clear(); file.delete() }
    }
}
